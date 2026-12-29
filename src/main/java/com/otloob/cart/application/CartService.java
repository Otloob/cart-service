package com.otloob.cart.application;

import com.otloob.cart.application.CartView.AppliedPromo;
import com.otloob.cart.application.CartView.LineView;
import com.otloob.cart.application.CartView.Warning;
import com.otloob.cart.application.port.out.CartRepository;
import com.otloob.cart.application.port.out.MenuSnapshot;
import com.otloob.cart.application.port.out.MenuSnapshot.MenuItem;
import com.otloob.cart.application.port.out.PricingRulesProvider;
import com.otloob.cart.application.port.out.PricingRulesProvider.PricingRules;
import com.otloob.cart.application.port.out.PromotionValidator;
import com.otloob.cart.application.port.out.PromotionValidator.PromoCheck;
import com.otloob.cart.application.port.out.RestaurantCatalog;
import com.otloob.cart.domain.Cart;
import com.otloob.cart.domain.CartException;
import com.otloob.cart.domain.CartLine;
import com.otloob.cart.domain.GeoPoint;
import com.otloob.cart.domain.Money;
import com.otloob.cart.domain.pricing.DeliveryContext;
import com.otloob.cart.domain.pricing.PriceBreakdown;
import com.otloob.cart.domain.pricing.PricedLine;
import com.otloob.cart.domain.pricing.PricingEngine;
import com.otloob.cart.domain.pricing.PricingInput;
import com.otloob.cart.domain.pricing.Promo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * The cart use cases. Every method: load cart -> change it (domain rules) -> save with version check
 * -> price it with live data (restaurant + promotion + rules) -> return CartView.
 */
@Service
public class CartService {

    private static final Logger log = LoggerFactory.getLogger(CartService.class);
    private static final int MAX_SAVE_ATTEMPTS = 3;

    private final CartRepository carts;
    private final RestaurantCatalog restaurants;
    private final PromotionValidator promotions;
    private final PricingRulesProvider pricingRules;
    private final PricingEngine engine = new PricingEngine();

    public CartService(CartRepository carts, RestaurantCatalog restaurants,
                       PromotionValidator promotions, PricingRulesProvider pricingRules) {
        this.carts = carts;
        this.restaurants = restaurants;
        this.promotions = promotions;
        this.pricingRules = pricingRules;
    }

    public CartView getCart(String userId) {
        return price(load(userId));
    }

    /**
     * Warnings that stop a cart from becoming an order. PRICE_CHANGED blocks too: the customer must
     * see the new price before paying. Promo warnings only inform: checkout works without a promo.
     */
    private static final Set<String> BLOCKS_CHECKOUT = Set.of(
            "RESTAURANT_CLOSED", "ITEM_UNAVAILABLE", "DELIVERY_LOCATION_MISSING", "DELIVERY_NOT_AVAILABLE",
            "PRICE_CHANGED");

    /** The priced cart that order-service turns into an order. Refuses carts that cannot be ordered. */
    public CartView checkoutQuote(String userId) {
        CartView view = getCart(userId);
        if (view.lines().isEmpty()) throw CartException.cartEmpty();

        for (Warning warning : view.warnings()) {
            if (BLOCKS_CHECKOUT.contains(warning.code())) {
                throw CartException.notReadyForCheckout(warning.code());
            }
        }
        return view;
    }

    /**
     * order-service calls this after the payment succeeded: the ordered cart is used up.
     * Deletes the cart only if it is still the version that was ordered. Calling it twice is safe.
     */
    public void consume(String userId, long expectedVersion, String orderId) {
        if (!carts.deleteIfVersion(userId, expectedVersion)) {
            log.info("Cart of user {} changed after order {} (expected version {}), kept it",
                    userId, orderId, expectedVersion);
            throw CartException.changedSinceQuote();
        }
        log.info("Cart of user {} consumed by order {}", userId, orderId);
    }

    /** The customer saw PRICE_CHANGED and agreed: the live prices become the new snapshot prices. */
    public CartView acceptPrices(String userId) {
        Map<String, Money> livePrices = new HashMap<>();
        for (LineView line : getCart(userId).lines()) {
            if (line.available()) livePrices.put(line.line().lineId(), line.unitPrice());
        }
        return price(update(userId, cart -> cart.withSnapshotPrices(livePrices)));
    }

    public CartView addItem(String userId, String restaurantId, String itemId, int quantity,
                            List<String> optionIds, String notes) {
        List<String> options = optionIds == null ? List.of() : optionIds;

        // Fail fast before calling restaurant-service.
        Cart current = load(userId);
        if (current.hasLines() && !current.restaurantId().equals(restaurantId)) {
            throw CartException.restaurantConflict();
        }

        MenuSnapshot menu = restaurants.menuSnapshot(restaurantId, List.of(itemId), options);
        if (!menu.open()) throw CartException.restaurantClosed();
        MenuItem item = menu.items().get(itemId);
        if (item == null || !item.available()) throw CartException.itemNotAvailable(itemId);
        Money unitPrice = item.unitPrice(options).orElseThrow(() -> CartException.optionNotAvailable(itemId));

        Cart saved = update(userId, cart -> cart.addItem(restaurantId, itemId, quantity, options, notes, unitPrice));
        return price(saved);
    }

    public CartView updateLine(String userId, String lineId, Integer quantity, String notes) {
        return price(update(userId, cart -> cart.updateLine(lineId, quantity, notes)));
    }

    public CartView removeLine(String userId, String lineId) {
        return price(update(userId, cart -> cart.removeLine(lineId)));
    }

    public void clear(String userId) {
        carts.delete(userId);
    }

    public CartView applyPromo(String userId, String rawCode) {
        Cart cart = load(userId);
        if (!cart.hasLines()) throw CartException.cartEmpty();
        String code = rawCode.trim().toUpperCase();

        PricedCart base = priceWithoutPromo(cart);
        PromoCheck check = promotions.validate(code, userId, cart.restaurantId(),
                base.bill().subtotal(), base.bill().deliveryFee());

        return switch (check) {
            case PromoCheck.Invalid invalid -> throw CartException.promoNotEligible(invalid.reasonCode());
            case PromoCheck.Unavailable unavailable -> throw CartException.promoUnavailable();
            case PromoCheck.Valid valid -> price(update(userId, c -> c.withPromo(code)));
        };
    }

    public CartView removePromo(String userId) {
        return price(update(userId, Cart::withoutPromo));
    }

    public CartView setDelivery(String userId, GeoPoint location, Money tip) {
        return price(update(userId, cart -> cart.withDelivery(location, tip)));
    }

    // ------------------------------------------------------------------ helpers

    private Cart load(String userId) {
        return carts.find(userId).orElseGet(() -> Cart.empty(userId));
    }

    /** Read -> change -> save only if nobody changed it meanwhile; retry a few times. */
    private Cart update(String userId, UnaryOperator<Cart> change) {
        for (int attempt = 1; attempt <= MAX_SAVE_ATTEMPTS; attempt++) {
            Cart current = load(userId);
            Optional<Cart> saved = carts.saveIfVersion(change.apply(current), current.version());
            if (saved.isPresent()) return saved.get();
        }
        throw CartException.concurrentUpdate();
    }

    private CartView price(Cart cart) {
        if (!cart.hasLines()) return CartView.empty(cart);

        PricedCart base = priceWithoutPromo(cart);
        if (base.input() == null) {   // every item is unavailable
            return new CartView(cart, base.lines(), null, PriceBreakdown.zero(), base.warnings());
        }

        List<Warning> warnings = new ArrayList<>(base.warnings());
        PriceBreakdown bill = base.bill();
        AppliedPromo applied = null;

        if (cart.promoCode() != null) {
            PromoCheck check = promotions.validate(cart.promoCode(), cart.userId(), cart.restaurantId(),
                    bill.subtotal(), bill.deliveryFee());
            switch (check) {
                case PromoCheck.Valid valid -> {
                    bill = engine.price(withPromo(base.input(), valid.promo()));
                    applied = new AppliedPromo(cart.promoCode(), bill.promoDiscount());
                }
                case PromoCheck.Invalid invalid ->
                        warnings.add(new Warning("PROMO_NOT_ELIGIBLE", null, invalid.reasonCode()));
                // graceful degradation: promotion-service is down -> price without the promo
                case PromoCheck.Unavailable unavailable ->
                        warnings.add(new Warning("PROMO_TEMPORARILY_UNAVAILABLE", null, "Promo not applied for now"));
            }
        }
        return new CartView(cart, base.lines(), applied, bill, warnings);
    }

    /** Live prices from restaurant-service + rules from DB, priced without any promo. */
    private PricedCart priceWithoutPromo(Cart cart) {
        MenuSnapshot menu = restaurants.menuSnapshot(cart.restaurantId(), cart.itemIds(), cart.optionIds());
        List<Warning> warnings = new ArrayList<>();
        List<LineView> lineViews = new ArrayList<>();
        List<PricedLine> pricedLines = new ArrayList<>();

        if (!menu.open()) warnings.add(new Warning("RESTAURANT_CLOSED", null, "Restaurant is closed now"));

        for (CartLine line : cart.lines()) {
            MenuItem item = menu.items().get(line.itemId());
            Optional<Money> unitPrice = (item == null || !item.available())
                    ? Optional.empty()
                    : item.unitPrice(line.optionIds());

            if (unitPrice.isEmpty()) {
                warnings.add(new Warning("ITEM_UNAVAILABLE", line.lineId(), "Item is not available any more"));
                lineViews.add(new LineView(line, item == null ? null : item.name(), null, null, false));
                continue;
            }
            Money price = unitPrice.get();
            if (!price.equals(line.snapshotPrice())) {
                warnings.add(new Warning("PRICE_CHANGED", line.lineId(),
                        "Price changed from " + line.snapshotPrice().minor() + " to " + price.minor()));
            }
            pricedLines.add(new PricedLine(line.itemId(), price, line.quantity()));
            lineViews.add(new LineView(line, item.name(), price, price.times(line.quantity()), true));
        }

        if (pricedLines.isEmpty()) return new PricedCart(lineViews, warnings, null, null);

        PricingRules rules = pricingRules.current();
        DeliveryContext delivery = deliveryContext(cart, menu, rules, warnings);
        PricingInput input = new PricingInput(pricedLines, null, delivery, rules.deliveryTiers(),
                rules.taxRules(), rules.feeRules(), cart.tip());
        return new PricedCart(lineViews, warnings, input, engine.price(input));
    }

    private DeliveryContext deliveryContext(Cart cart, MenuSnapshot menu, PricingRules rules, List<Warning> warnings) {
        if (cart.deliveryLocation() == null || menu.location() == null) {
            warnings.add(new Warning("DELIVERY_LOCATION_MISSING", null, "Set a delivery location to see the delivery fee"));
            return DeliveryContext.restaurantFee(0, Money.ZERO);
        }
        int distance = cart.deliveryLocation().distanceMetersTo(menu.location());
        if (menu.deliveryFee() != null) {
            return DeliveryContext.restaurantFee(distance, menu.deliveryFee());
        }
        boolean covered = rules.deliveryTiers().stream().anyMatch(tier -> tier.contains(distance));
        if (!covered) {
            warnings.add(new Warning("DELIVERY_NOT_AVAILABLE", null, "Address is too far (" + distance + " m)"));
            return DeliveryContext.restaurantFee(distance, Money.ZERO);
        }
        return DeliveryContext.byDistance(distance);
    }

    private static PricingInput withPromo(PricingInput in, Promo promo) {
        return new PricingInput(in.lines(), promo, in.delivery(), in.deliveryTiers(), in.taxRules(), in.feeRules(), in.tip());
    }

    /** Intermediate result: priced lines + warnings + bill without promo (input/bill null if nothing to price). */
    private record PricedCart(List<LineView> lines, List<Warning> warnings, PricingInput input, PriceBreakdown bill) {
    }
}

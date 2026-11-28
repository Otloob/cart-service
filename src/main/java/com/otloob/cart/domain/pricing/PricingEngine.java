package com.otloob.cart.domain.pricing;

import com.otloob.cart.domain.Money;

import java.util.List;

/**
 * Pure pricing function: same input -> same bill. No database, no HTTP, no Spring.
 * Order of calculation (v1 "Pricing Engine"):
 *   subtotal -> promo discount -> delivery fee -> small-order fee -> service fee -> tax -> total
 */
public final class PricingEngine {

    public PriceBreakdown price(PricingInput in) {
        Money subtotal = subtotal(in.lines());
        Money promoDiscount = promoDiscount(in.promo(), subtotal);
        Money deliveryFee = isFreeDelivery(in.promo()) ? Money.ZERO : deliveryFee(in.delivery(), in.deliveryTiers());
        Money smallOrderFee = smallOrderFee(subtotal, findFeeRule(in.feeRules(), FeeType.SMALL_ORDER));
        Money serviceFee = serviceFee(subtotal, findFeeRule(in.feeRules(), FeeType.SERVICE));

        // Tax per category: food after discount, delivery, and fees (service + small order).
        Money tax = tax(in.taxRules(), TaxCategory.FOOD, subtotal.minus(promoDiscount))
                .plus(tax(in.taxRules(), TaxCategory.DELIVERY, deliveryFee))
                .plus(tax(in.taxRules(), TaxCategory.SERVICE, serviceFee.plus(smallOrderFee)));

        Money total = subtotal.minus(promoDiscount)
                .plus(deliveryFee)
                .plus(smallOrderFee)
                .plus(serviceFee)
                .plus(tax)
                .plus(in.tip());

        return new PriceBreakdown(subtotal, promoDiscount, deliveryFee, smallOrderFee, serviceFee, tax, in.tip(), total);
    }

    private Money subtotal(List<PricedLine> lines) {
        Money sum = Money.ZERO;
        for (PricedLine line : lines) {
            sum = sum.plus(line.lineTotal());
        }
        return sum;
    }

    /** PERCENT capped by its maximum; FIXED never more than the subtotal; FREE_DELIVERY handled as delivery = 0. */
    private Money promoDiscount(Promo promo, Money subtotal) {
        if (promo == null) {
            return Money.ZERO;
        }
        return switch (promo.type()) {
            case PERCENT -> {
                Money discount = subtotal.percent(promo.percentBp());
                yield promo.amount() == null ? discount : discount.min(promo.amount());
            }
            case FIXED -> promo.amount().min(subtotal);
            case FREE_DELIVERY -> Money.ZERO;
        };
    }

    private boolean isFreeDelivery(Promo promo) {
        return promo != null && promo.type() == PromoType.FREE_DELIVERY;
    }

    private Money deliveryFee(DeliveryContext delivery, List<DeliveryFeeTier> tiers) {
        if (delivery.restaurantFee() != null) {
            return delivery.restaurantFee();
        }
        return tiers.stream()
                .filter(tier -> tier.contains(delivery.distanceM()))
                .findFirst()
                .map(DeliveryFeeTier::fee)
                .orElseThrow(() -> new DeliveryNotAvailableException(delivery.distanceM()));
    }

    /** subtotal < threshold ? min(cap, threshold - subtotal) : 0 */
    private Money smallOrderFee(Money subtotal, FeeRule rule) {
        if (rule == null || rule.threshold() == null || !subtotal.isLessThan(rule.threshold())) {
            return Money.ZERO;
        }
        Money fee = rule.threshold().minus(subtotal);
        return rule.cap() == null ? fee : fee.min(rule.cap());
    }

    /** min(cap, subtotal x percent) */
    private Money serviceFee(Money subtotal, FeeRule rule) {
        if (rule == null || rule.percentBp() == null) {
            return Money.ZERO;
        }
        Money fee = subtotal.percent(rule.percentBp());
        return rule.cap() == null ? fee : fee.min(rule.cap());
    }

    /** No rule for a category = no tax on it. */
    private Money tax(List<TaxRule> rules, TaxCategory category, Money base) {
        return rules.stream()
                .filter(rule -> rule.category() == category)
                .findFirst()
                .map(rule -> base.percent(rule.rateBp()))
                .orElse(Money.ZERO);
    }

    private FeeRule findFeeRule(List<FeeRule> rules, FeeType type) {
        return rules.stream().filter(rule -> rule.type() == type).findFirst().orElse(null);
    }
}

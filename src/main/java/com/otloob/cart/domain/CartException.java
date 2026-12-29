package com.otloob.cart.domain;

/**
 * Every business error of cart-service. It has a stable machine-readable code
 * (e.g. CART_RESTAURANT_CONFLICT) and a Kind. The web layer turns Kind into an HTTP status,
 * so the domain stays free of HTTP.
 */
public class CartException extends RuntimeException {

    public enum Kind {
        UNAUTHENTICATED, // 401
        NOT_FOUND,       // 404
        CONFLICT,        // 409
        RULE_BROKEN,     // 422
        UNAVAILABLE      // 503
    }

    private final Kind kind;
    private final String code;
    private final String reason;

    public CartException(Kind kind, String code, String detail) {
        this(kind, code, detail, null);
    }

    public CartException(Kind kind, String code, String detail, String reason) {
        super(detail);
        this.kind = kind;
        this.code = code;
        this.reason = reason;
    }

    public Kind kind() { return kind; }
    public String code() { return code; }
    /** Extra machine-readable reason, e.g. why a promo is not eligible. May be null. */
    public String reason() { return reason; }

    // ---- cart rules ----
    public static CartException restaurantConflict() {
        return new CartException(Kind.CONFLICT, "CART_RESTAURANT_CONFLICT",
                "Cart contains items from another restaurant. Clear your cart to add items from this restaurant.");
    }

    public static CartException lineNotFound(String lineId) {
        return new CartException(Kind.NOT_FOUND, "CART_LINE_NOT_FOUND", "No cart line " + lineId);
    }

    public static CartException quantityLimit(int max) {
        return new CartException(Kind.RULE_BROKEN, "QUANTITY_LIMIT_EXCEEDED", "Quantity per line must be between 1 and " + max);
    }

    public static CartException cartEmpty() {
        return new CartException(Kind.RULE_BROKEN, "CART_EMPTY", "Cart is empty");
    }

    /** The cart cannot become an order yet. reason = the blocking warning code, e.g. DELIVERY_LOCATION_MISSING. */
    public static CartException notReadyForCheckout(String reason) {
        return new CartException(Kind.RULE_BROKEN, "CART_NOT_READY_FOR_CHECKOUT",
                "Cart cannot be checked out yet", reason);
    }

    /** consume: the customer changed the cart after the order was made, so we keep it. */
    public static CartException changedSinceQuote() {
        return new CartException(Kind.CONFLICT, "CART_CHANGED_SINCE_QUOTE",
                "Cart was changed after the order was made, so it was kept");
    }

    public static CartException concurrentUpdate() {
        return new CartException(Kind.CONFLICT, "CART_CONCURRENT_UPDATE",
                "Cart was changed at the same time from another device, please retry");
    }

    // ---- restaurant-service ----
    public static CartException restaurantNotFound(String restaurantId) {
        return new CartException(Kind.NOT_FOUND, "RESTAURANT_NOT_FOUND", "Restaurant " + restaurantId + " not found");
    }

    public static CartException restaurantClosed() {
        return new CartException(Kind.RULE_BROKEN, "RESTAURANT_CLOSED", "Restaurant is closed now");
    }

    public static CartException itemNotAvailable(String itemId) {
        return new CartException(Kind.RULE_BROKEN, "ITEM_NOT_AVAILABLE", "Item " + itemId + " is not available");
    }

    public static CartException optionNotAvailable(String itemId) {
        return new CartException(Kind.RULE_BROKEN, "OPTION_NOT_AVAILABLE", "An option of item " + itemId + " is not available");
    }

    public static CartException pricingUnavailable() {
        return new CartException(Kind.UNAVAILABLE, "PRICING_UNAVAILABLE", "Prices cannot be checked right now, please try again");
    }

    // ---- promotion-service ----
    public static CartException promoNotEligible(String reasonCode) {
        return new CartException(Kind.RULE_BROKEN, "PROMO_NOT_ELIGIBLE", "Promo code cannot be used", reasonCode);
    }

    public static CartException promoUnavailable() {
        return new CartException(Kind.UNAVAILABLE, "PROMO_TEMPORARILY_UNAVAILABLE",
                "Promo codes cannot be checked right now, please try again");
    }

    // ---- caller ----
    public static CartException unauthenticated() {
        return new CartException(Kind.UNAUTHENTICATED, "UNAUTHENTICATED", "Missing user identity");
    }
}

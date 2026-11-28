package com.otloob.cart.application;

import com.otloob.cart.domain.Cart;
import com.otloob.cart.domain.CartLine;
import com.otloob.cart.domain.Money;
import com.otloob.cart.domain.pricing.PriceBreakdown;

import java.util.List;

/** A cart priced with live data: what the API returns. */
public record CartView(Cart cart, List<LineView> lines, AppliedPromo promo, PriceBreakdown pricing, List<Warning> warnings) {

    public static CartView empty(Cart cart) {
        return new CartView(cart, List.of(), null, PriceBreakdown.zero(), List.of());
    }

    /** unitPrice / lineTotal are null when the item is not available any more. */
    public record LineView(CartLine line, String name, Money unitPrice, Money lineTotal, boolean available) {
    }

    public record AppliedPromo(String code, Money discount) {
    }

    /** Something the user should know, but that does not block the cart (e.g. PRICE_CHANGED). */
    public record Warning(String code, String lineId, String detail) {
    }
}

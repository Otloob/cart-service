package com.otloob.cart.domain.pricing;

import com.otloob.cart.domain.Money;

/** The bill. total = subtotal - promoDiscount + deliveryFee + smallOrderFee + serviceFee + tax + tip */
public record PriceBreakdown(
        Money subtotal,
        Money promoDiscount,
        Money deliveryFee,
        Money smallOrderFee,
        Money serviceFee,
        Money tax,
        Money tip,
        Money total) {

    /** Bill of a cart with nothing to price (empty, or every item unavailable). */
    public static PriceBreakdown zero() {
        Money z = Money.ZERO;
        return new PriceBreakdown(z, z, z, z, z, z, z, z);
    }
}

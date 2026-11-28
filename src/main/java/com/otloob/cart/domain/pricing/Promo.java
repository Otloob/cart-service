package com.otloob.cart.domain.pricing;

import com.otloob.cart.domain.Money;

/**
 * A promo that promotion-service already validated. Use the factory methods:
 *   Promo.percent("OTLOOB20", 2000, Money.of(10000))  -> 20%, max 100 EGP
 *   Promo.fixed("SAVE30", Money.of(3000))             -> 30 EGP off
 *   Promo.freeDelivery("FREEDEL")
 */
public record Promo(String code, PromoType type, int percentBp, Money amount) {

    public Promo {
        if (type == null) throw new IllegalArgumentException("type is required");
    }

    /** amount = maximum discount (null = no maximum). */
    public static Promo percent(String code, int percentBp, Money maxDiscount) {
        return new Promo(code, PromoType.PERCENT, percentBp, maxDiscount);
    }

    public static Promo fixed(String code, Money amount) {
        return new Promo(code, PromoType.FIXED, 0, amount);
    }

    public static Promo freeDelivery(String code) {
        return new Promo(code, PromoType.FREE_DELIVERY, 0, null);
    }
}

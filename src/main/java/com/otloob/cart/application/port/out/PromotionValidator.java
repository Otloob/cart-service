package com.otloob.cart.application.port.out;

import com.otloob.cart.domain.Money;
import com.otloob.cart.domain.pricing.Promo;

/** Talks to promotion-service. Only validates, never reserves (reserve happens at order time). */
public interface PromotionValidator {

    PromoCheck validate(String code, String userId, String restaurantId, Money subtotal, Money deliveryFee);

    /** The three possible answers. */
    sealed interface PromoCheck {
        record Valid(Promo promo) implements PromoCheck { }
        record Invalid(String reasonCode) implements PromoCheck { }
        record Unavailable() implements PromoCheck { }
    }
}

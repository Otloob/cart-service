package com.otloob.cart.adapter.out.client;

import com.otloob.cart.adapter.out.client.PromotionClient.ValidateRequest;
import com.otloob.cart.adapter.out.client.PromotionClient.ValidateResponse;
import com.otloob.cart.application.port.out.PromotionValidator;
import com.otloob.cart.domain.Money;
import com.otloob.cart.domain.pricing.Promo;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.stereotype.Component;

/**
 * Calls promotion-service through a circuit breaker.
 * Graceful degradation: any failure -> Unavailable, so the cart still works without the promo.
 */
@Component
class PromotionValidatorAdapter implements PromotionValidator {

    private final PromotionClient client;
    private final CircuitBreakerFactory<?, ?> circuitBreakers;

    PromotionValidatorAdapter(PromotionClient client, CircuitBreakerFactory<?, ?> circuitBreakers) {
        this.client = client;
        this.circuitBreakers = circuitBreakers;
    }

    @Override
    public PromoCheck validate(String code, String userId, String restaurantId, Money subtotal, Money deliveryFee) {
        ValidateRequest request = new ValidateRequest(code, userId, restaurantId, subtotal.minor(), deliveryFee.minor());

        return circuitBreakers.create("promotion-service").run(
                () -> toCheck(code, client.validate(request)),
                failure -> new PromoCheck.Unavailable());
    }

    private static PromoCheck toCheck(String code, ValidateResponse response) {
        if (!response.valid()) {
            return new PromoCheck.Invalid(response.reasonCode());
        }
        // promotion-service already calculated the amount, so the engine applies it as a fixed discount.
        Promo promo = "FREE_DELIVERY".equals(response.type())
                ? Promo.freeDelivery(code)
                : Promo.fixed(code, Money.of(response.discount()));
        return new PromoCheck.Valid(promo);
    }
}

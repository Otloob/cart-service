package com.otloob.cart.adapter.out.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * HTTP client for promotion-service. Validate only — reserve/release is order-service's job.
 * PROPOSED contract (from v1 promotion-service spec) — must be confirmed with its owner.
 */
@FeignClient(name = "promotion-service", url = "${clients.promotion-service.url}")
public interface PromotionClient {

    @PostMapping("/internal/v1/promotions/validate")
    ValidateResponse validate(@RequestBody ValidateRequest request);

    record ValidateRequest(String code, String userId, String restaurantId, long subtotal, long deliveryFee) { }

    /** discount = amount promotion-service calculated, in minor units. type: PERCENT, FIXED, FREE_DELIVERY. */
    record ValidateResponse(boolean valid, long discount, String type, String reasonCode) { }
}

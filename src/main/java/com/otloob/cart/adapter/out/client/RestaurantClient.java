package com.otloob.cart.adapter.out.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/**
 * HTTP client for restaurant-service. Feign writes the implementation for us from this interface.
 * url comes from config now; in step 9 we remove it and Eureka finds "restaurant-service" by name.
 * PROPOSED contract — must be confirmed with the restaurant-service owner.
 */
@FeignClient(name = "restaurant-service", url = "${clients.restaurant-service.url}")
public interface RestaurantClient {

    @PostMapping("/internal/v1/restaurants/{restaurantId}/menu-snapshot")
    MenuSnapshotResponse menuSnapshot(@PathVariable("restaurantId") String restaurantId,
                                      @RequestBody MenuSnapshotRequest request);

    record MenuSnapshotRequest(List<String> itemIds, List<String> optionIds) { }

    /** Money is long minor units (piasters). deliveryFee = null -> use cart-service distance tiers. */
    record MenuSnapshotResponse(String restaurantId, boolean open, Location location, Long deliveryFee, List<Item> items) { }

    record Location(double lat, double lng) { }

    record Item(String itemId, String name, long price, boolean available, List<Option> options) { }

    record Option(String optionId, String name, long priceDelta) { }
}

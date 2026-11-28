package com.otloob.cart.application.port.out;

import java.util.Collection;

/** Talks to restaurant-service. */
public interface RestaurantCatalog {

    /**
     * @throws com.otloob.cart.domain.CartException RESTAURANT_NOT_FOUND, or PRICING_UNAVAILABLE when
     *         restaurant-service is down/slow (we never price with made-up data).
     */
    MenuSnapshot menuSnapshot(String restaurantId, Collection<String> itemIds, Collection<String> optionIds);
}

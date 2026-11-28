package com.otloob.cart.domain.pricing;

import com.otloob.cart.domain.Money;

/**
 * What we know about the delivery. If the restaurant sets its own delivery fee,
 * it wins over the distance tiers ("restaurant override ?: tier(distance)").
 */
public record DeliveryContext(int distanceM, Money restaurantFee) {

    public DeliveryContext {
        if (distanceM < 0) throw new IllegalArgumentException("distance cannot be negative");
    }

    public static DeliveryContext byDistance(int distanceM) {
        return new DeliveryContext(distanceM, null);
    }

    public static DeliveryContext restaurantFee(int distanceM, Money fee) {
        return new DeliveryContext(distanceM, fee);
    }
}

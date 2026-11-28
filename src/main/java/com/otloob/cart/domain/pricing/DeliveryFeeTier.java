package com.otloob.cart.domain.pricing;

import com.otloob.cart.domain.Money;

/** One row of delivery_fee_tier: distance range [fromM, toM) and its fee. */
public record DeliveryFeeTier(int fromM, int toM, Money fee) {

    public DeliveryFeeTier {
        if (fromM < 0 || toM <= fromM) throw new IllegalArgumentException("invalid range " + fromM + ".." + toM);
        if (fee == null) throw new IllegalArgumentException("fee is required");
    }

    public boolean contains(int distanceM) {
        return distanceM >= fromM && distanceM < toM;
    }
}

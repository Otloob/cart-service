package com.otloob.cart.domain.pricing;

import com.otloob.cart.domain.CartException;

/** The address is farther than every delivery tier (and the restaurant has no own fee). */
public class DeliveryNotAvailableException extends CartException {

    public DeliveryNotAvailableException(int distanceM) {
        super(Kind.RULE_BROKEN, "DELIVERY_NOT_AVAILABLE", "No delivery tier covers distance " + distanceM + " m");
    }
}

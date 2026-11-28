package com.otloob.cart.domain.pricing;

/** The address is farther than every delivery tier (and the restaurant has no own fee). */
public class DeliveryNotAvailableException extends RuntimeException {

    public DeliveryNotAvailableException(int distanceM) {
        super("No delivery tier covers distance " + distanceM + " m");
    }
}

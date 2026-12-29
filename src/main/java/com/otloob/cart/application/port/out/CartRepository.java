package com.otloob.cart.application.port.out;

import com.otloob.cart.domain.Cart;

import java.util.Optional;

/** Where carts are stored (Redis). */
public interface CartRepository {

    Optional<Cart> find(String userId);

    /**
     * Saves only if the stored version is still expectedVersion (optimistic concurrency).
     * Returns the saved cart (version + 1), or empty if someone else changed it first.
     */
    Optional<Cart> saveIfVersion(Cart cart, long expectedVersion);

    void delete(String userId);

    /**
     * Deletes the cart only if its stored version is still expectedVersion.
     * Returns true if it was deleted or was already gone (safe to call twice),
     * false if the cart changed meanwhile (then it is kept).
     */
    boolean deleteIfVersion(String userId, long expectedVersion);
}

package com.otloob.cart.adapter.in.web;

import com.otloob.cart.adapter.in.web.CartDtos.CartResponse;
import com.otloob.cart.adapter.in.web.CartDtos.ConsumeRequest;
import com.otloob.cart.application.CartService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal cart API, called by other services (order-service), never by the customer.
 * The gateway must not route /internal/**.
 */
@RestController
@RequestMapping("/internal/v1/carts")
class InternalCartController {

    private final CartService carts;

    InternalCartController(CartService carts) {
        this.carts = carts;
    }

    /** The priced cart for checkout. 422 if it cannot become an order (empty, closed, no address, price changed...). */
    @GetMapping("/{userId}/checkout-quote")
    CartResponse checkoutQuote(@PathVariable String userId) {
        return CartResponse.from(carts.checkoutQuote(userId));
    }

    /** After payment succeeded: delete the cart if it is still the ordered version. 409 if it changed. */
    @PostMapping("/{userId}/consume")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void consume(@PathVariable String userId, @Valid @RequestBody ConsumeRequest body) {
        carts.consume(userId, body.expectedVersion(), body.orderId());
    }
}

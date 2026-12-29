package com.otloob.cart.adapter.in.web;

import com.otloob.cart.adapter.in.web.CartDtos.AddItemRequest;
import com.otloob.cart.adapter.in.web.CartDtos.ApplyPromoRequest;
import com.otloob.cart.adapter.in.web.CartDtos.CartResponse;
import com.otloob.cart.adapter.in.web.CartDtos.DeliveryRequest;
import com.otloob.cart.adapter.in.web.CartDtos.UpdateLineRequest;
import com.otloob.cart.application.CartService;
import com.otloob.cart.domain.CartException;
import com.otloob.cart.domain.GeoPoint;
import com.otloob.cart.domain.Money;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public cart API (path from handbook v2.1: /api/v1/carts/**).
 *
 * TEMPORARY: the user comes from the X-User-Id header until step 8 (JWT security).
 * The handbook says never trust this header in production — step 8 replaces it with the JWT subject.
 */
@RestController
@RequestMapping("/api/v1/carts/current")
class CartController {

    static final String USER_HEADER = "X-User-Id";

    private final CartService carts;

    CartController(CartService carts) {
        this.carts = carts;
    }

    @GetMapping
    CartResponse get(@RequestHeader(USER_HEADER) String userId) {
        return CartResponse.from(carts.getCart(user(userId)));
    }

    @PostMapping("/items")
    CartResponse addItem(@RequestHeader(USER_HEADER) String userId, @Valid @RequestBody AddItemRequest body) {
        return CartResponse.from(carts.addItem(user(userId), body.restaurantId(), body.itemId(),
                body.quantity(), body.optionIds(), body.notes()));
    }

    @PatchMapping("/items/{lineId}")
    CartResponse updateLine(@RequestHeader(USER_HEADER) String userId, @PathVariable String lineId,
                            @Valid @RequestBody UpdateLineRequest body) {
        return CartResponse.from(carts.updateLine(user(userId), lineId, body.quantity(), body.notes()));
    }

    @DeleteMapping("/items/{lineId}")
    CartResponse removeLine(@RequestHeader(USER_HEADER) String userId, @PathVariable String lineId) {
        return CartResponse.from(carts.removeLine(user(userId), lineId));
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void clear(@RequestHeader(USER_HEADER) String userId) {
        carts.clear(user(userId));
    }

    /** The customer agrees to the new prices after a PRICE_CHANGED warning. */
    @PostMapping("/accept-prices")
    CartResponse acceptPrices(@RequestHeader(USER_HEADER) String userId) {
        return CartResponse.from(carts.acceptPrices(user(userId)));
    }

    @PutMapping("/promo")
    CartResponse applyPromo(@RequestHeader(USER_HEADER) String userId, @Valid @RequestBody ApplyPromoRequest body) {
        return CartResponse.from(carts.applyPromo(user(userId), body.code()));
    }

    @DeleteMapping("/promo")
    CartResponse removePromo(@RequestHeader(USER_HEADER) String userId) {
        return CartResponse.from(carts.removePromo(user(userId)));
    }

    @PutMapping("/delivery")
    CartResponse setDelivery(@RequestHeader(USER_HEADER) String userId, @Valid @RequestBody DeliveryRequest body) {
        Money tip = body.tip() == null ? Money.ZERO : Money.of(body.tip());
        return CartResponse.from(carts.setDelivery(user(userId), new GeoPoint(body.lat(), body.lng()), tip));
    }

    private static String user(String header) {
        if (header == null || header.isBlank()) throw CartException.unauthenticated();
        return header.trim();
    }
}

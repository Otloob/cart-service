package com.otloob.cart.application.port.out;

import com.otloob.cart.domain.GeoPoint;
import com.otloob.cart.domain.Money;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Current prices and availability from restaurant-service (the source of truth for prices).
 * deliveryFee is the restaurant's own delivery fee, or null to use the distance tiers.
 */
public record MenuSnapshot(String restaurantId, boolean open, GeoPoint location, Money deliveryFee,
                           Map<String, MenuItem> items) {

    public record MenuItem(String itemId, String name, Money price, boolean available, Map<String, MenuOption> options) {

        /** item price + selected options, or empty if one of the options does not exist. */
        public Optional<Money> unitPrice(List<String> optionIds) {
            Money total = price;
            for (String optionId : optionIds) {
                MenuOption option = options.get(optionId);
                if (option == null) return Optional.empty();
                total = total.plus(option.priceDelta());
            }
            return Optional.of(total);
        }
    }

    public record MenuOption(String optionId, String name, Money priceDelta) {
    }
}

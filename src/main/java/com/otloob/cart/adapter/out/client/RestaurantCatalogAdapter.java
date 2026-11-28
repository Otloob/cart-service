package com.otloob.cart.adapter.out.client;

import com.otloob.cart.adapter.out.client.RestaurantClient.MenuSnapshotRequest;
import com.otloob.cart.adapter.out.client.RestaurantClient.MenuSnapshotResponse;
import com.otloob.cart.application.port.out.MenuSnapshot;
import com.otloob.cart.application.port.out.MenuSnapshot.MenuItem;
import com.otloob.cart.application.port.out.MenuSnapshot.MenuOption;
import com.otloob.cart.application.port.out.RestaurantCatalog;
import com.otloob.cart.domain.CartException;
import com.otloob.cart.domain.GeoPoint;
import com.otloob.cart.domain.Money;
import feign.FeignException;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Calls restaurant-service through a circuit breaker.
 *  - 404               -> RESTAURANT_NOT_FOUND (a normal answer, not a failure)
 *  - error / timeout / circuit open -> PRICING_UNAVAILABLE (never price with made-up data)
 */
@Component
class RestaurantCatalogAdapter implements RestaurantCatalog {

    private final RestaurantClient client;
    private final CircuitBreakerFactory<?, ?> circuitBreakers;

    RestaurantCatalogAdapter(RestaurantClient client, CircuitBreakerFactory<?, ?> circuitBreakers) {
        this.client = client;
        this.circuitBreakers = circuitBreakers;
    }

    @Override
    public MenuSnapshot menuSnapshot(String restaurantId, Collection<String> itemIds, Collection<String> optionIds) {
        MenuSnapshotRequest request = new MenuSnapshotRequest(List.copyOf(itemIds), List.copyOf(optionIds));

        Optional<MenuSnapshotResponse> response = circuitBreakers.create("restaurant-service").run(
                () -> {
                    try {
                        return Optional.of(client.menuSnapshot(restaurantId, request));
                    } catch (FeignException.NotFound notFound) {
                        return Optional.empty();
                    }
                },
                failure -> {
                    throw CartException.pricingUnavailable();
                });

        return response.map(RestaurantCatalogAdapter::toSnapshot)
                .orElseThrow(() -> CartException.restaurantNotFound(restaurantId));
    }

    private static MenuSnapshot toSnapshot(MenuSnapshotResponse r) {
        Map<String, MenuItem> items = r.items() == null ? Map.of() : r.items().stream()
                .map(RestaurantCatalogAdapter::toItem)
                .collect(Collectors.toMap(MenuItem::itemId, Function.identity()));
        GeoPoint location = r.location() == null ? null : new GeoPoint(r.location().lat(), r.location().lng());
        Money deliveryFee = r.deliveryFee() == null ? null : Money.of(r.deliveryFee());
        return new MenuSnapshot(r.restaurantId(), r.open(), location, deliveryFee, items);
    }

    private static MenuItem toItem(RestaurantClient.Item i) {
        Map<String, MenuOption> options = i.options() == null ? Map.of() : i.options().stream()
                .map(o -> new MenuOption(o.optionId(), o.name(), Money.of(o.priceDelta())))
                .collect(Collectors.toMap(MenuOption::optionId, Function.identity()));
        return new MenuItem(i.itemId(), i.name(), Money.of(i.price()), i.available(), options);
    }
}

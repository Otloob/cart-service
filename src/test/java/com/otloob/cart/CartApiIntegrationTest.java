package com.otloob.cart;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.jayway.jsonpath.JsonPath;
import com.otloob.cart.application.port.out.CartRepository;
import com.otloob.cart.domain.Cart;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end through HTTP: controller -> service -> Redis + Postgres (docker compose) and
 * WireMock pretending to be restaurant-service and promotion-service.
 * Needs `docker compose up -d` (Redis + Postgres) running.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CartApiIntegrationTest {

    static final WireMockServer STUBS = new WireMockServer(options().dynamicPort());

    static {
        STUBS.start();
    }

    @DynamicPropertySource
    static void clientUrls(DynamicPropertyRegistry registry) {
        registry.add("clients.restaurant-service.url", STUBS::baseUrl);
        registry.add("clients.promotion-service.url", STUBS::baseUrl);
    }

    private static final String CARTS = "/api/v1/carts/current";
    private static final String MENU = "/internal/v1/restaurants/rst_1/menu-snapshot";
    private static final String PROMO = "/internal/v1/promotions/validate";

    private static final String BURGER_2X_DOUBLE = """
            {"restaurantId":"rst_1","itemId":"itm_burger","quantity":2,"optionIds":["op_double"],"notes":"no onion"}""";
    private static final String NEAR_RESTAURANT = """
            {"lat":30.0600,"lng":31.2357,"tip":0}""";   // ~1.7 km -> tier 0-3 km = 15 EGP

    @Autowired MockMvc mvc;
    @Autowired CartRepository cartRepository;

    private String userId;
    private String internalCart;   // /internal/v1/carts/{userId}: what order-service calls

    @BeforeEach
    void setUp() {
        userId = "user-" + UUID.randomUUID();
        internalCart = "/internal/v1/carts/" + userId;
        STUBS.resetAll();
        stubMenu(18500);
        STUBS.stubFor(WireMock.post(urlPathEqualTo(PROMO)).atPriority(5)
                .willReturn(okJson("""
                        {"valid":false,"discount":0,"type":null,"reasonCode":"PROMO_NOT_FOUND"}""")));
        STUBS.stubFor(WireMock.post(urlPathEqualTo(PROMO)).atPriority(1)
                .withRequestBody(matchingJsonPath("$.code", WireMock.equalTo("OTLOOB20")))
                .willReturn(okJson("""
                        {"valid":true,"discount":9800,"type":"PERCENT","reasonCode":null}""")));
    }

    // ------------------------------------------------------------------ happy path

    @Test
    void fullFlowReproducesTheWorkedExample() throws Exception {
        call(post(CARTS + "/items").content(BURGER_2X_DOUBLE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.restaurantId").value("rst_1"))
                .andExpect(jsonPath("$.lines[0].name").value("Classic Beef Burger"))
                .andExpect(jsonPath("$.lines[0].unitPrice").value(24500))
                .andExpect(jsonPath("$.lines[0].lineTotal").value(49000))
                .andExpect(jsonPath("$.warnings[*].code", hasItem("DELIVERY_LOCATION_MISSING")));

        call(put(CARTS + "/delivery").content(NEAR_RESTAURANT)).andExpect(status().isOk());

        call(put(CARTS + "/promo").content("{\"code\":\"otloob20\"}"))   // lower case is fine
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.promo.code").value("OTLOOB20"))
                .andExpect(jsonPath("$.pricing.subtotal").value(49000))
                .andExpect(jsonPath("$.pricing.promoDiscount").value(9800))
                .andExpect(jsonPath("$.pricing.deliveryFee").value(1500))
                .andExpect(jsonPath("$.pricing.serviceFee").value(490))
                .andExpect(jsonPath("$.pricing.tax").value(5767))
                .andExpect(jsonPath("$.pricing.total").value(46957))   // 469.57 EGP
                .andExpect(jsonPath("$.warnings").isEmpty());

        call(get(CARTS)).andExpect(status().isOk())
                .andExpect(jsonPath("$.pricing.total").value(46957))
                .andExpect(jsonPath("$.version").value(3));            // add + delivery + promo
    }

    @Test
    void updateRemoveAndClear() throws Exception {
        String lineId = lineIdOf(call(post(CARTS + "/items").content(BURGER_2X_DOUBLE)));

        call(patch(CARTS + "/items/" + lineId).content("{\"quantity\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].quantity").value(3))
                .andExpect(jsonPath("$.lines[0].lineTotal").value(73500));

        call(delete(CARTS + "/items/" + lineId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines").isEmpty())
                .andExpect(jsonPath("$.restaurantId").doesNotExist());

        call(post(CARTS + "/items").content(BURGER_2X_DOUBLE)).andExpect(status().isOk());
        call(delete(CARTS)).andExpect(status().isNoContent());
        call(get(CARTS)).andExpect(status().isOk()).andExpect(jsonPath("$.lines").isEmpty());
    }

    @Test
    void warnsWhenTheRestaurantChangedThePrice() throws Exception {
        call(post(CARTS + "/items").content(BURGER_2X_DOUBLE)).andExpect(status().isOk());
        stubMenu(19500);   // burger is now 195 EGP

        call(get(CARTS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].unitPrice").value(25500))
                .andExpect(jsonPath("$.warnings[*].code", hasItem("PRICE_CHANGED")));
    }

    // ------------------------------------------------------------------ failure cases

    @Test
    void secondRestaurantIsAConflict() throws Exception {
        call(post(CARTS + "/items").content(BURGER_2X_DOUBLE)).andExpect(status().isOk());

        call(post(CARTS + "/items").content("""
                {"restaurantId":"rst_2","itemId":"itm_pizza","quantity":1}"""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CART_RESTAURANT_CONFLICT"))
                .andExpect(jsonPath("$.type").value("https://docs.otloob.com/errors/cart-restaurant-conflict"))
                .andExpect(jsonPath("$.instance").value(CARTS + "/items"));
    }

    @Test
    void invalidBodyIs400WithFieldErrors() throws Exception {
        call(post(CARTS + "/items").content("""
                {"restaurantId":"rst_1","itemId":"itm_burger","quantity":0}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("quantity"));
    }

    @Test
    void missingUserIs401() throws Exception {
        mvc.perform(get(CARTS))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void unavailableItemIs422() throws Exception {
        call(post(CARTS + "/items").content("""
                {"restaurantId":"rst_1","itemId":"itm_shake","quantity":1}"""))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("ITEM_NOT_AVAILABLE"));
    }

    @Test
    void unknownRestaurantIs404() throws Exception {
        call(post(CARTS + "/items").content("""
                {"restaurantId":"rst_unknown","itemId":"itm_x","quantity":1}"""))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESTAURANT_NOT_FOUND"));
    }

    @Test
    void restaurantServiceDownIs503() throws Exception {
        call(post(CARTS + "/items").content(BURGER_2X_DOUBLE)).andExpect(status().isOk());
        STUBS.stubFor(WireMock.post(urlPathEqualTo(MENU)).willReturn(aResponse().withStatus(500)));

        call(get(CARTS))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("PRICING_UNAVAILABLE"));
    }

    @Test
    void restaurantServiceTooSlowIs503() throws Exception {
        call(post(CARTS + "/items").content(BURGER_2X_DOUBLE)).andExpect(status().isOk());
        STUBS.stubFor(WireMock.post(urlPathEqualTo(MENU)).willReturn(okJson("{}").withFixedDelay(2000)));  // > 800 ms timeout

        call(get(CARTS))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("PRICING_UNAVAILABLE"));
    }

    @Test
    void invalidPromoIs422WithReason() throws Exception {
        call(post(CARTS + "/items").content(BURGER_2X_DOUBLE)).andExpect(status().isOk());

        call(put(CARTS + "/promo").content("{\"code\":\"NOPE\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PROMO_NOT_ELIGIBLE"))
                .andExpect(jsonPath("$.reason").value("PROMO_NOT_FOUND"));
    }

    @Test
    void promotionServiceDownStillPricesTheCartWithoutThePromo() throws Exception {
        call(post(CARTS + "/items").content(BURGER_2X_DOUBLE)).andExpect(status().isOk());
        call(put(CARTS + "/delivery").content(NEAR_RESTAURANT)).andExpect(status().isOk());
        call(put(CARTS + "/promo").content("{\"code\":\"OTLOOB20\"}")).andExpect(status().isOk());

        STUBS.resetAll();          // promotion-service "goes down"; restaurant still answers
        stubMenu(18500);
        STUBS.stubFor(WireMock.post(urlPathEqualTo(PROMO)).willReturn(aResponse().withStatus(500)));

        call(get(CARTS))
                .andExpect(status().isOk())                                // graceful degradation
                .andExpect(jsonPath("$.promo").doesNotExist())
                .andExpect(jsonPath("$.pricing.promoDiscount").value(0))
                .andExpect(jsonPath("$.pricing.total").value(58129))       // same cart, no promo
                .andExpect(jsonPath("$.warnings[*].code", hasItem("PROMO_TEMPORARILY_UNAVAILABLE")));
    }

    @Test
    void staleVersionIsRejectedByRedis() {
        Cart cart = Cart.empty(userId);

        assertThat(cartRepository.saveIfVersion(cart, 0)).isPresent();   // version 0 -> 1
        assertThat(cartRepository.saveIfVersion(cart, 0)).isEmpty();     // someone already moved it to 1
        assertThat(cartRepository.find(userId)).get().extracting(Cart::version).isEqualTo(1L);
    }

    // ------------------------------------------------------------------ internal API (order-service)

    @Test
    void checkoutQuoteReturnsTheCompleteCart() throws Exception {
        call(post(CARTS + "/items").content(BURGER_2X_DOUBLE)).andExpect(status().isOk());
        call(put(CARTS + "/delivery").content(NEAR_RESTAURANT)).andExpect(status().isOk());

        internal(get(internalCart + "/checkout-quote"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.restaurantId").value("rst_1"))
                .andExpect(jsonPath("$.version").value(2))               // add + delivery
                .andExpect(jsonPath("$.lines[0].lineTotal").value(49000))
                .andExpect(jsonPath("$.pricing.total").value(58129))
                .andExpect(jsonPath("$.warnings").isEmpty());
    }

    @Test
    void checkoutQuoteOfAnEmptyCartIs422() throws Exception {
        internal(get(internalCart + "/checkout-quote"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CART_EMPTY"));
    }

    @Test
    void checkoutQuoteWithoutAnAddressIs422() throws Exception {
        call(post(CARTS + "/items").content(BURGER_2X_DOUBLE)).andExpect(status().isOk());

        internal(get(internalCart + "/checkout-quote"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CART_NOT_READY_FOR_CHECKOUT"))
                .andExpect(jsonPath("$.reason").value("DELIVERY_LOCATION_MISSING"));
    }

    @Test
    void priceChangeBlocksCheckoutUntilTheCustomerAccepts() throws Exception {
        call(post(CARTS + "/items").content(BURGER_2X_DOUBLE)).andExpect(status().isOk());
        call(put(CARTS + "/delivery").content(NEAR_RESTAURANT)).andExpect(status().isOk());
        stubMenu(19500);   // restaurant raised the burger from 185 to 195 EGP

        internal(get(internalCart + "/checkout-quote"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.reason").value("PRICE_CHANGED"));

        call(post(CARTS + "/accept-prices"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].unitPrice").value(25500))   // 195 + 60 (double)
                .andExpect(jsonPath("$.warnings").isEmpty());

        internal(get(internalCart + "/checkout-quote")).andExpect(status().isOk());
    }

    @Test
    void consumeDeletesTheOrderedVersion() throws Exception {
        call(post(CARTS + "/items").content(BURGER_2X_DOUBLE)).andExpect(status().isOk());   // version 1

        internal(post(internalCart + "/consume").content(consumeBody(1))).andExpect(status().isNoContent());

        call(get(CARTS)).andExpect(jsonPath("$.lines").isEmpty());
    }

    @Test
    void consumeKeepsACartTheCustomerChangedAfterTheOrder() throws Exception {
        String lineId = lineIdOf(call(post(CARTS + "/items").content(BURGER_2X_DOUBLE)));    // version 1 is ordered
        call(patch(CARTS + "/items/" + lineId).content("{\"quantity\":3}"));                  // version 2, after the order

        internal(post(internalCart + "/consume").content(consumeBody(1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CART_CHANGED_SINCE_QUOTE"));

        call(get(CARTS)).andExpect(jsonPath("$.lines[0].quantity").value(3));                 // still there
    }

    @Test
    void consumeTwiceIsSafe() throws Exception {
        call(post(CARTS + "/items").content(BURGER_2X_DOUBLE)).andExpect(status().isOk());

        internal(post(internalCart + "/consume").content(consumeBody(1))).andExpect(status().isNoContent());
        internal(post(internalCart + "/consume").content(consumeBody(1))).andExpect(status().isNoContent()); // duplicate
    }

    @Test
    void consumeWithoutAVersionIs400() throws Exception {
        internal(post(internalCart + "/consume").content("{\"orderId\":\"ord_1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions call(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("X-User-Id", userId).contentType(MediaType.APPLICATION_JSON));
    }

    /** Like order-service: no customer header, the user is in the path. */
    private ResultActions internal(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON));
    }

    private static String consumeBody(long expectedVersion) {
        return "{\"expectedVersion\":" + expectedVersion + ",\"orderId\":\"ord_1\"}";
    }

    private static String lineIdOf(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.lines[0].lineId");
    }

    private static void stubMenu(long burgerPrice) {
        STUBS.stubFor(WireMock.post(urlPathEqualTo(MENU)).willReturn(okJson("""
                {"restaurantId":"rst_1","open":true,"location":{"lat":30.0444,"lng":31.2357},"deliveryFee":null,
                 "items":[
                   {"itemId":"itm_burger","name":"Classic Beef Burger","price":%d,"available":true,
                    "options":[{"optionId":"op_double","name":"Double","priceDelta":6000}]},
                   {"itemId":"itm_shake","name":"Milkshake","price":6500,"available":false,"options":[]}
                 ]}""".formatted(burgerPrice))));
    }
}

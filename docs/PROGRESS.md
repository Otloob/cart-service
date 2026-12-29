# cart-service — Progress log

## Step 1 — Project skeleton ✅ (2026-11-28)

### What we built
| Sub-step | Result | How it was verified |
|---|---|---|
| 1.1 Toolchain | Maven wrapper 3.9.15, JDK 21 in IntelliJ and terminal | `.\mvnw.cmd -v` → Maven 3.9.15, Java 21.0.2 |
| 1.2 `application.yml` | Port 8085, Redis 6379, Postgres 5435/cart_db, `ddl-auto: validate`, DB user/password from env vars with local defaults | Reviewed line by line |
| 1.3 `docker-compose.yml` | Postgres 16 (host 5435) + Redis 7 (6379) with healthchecks and volumes | `docker compose ps` → both `healthy` |
| 1.4 Flyway `V1__create_pricing_rule_tables.sql` | `tax_rule`, `fee_rule`, `delivery_fee_tier` (lean MVP columns) | App start → "Successfully applied 1 migration"; `\dt` shows 4 tables; bad tier range rejected by CHECK constraint |
| 1.5 Health | `/actuator/health` shows `db` + `redis` | UP when both run; `docker stop cart-redis` → `DOWN`; `docker start` → back to `UP` |

### Key concepts learned
- **LTS Java**: use 21 (LTS, same as the whole platform); 26 is non-LTS and already out of support. A build on a newer JDK cannot run on an older runtime.
- **Database per service**: `cart_db` belongs only to cart-service.
- **Flyway vs `ddl-auto: update`**: Flyway builds the schema from versioned SQL files (history in Git); Hibernate only validates. Never edit an applied migration — add a new `V<n>` file.
- **Docker / compose**: containers run Postgres and Redis without installing them; `ports: host:container`; `down -v` deletes data.
- **Health probes**: one DOWN component makes the whole service DOWN.
- **Money**: `BIGINT` minor units (15 EGP = 1500), rates in basis points (14% = 1400).

### Local setup notes (Windows)
- Terminal must use JDK 21: `$env:JAVA_HOME = "$env:USERPROFILE\.jdks\openjdk-21.0.2-1"` (or set it in IntelliJ → Tools → Terminal → Environment variables).
- Docker Desktop needs the Windows feature **Virtual Machine Platform** enabled (then restart).

## Step 2 — Pricing engine ✅ (2026-11-28)

### What we built (`com.otloob.cart.domain`, pure Java, no Spring)
- `Money` — long piasters, never negative, `percent(bp)` with HALF_EVEN.
- `pricing/` — `PricingInput` (lines, promo, delivery, tiers, tax/fee rules, tip) → `PricingEngine.price()` → `PriceBreakdown`.
- Rule records mirror the V1 tables: `TaxRule`, `FeeRule`, `DeliveryFeeTier`.

### Verified by
`.\mvnw.cmd test "-Dtest=com.otloob.cart.domain.**"` → 18 tests green (5 Money + 13 engine), including:
worked example = **469.57 EGP**, no-promo checkout, caps, small-order fee, restaurant delivery override,
and failure cases (distance outside all tiers, empty cart, quantity 0, negative money).

### Key concepts learned
- **Pure function / domain core**: pricing has no I/O, so it is tested in milliseconds without Docker.
- **Value object**: `Money` holds the money rules in one place.
- **Banker's rounding (HALF_EVEN)**: exact halves go to the even number, so rounding errors cancel out.

## Steps 3 + 4 + 5 — Cart API, restaurant-service, promotion-service ✅ (2026-11-28)

### What we built
| Layer | Files | Job |
|---|---|---|
| domain | `Cart`, `CartLine`, `GeoPoint`, `CartException` | Cart rules: one restaurant, qty 1..50, merge same choice; error codes |
| application | `CartService`, `CartView`, `port/out/*` | Use cases: load → change → save (version check) → price with live data |
| adapter/in/web | `CartController`, `CartDtos`, `ProblemHandler` | `/api/v1/carts/current/**`, validation, RFC 7807 errors |
| adapter/out/redis | `RedisCartRepository` | `cart:{userId}` HASH {data, version}, TTL 7d, Lua compare-and-set |
| adapter/out/persistence | `*Entity`, `*Repository`, `JpaPricingRulesProvider` | Read tax/fee/tier rules (V2 seeds Egypt values) |
| adapter/out/client | `RestaurantClient`, `PromotionClient` + adapters | OpenFeign + circuit breaker (Resilience4j) |
| local | `docker-compose` `cart-stubs` (WireMock, port 8999), `wiremock/mappings` | Fake restaurant + promotion services |

API: `GET /api/v1/carts/current`, `POST .../items`, `PATCH|DELETE .../items/{lineId}`, `DELETE` (clear),
`PUT|DELETE .../promo`, `PUT .../delivery` — user from `X-User-Id` header **temporarily** (step 8 → JWT).

### Verified by
- `.\mvnw.cmd test` → **39 tests green** (needs `docker compose up -d`). `CartApiIntegrationTest` (13) runs the real app
  against Redis + Postgres + WireMock: full flow = 469.57 EGP, update/remove/clear, PRICE_CHANGED warning, and failures:
  409 restaurant conflict, 400 validation, 401 no user, 422 item unavailable, 404 unknown restaurant,
  503 restaurant down **and** too slow, 422 invalid promo, promotion down → cart still priced without promo,
  stale version rejected by Redis.
- Manual run with curl against the docker stub: same 469.57 total, Redis TTL 604799 s, version 3.

### Key concepts learned
- **Hexagonal / ports & adapters**: `CartService` only knows interfaces (ports); Redis, JPA, Feign are swappable adapters.
- **Optimistic concurrency**: save only if the version did not change; Lua makes check + write atomic; retry 3×.
- **OpenFeign**: an interface becomes an HTTP client. **Circuit breaker**: stop calling a failing service, fail fast.
- **Graceful degradation**: promotion down → cart still works; restaurant down → 503 (never price with fake data).
- **Stubs (WireMock)**: build and test against services that do not exist yet.
- **RFC 7807 Problem Details**: one JSON error shape with a stable `code`.

## Step 6 — Checkout quote + consume internal APIs ✅ (2026-12-29)

### What we built
| Sub-step | Files | Result |
|---|---|---|
| 6.1 Internal controller | `adapter/in/web/InternalCartController` | `GET /internal/v1/carts/{userId}/checkout-quote` — user in the path, no customer header |
| 6.2 Checkout rules | `CartService.checkoutQuote`, `CartException.notReadyForCheckout` | 422 `CART_EMPTY`, or 422 `CART_NOT_READY_FOR_CHECKOUT` with `reason` = `RESTAURANT_CLOSED` / `ITEM_UNAVAILABLE` / `DELIVERY_LOCATION_MISSING` / `DELIVERY_NOT_AVAILABLE` / `PRICE_CHANGED` |
| 6.2b Accept new prices | `Cart.withSnapshotPrices`, `CartService.acceptPrices`, `CartController` | `POST /api/v1/carts/current/accept-prices`: live prices become the snapshot, so `PRICE_CHANGED` goes away |
| 6.3 Consume | `CartRepository.deleteIfVersion` (Lua `DELETE_IF_VERSION`), `CartService.consume`, `ConsumeRequest` | `POST /internal/v1/carts/{userId}/consume {expectedVersion, orderId}` → 204 deleted / already gone, 409 `CART_CHANGED_SINCE_QUOTE` (cart kept), 400 bad body |
| 6.4 Tests | `CartTest` (+1), `CartApiIntegrationTest` (+8) | see below |

### Verified by
- `.\mvnw.cmd test` → **48 tests green** (was 39). New: complete quote 200 (version 2, total 58129), empty 422,
  no address 422, price change blocks until accept-prices, consume deletes the ordered version, consume keeps a cart
  changed after the order (409 + quantity still 3), consume twice = 204 twice, consume without version = 400;
  domain: accept-prices updates only the given lines and leaves the old cart unchanged.
- Manual run against the docker stub: same cases with curl, plus WireMock admin override of the burger price (185 → 210).

### Key concepts learned
- **Internal vs public API**: `/internal/**` is for other services only; the gateway never routes it.
- **4xx vs 5xx**: 422 = the customer must fix something (pass it through); 503 = a service is down or too slow.
- **Who owns the rule**: cart-service decides if a cart is ready for checkout, because it owns the cart data.
- **Atomic check + delete** with a Lua script (no gap between "read version" and "delete").
- **Idempotency**: consume called twice (duplicate event / retry) gives the same result, no error.
- **Traceability**: `orderId` is logged so a deleted cart can be linked to its order.
- **Arrange → Act → Assert**; assert the real state (cart still there), not only the status code.

## Decisions made (owner: me)
- Public path from v2.1: **`/api/v1/carts/current/**`** (gateway route `/api/v1/carts/**`).
- HTTP client: **OpenFeign** (v2.1) + Spring Cloud CircuitBreaker/Resilience4j; Spring Cloud **2026.0.0** (built for Boot 4.2).
  Clients use a configured `url` until Eureka (step 9). No retries yet (timeouts + circuit breaker only).
- Internal paths use the v2.1 style `/internal/v1/...` for restaurant and promotion (proposed, see open questions).
- Promotion-service returns the discount amount; cart-service applies it as a fixed discount (FREE_DELIVERY → delivery 0).
  The promo is re-validated on every cart read (live pricing).
- Restaurant down on cart read → 503 `PRICING_UNAVAILABLE` (no stale-price fallback in MVP).
- No delivery location yet → delivery fee 0 + warning `DELIVERY_LOCATION_MISSING`; too far → warning `DELIVERY_NOT_AVAILABLE`.
  Distance = straight line (haversine) from the restaurant location in the menu snapshot.
- Unavailable items stay in the cart, are not priced, and get an `ITEM_UNAVAILABLE` warning.
- No Caffeine cache for pricing rules yet (3 tiny queries per read).
- Pricing engine = one class with one private method per step (not the v1 `PricingStep` chain of classes) — same order, less code.
- `FREE_DELIVERY` promo → delivery fee 0 and promo discount 0 (avoids discounting the delivery twice).
- Service fee and small-order fee are both taxed under category `SERVICE`.
- Service / small-order fees are computed on the subtotal **before** the promo discount (matches the worked example: 1% of 490).
- No delivery tier for the distance (and no restaurant fee) → `DeliveryNotAvailableException`.
- Discount allocation across lines (v1, for partial refunds) postponed.
- Keep **Spring Boot 4.2.0** (design docs assume Boot 3.5 / Cloud 2025.0) — watch for API/config differences when copying examples.
- Keep package **`com.otloob.cart`** (matches the GitHub org `otloob`).
- **Lean pricing schema** for MVP: left out `country_code`, `city_id`, `inclusive`, `valid_from/valid_to`, `fee_rule.amount`. Add later in a new migration when needed.
- `quote` table postponed to step 6 (v1 and v2.1 disagree on the quote contract).
- Step 6: v2.1 path names (`checkout-quote`, `consume` with `expectedVersion` + `orderId`) but the quote is
  **computed live, not persisted** (no `quote` table). The cart `version` plays the role of the quote version.
- `PRICE_CHANGED` **blocks** checkout (customer must see the new price first) and is cleared by `accept-prices`.
  Promo warnings do **not** block: checkout must work without a promotion.
- Consume of a changed cart → 409 and the cart is kept; order-service should log it and continue (the order is
  already paid; the cart is less important than the order). Already-gone cart → 204 (idempotent).
- Cart is cleared by an HTTP call from order-service for now (not an `OrderPlaced` event) until the team picks
  Kafka or RabbitMQ.

## Open questions
- **Agree with teammates** (our stubs are proposals):
  - restaurant-service: `POST /internal/v1/restaurants/{id}/menu-snapshot` body `{itemIds, optionIds}` →
    `{restaurantId, open, location{lat,lng}, deliveryFee|null, items[{itemId, name, price, available, options[{optionId, name, priceDelta}]}]}`.
  - promotion-service: `POST /internal/v1/promotions/validate` body `{code, userId, restaurantId, subtotal, deliveryFee}` →
    `{valid, discount, type, reasonCode}`. (v1 also lists `cuisines[]`, `isFirstOrder` — not sent yet.)
  - Public restaurant/item IDs are strings (`rst_1`); confirm the format with restaurant-service.
- Real values for `SMALL_ORDER` fee (threshold, cap) and delivery tiers — seeded with our own numbers in V2.
- v1 vs v2.1 conflicts (decide when we reach the step):
  - Checkout quote: HMAC-signed POST (v1) vs persisted versioned GET + idempotent POST (v2.1) — *for now: live GET, see decisions*.
  - Kafka: `@KafkaListener` (v1) vs Spring Cloud Stream (v2.1).
- **Team (found 2026-12-29):**
  - Message broker: delivery-service uses **Kafka**, payment-service config has **RabbitMQ** — the team must pick one.
  - **Port clash**: cart-service and api-gateway are both on **8085**.
  - ID types: order-service stores restaurant/item/customer IDs as **UUID**, cart uses strings (stub `rst_1`) — confirm.
  - `/internal/**` has no service authentication yet (step 8: service token).
  - Edge case: if the customer clears the ordered cart and starts a new one that reaches the same version before
    consume runs, consume deletes the new cart (rare; storing the orderId on the cart would fix it).
  - Tax base: v1 JSON example taxes food only vs worked example taxes food + delivery + service.

## Next step
order-service: `CartClient` calling `checkout-quote` and `consume` (timeouts; 422 passed through, down/5xx → 503) + tests.
Then cart step 7 (Kafka consumers) once the team picks the broker.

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

## Decisions made (owner: me)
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

## Open questions
- Real values for `SMALL_ORDER` fee (threshold, cap) — not given in the docs.
- v1 vs v2.1 conflicts (decide when we reach the step):
  - Public path `/api/v1/cart/**` (v1) vs `/api/v1/carts/**` (v2.1).
  - Checkout quote: HMAC-signed POST (v1) vs persisted versioned GET + idempotent POST (v2.1).
  - Consume API needs cart version + orderId (v2.1).
  - HTTP client: RestClient + Resilience4j (v1) vs OpenFeign (v2.1).
  - Kafka: `@KafkaListener` (v1) vs Spring Cloud Stream (v2.1).
  - Tax base: v1 JSON example taxes food only vs worked example taxes food + delivery + service.

## Next step
Step 3 — Cart model in Redis + public cart APIs (add/update/remove/clear) + validation + RFC 7807 errors.

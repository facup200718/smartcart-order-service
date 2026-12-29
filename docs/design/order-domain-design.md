# Order Domain Model Design

## 1. Purpose and Scope

This document records the approved domain, persistence, and initial checkout API design for the SmartCart Order Service. It remains a design artifact: it does not implement application code, database schema, external service clients, or event contracts.

The design follows the SmartCart architecture's service ownership boundaries: Order Service owns order data and lifecycle; Cart, Product, and Inventory services own their respective data. No database foreign keys should cross those service boundaries.

### Sources reviewed

- [Software architecture](https://github.com/facup200718/smartcart/blob/main/docs/architecture/architecture.md)
- [Order states](https://github.com/facup200718/smartcart/blob/main/docs/architecture/order-states.md)
- [Checkout sequence](https://github.com/facup200718/smartcart/blob/main/docs/architecture/checkout-sequence.md)
- [System context](https://github.com/facup200718/smartcart/blob/main/docs/architecture/system-context.md)

All four documents were accessible. The checkout sequence document is incomplete: its final bullet ends with “The final price validation prevents silently”. The missing text cannot be relied on or inferred here.

## 2. Domain Concepts

| Concept | Responsibility |
| --- | --- |
| **Order** | Aggregate root that owns the current checkout status, order total, lifecycle timestamps, and order lines. It is the boundary for order state changes. |
| **OrderItem** | A line in the order containing the product reference, requested quantity, and the name and unit-price snapshot captured during checkout. |
| **OrderStatus** | The finite lifecycle state defined by `order-states.md`. It must contain only the seven documented values. |
| **ProductPriceSnapshot** | Value object held by an order line to preserve the product name and price used when the order was created. It is compared with current Product Service pricing before confirmation. |
| **OrderTotal** | Monetary value calculated from the persisted order-item price snapshots and quantities, then rounded to the applicable currency's minor unit. |
| **InventoryReservationReference** | Optional reference to the single reservation associated with an order. Inventory Service owns the reservation record and defines the reference identifier type. |
| **Lifecycle timestamps** | Creation, last-update, and status-change times that allow the current order state and its age to be observed. A full status-history/audit model is not defined by the source documents. |

### Proposed relationships

```mermaid
classDiagram
    class Order {
        UUID id
        UUID userId
        OrderStatus status
        Money total
        Instant createdAt
        Instant updatedAt
        Instant statusChangedAt
        Instant confirmedAt
        UUID inventoryReservationId
    }
    class OrderItem {
        UUID id
        int lineNumber
        UUID productId
        String productNameSnapshot
        int quantity
        Money unitPriceSnapshot
        Money lineSubtotal
    }
    class OrderStatus {
        <<enumeration>>
        PENDING
        RESERVING_INVENTORY
        VALIDATING_PRICE
        CONFIRMED
        REJECTED
        PRICE_CHANGED
        VALIDATION_FAILED
    }
    Order "1" *-- "1..*" OrderItem : contains
    Order --> OrderStatus : current status
    OrderItem ..> Money : snapshot
    Order ..> Money : total
```

The `1..*` order-line cardinality is a proposed invariant for a valid checkout order; the source documents do not specify empty-cart handling. Cart, Product, and Inventory identifiers are references to other services, not local entity relationships.

## 3. Proposed Entity Model and Attributes

Types below are proposed persistence/domain types. Where service contracts do not establish an identifier format, the type is deliberately described as opaque and must be aligned with that contract.

### Order

| Attribute | Proposed type | Required? | Rationale and relationship |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | Order Service-generated primary identifier. Correlates the order with Kafka events and order status lookups. UUID is a proposal, not a format specified by the architecture. |
| `userId` | `UUID` | No | Optional User Service identifier. Nullable to support the documented guest-checkout assumption; no foreign key crosses the service boundary. |
| `status` | `OrderStatus` / PostgreSQL `VARCHAR(32)` | Yes | Current lifecycle state. Only the seven documented states are valid. |
| `totalAmount` | `BigDecimal` / `NUMERIC(19,4)` | Yes | Final payable total derived from persisted line snapshots. Intermediate calculations retain four decimal places; the final amount is rounded `HALF_UP` to the currency's ISO 4217 minor unit. |
| `currencyCode` | ISO 4217 three-letter code / `CHAR(3)` | Yes | Currency applicable to the order total and its item snapshots. Its minor-unit precision determines final rounding. Every item in an order must use the same currency; mixed-currency carts are rejected and no conversion is performed. |
| `inventoryReservationId` | `UUID` | No | Optional scalar reference, null before a successful reservation and set from `inventory.reserved` if that event supplies it. The supplied Inventory OpenAPI contract defines the reservation `id` as UUID. One order has at most one reservation. No cross-service foreign key or reservation collection/table. |
| `createdAt` | `Instant` / `TIMESTAMPTZ` | Yes | When the order record is created. Store an absolute timestamp; UTC is the proposed convention. |
| `updatedAt` | `Instant` / `TIMESTAMPTZ` | Yes | Most recent order-row change. Useful for maintenance and operational observation. |
| `statusChangedAt` | `Instant` / `TIMESTAMPTZ` | Yes | Time of the most recent status transition, useful for observing asynchronous checkout progress. |
| `confirmedAt` | `Instant` / `TIMESTAMPTZ` | No | Set when status becomes `CONFIRMED`; useful for confirmation timing. This is a proposed convenience field, not a documented requirement. |

The implementation includes an optional `userId: UUID` reference to support registered customers while preserving the system-context document's guest-checkout assumption. It is derived from the Cart Service response, never from checkout request data, and is not a foreign key because User Service owns that data. `cartId` identifies the cart to retrieve during checkout; retaining it on the persisted Order is not part of this design.

### OrderItem

| Attribute | Proposed type | Required? | Rationale and relationship |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | Stable OrderItem primary identifier. |
| `orderId` | `UUID` | Yes | Foreign key to the containing Order. |
| `lineNumber` | `INTEGER` | Yes | Stable line ordering within an order; unique with `orderId`. The OrderItem UUID is its primary key. |
| `productId` | `UUID` | Yes | Product Service identifier needed to identify the product for reservation and price revalidation, as required by the implementation contract. No foreign key crosses the service boundary. |
| `productNameSnapshot` | `TEXT` | Yes | Historical product name snapshot. The checkout document explicitly says orders store product name snapshots. |
| `quantity` | `INTEGER` | Yes | Quantity from the cart, needed to represent the requested order and inventory reservation. Validation limits are not documented. |
| `unitPriceSnapshot` | `BigDecimal` / `NUMERIC(19,4)` | Yes | Unit price read from Product Service at checkout, retained for history and comparison during final price validation. |
| `lineSubtotal` | Derived `BigDecimal` | No stored column | `unitPriceSnapshot × quantity`, retaining four decimal places. It is derived to avoid duplicating data; order total is calculated from these line subtotals. |

An Order contains one or more OrderItems. Product identity remains an external reference, not a foreign key. Item UUID is the primary key; `(orderId, lineNumber)` is unique to preserve stable line ordering. Do not make `productId` unique within an order unless Cart Service guarantees duplicate product lines are consolidated; that behavior is not documented.

### Value objects

- **Money:** `amount: BigDecimal` and an ISO 4217 three-letter `currencyCode`. Never use Java `double` or `float`. Keep intermediate monetary calculations at four decimal places. Round the final payable amount with `RoundingMode.HALF_UP` to the minor-unit precision defined for that currency by ISO 4217.
- **ProductPriceSnapshot:** `productId`, `productNameSnapshot`, `unitPriceSnapshot`, and the order's applicable currency. `unitPriceSnapshot` is a `BigDecimal` preserved to four decimal places. Product ID is needed to re-query Product Service; name and price preserve the historical checkout view.
- **InventoryReservationReference:** one optional scalar identifier on Order, using the type defined by Inventory Service's contract. It is null before reservation succeeds and may be populated from `inventory.reserved`. Inventory remains the owner of the referenced reservation; there is no local reservation entity/table.
- **OrderTotal:** calculate from persisted item snapshots as the sum of `quantity × unitPriceSnapshot`, retaining four decimal places during intermediate calculations. Round the final payable amount `HALF_UP` to the applicable currency's ISO 4217 minor unit. Taxes, discounts, and shipping are out of scope; mixed-currency carts are rejected and no conversion is performed.

## 4. Order Lifecycle and Transitions

The lifecycle below contains exactly the states and transitions documented in `order-states.md`.

```mermaid
stateDiagram-v2
    [*] --> PENDING: Order Service creates order
    PENDING --> RESERVING_INVENTORY: Order Service starts inventory reservation / publishes order.created
    RESERVING_INVENTORY --> VALIDATING_PRICE: inventory.reserved consumed
    RESERVING_INVENTORY --> REJECTED: inventory.reservation_failed consumed
    VALIDATING_PRICE --> CONFIRMED: Product Service prices unchanged
    VALIDATING_PRICE --> PRICE_CHANGED: Product Service reports changed price
    VALIDATING_PRICE --> VALIDATION_FAILED: price-validation retries exhausted
    CONFIRMED --> [*]
    REJECTED --> [*]
    PRICE_CHANGED --> [*]
    VALIDATION_FAILED --> [*]
```

| Transition | Triggering component/event | Documented rule or limitation |
| --- | --- | --- |
| Initial → `PENDING` | Order Service creates and persists the order during checkout. | The order is initially pending processing. |
| `PENDING` → `RESERVING_INVENTORY` | Order Service begins inventory processing and publishes `order.created`; Inventory Service consumes the event. | The state diagram defines the transition, but the sequence document does not say exactly when the status update occurs relative to persistence and publication. |
| `RESERVING_INVENTORY` → `VALIDATING_PRICE` | Order Service consumes `inventory.reserved`. | Successful reservation is required before price validation. |
| `RESERVING_INVENTORY` → `REJECTED` | Order Service consumes `inventory.reservation_failed`. | Failed inventory reservation rejects the order; it cannot proceed to price validation. |
| `VALIDATING_PRICE` → `CONFIRMED` | Order Service receives a successful Product Service validation showing prices unchanged. | Order Service changes the status and the checkout sequence publishes `order.confirmed`. |
| `VALIDATING_PRICE` → `PRICE_CHANGED` | Product Service returns prices that differ from the stored snapshots. | An order with changed prices cannot be confirmed. Any customer re-acceptance flow is unspecified. |
| `VALIDATING_PRICE` → `VALIDATION_FAILED` | Product Service validation remains technically unsuccessful after retries are exhausted. | A temporary technical failure is not a price change; retry policy is not specified. |

The order-states diagram shows the four last states as terminal. No further transitions, cancellation, retry-after-terminal, or re-acceptance paths are specified. Order Service owns status changes; Inventory Service reports reservation outcomes and does not directly update Order Service's database.

## 5. Checkout Workflow

1. A customer submits `POST /api/v1/orders` through the API Gateway with the checkout request defined below.
2. Order Service retrieves the specified cart from Cart Service using `GET /api/v1/carts/{cartId}`. Cart Service is the source of truth for cart ownership and its items. Its response supplies the associated `userId` for a registered customer or `null` for a guest; Order Service must not take `userId` from the client.
3. Order Service retrieves current product information, names, prices, and currencies from Product Service for the cart's products. Product Service is the price and currency source of truth.
4. Order Service rejects the checkout if the product prices have different currencies. It does not convert currencies. For a single-currency cart, Order Service maps cart lines to order lines, retains product IDs, product-name and unit-price snapshots and quantities, calculates the initial total, and persists a `PENDING` order before acknowledging the request.
5. After the order is persisted, Order Service continues the asynchronous checkout flow and publishes `order.created`. Inventory Service consumes it, checks availability, and attempts to reserve the requested quantities. The initial response is an acknowledgement, not confirmation.
6. On `inventory.reserved`, Order Service advances the order to `VALIDATING_PRICE` and asks Product Service to validate current prices again. The event's exact payload and reservation-reference shape are not defined.
7. If prices are unchanged, Order Service marks the order `CONFIRMED` and publishes `order.confirmed`. If prices changed, it marks `PRICE_CHANGED`; if validation fails technically until retries are exhausted, it marks `VALIDATION_FAILED`.
8. The state document specifies that a failed reservation results in `REJECTED` and does not proceed to price validation. The architecture lists `inventory.reservation_failed`; the successful-only checkout sequence does not define the failure branch, its payload, or subsequent compensation behavior.

The product-name and unit-price snapshots must be retained on each order line so that later product catalog edits do not rewrite historical orders. The initial snapshots also provide the comparison basis for final price validation. Taxes, discounts, and shipping are excluded from this initial total. Intermediate calculations retain four decimal places; the final amount is rounded `HALF_UP` to the currency's ISO 4217 minor unit.

### Resolved initial checkout API contract

These are adopted design decisions for the Order Service contract. The central architecture repository is not modified by this document.

Request:

```http
POST /api/v1/orders
Content-Type: application/json
```

```json
{
  "cartId": "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"
}
```

`cartId` is required and identifies the cart that Order Service fetches from Cart Service. The request must not contain `userId`, product items, quantities, currency, prices, subtotals, or totals. Cart Service supplies the cart's user association and items; Product Service supplies product snapshots and currency.

For registered customers, Cart Service returns the associated `userId`; for guests it returns `userId: null`. When authentication is implemented, authenticated cart ownership must be verified. Guest cart access requires an appropriate ownership mechanism or guest credential: knowing a cart UUID alone is not sufficient authorization. The specific credential/ownership mechanism remains an implementation and service-contract requirement.

All products in one order must use the same currency. Product Service determines each product's currency; the client cannot select or override the order currency. Mixed-currency carts are rejected, with no implicit conversion.

Successful response:

```http
HTTP/1.1 202 Accepted
Content-Type: application/json
```

```json
{
  "orderId": "11111111-1111-4111-8111-111111111111",
  "status": "PENDING",
  "message": "Order accepted for processing"
}
```

The order must be persisted before this response is returned. The service must not fabricate an `orderId` or acknowledge checkout that has not been recorded. `202 Accepted` confirms asynchronous processing has begun; it does not mean the order is finally confirmed.

### Implementation requirements still pending

- Implement the request and response DTOs, validation, and controller contract without accepting client-supplied identity, items, or monetary data.
- Implement Cart Service retrieval and obtain the cart's authoritative `userId` and items; define and enforce registered-cart ownership and the guest-cart credential/ownership mechanism before exposing guest checkout.
- Implement Product Service reads, currency consistency checks/rejection, snapshot creation, and order total calculation from Product Service values.
- Persist the `PENDING` order before returning `202 Accepted`; only return an ID for an order that was actually recorded.
- Complete asynchronous event publication and processing. Preserve the documented seven statuses and separately resolve event schemas, failure handling, ordering, retries, and compensation as described below.

### Checkout behavior documented versus unresolved

| Situation | Documented behavior | Still unresolved |
| --- | --- | --- |
| Inventory reservation fails | `architecture.md` lists `inventory.reservation_failed`; `order-states.md` shows `RESERVING_INVENTORY` → `REJECTED` and says the order does not proceed to price validation. | The checkout sequence omits this branch. Confirm the event contract/payload and define whether/how inventory compensation or other follow-up occurs. |
| Final price validation detects a change | `order-states.md` requires `PRICE_CHANGED` and prohibits confirming an order whose prices changed. | The checkout document is incomplete and does not establish the complete customer-facing behavior, event publication, or reservation release/compensation after this status. Do not infer these rules. |

## 6. Proposed PostgreSQL Model

These are relational design proposals, not migration SQL.

### `orders`

| Column | Type | Constraints |
| --- | --- | --- |
| `id` | `UUID` | Primary key, not null |
| `user_id` | `UUID` | Nullable User Service reference; no cross-service foreign key |
| `status` | `VARCHAR(32)` | Not null; check constraint limited to the seven documented status values |
| `total_amount` | `NUMERIC(19,4)` | Not null; exact decimal amount. Store the final payable value rounded to the applicable currency minor unit. |
| `currency_code` | `CHAR(3)` | Not null; ISO 4217 code used to determine minor-unit rounding |
| `inventory_reservation_id` | `UUID` | Nullable; one optional scalar reference, no cross-service foreign key. The supplied Inventory OpenAPI contract defines reservation IDs as UUIDs. |
| `created_at` | `TIMESTAMPTZ` | Not null |
| `updated_at` | `TIMESTAMPTZ` | Not null |
| `status_changed_at` | `TIMESTAMPTZ` | Not null |
| `confirmed_at` | `TIMESTAMPTZ` | Nullable; optional lifecycle convenience |

Primary key: `id`. A candidate index is `(status, created_at)` for locating and monitoring orders by current workflow state and age. The nullable reservation ID is unique when present so one Inventory reservation cannot be attached to multiple orders.

### `order_items`

| Column | Type | Constraints |
| --- | --- | --- |
| `id` | `UUID` | Primary key, not null |
| `order_id` | `UUID` | Not null; foreign key to `orders.id` |
| `line_number` | `INTEGER` | Not null |
| `product_id` | `UUID` | Not null; external Product Service reference, no foreign key |
| `product_name_snapshot` | `TEXT` | Not null |
| `quantity` | `INTEGER` | Not null; whether to enforce `quantity > 0` is a validation rule to confirm |
| `unit_price_snapshot` | `NUMERIC(19,4)` | Not null; exact decimal snapshot, retaining up to four fractional places |

Primary key: `id`; unique constraint: `(order_id, line_number)`. This supports stable item references and unique line numbering within an order. No uniqueness constraint on `product_id` is proposed because repeated product lines are not ruled out by the documentation.

### `outbox_events` (V2 persistence foundation)

The V2 migration adds the transactional outbox table without changing V1:

| Column | Type | Constraints |
| --- | --- | --- |
| `id` | `UUID` | Primary key, not null |
| `event_type` | `VARCHAR(100)` | Not null; `order.created` for the event described here |
| `aggregate_type` | `VARCHAR(100)` | Not null; `Order` |
| `aggregate_id` | `UUID` | Not null; the associated order ID |
| `payload` | `JSONB` | Not null; serialized minimal order-created payload |
| `created_at` | `TIMESTAMPTZ` | Not null |
| `published_at` | `TIMESTAMPTZ` | Nullable; null identifies an unpublished record |

The `(published_at, created_at)` index supports ordered queries for unpublished records. Order and outbox rows are persisted in the same transaction. This is only the persistence foundation; it does not publish events or guarantee Kafka delivery.

`total_amount` and `unit_price_snapshot` map to Java `BigDecimal` with JPA precision `19` and scale `4`. Monetary calculations must not use `double` or `float`. `currency_code` maps to a three-character ISO 4217 code. Intermediate calculations retain four decimal places; the final payable amount is rounded with `HALF_UP` to that currency's ISO 4217 minor-unit precision before persistence. `NUMERIC(19,4)` stores the rounded value exactly while supporting the four-place snapshots and intermediate-derived amount.

### Relationships and indexes

- `orders` 1-to-many `order_items`, with the child foreign key referencing the locally owned order.
- `orders.user_id` is a nullable UUID reference to User Service, allowing guest checkout and without a cross-service foreign key.
- One `orders.inventory_reservation_id` UUID scalar represents zero or one Inventory reservation per order. It is nullable until reservation succeeds; it is not a collection or separate table. Do not add a foreign key into Inventory's database.
- No foreign keys to Cart, Product, Inventory, or User data: each service owns its database.
- `orders.id` and `order_items.id` are primary keys; `(order_items.order_id, order_items.line_number)` is unique.
- Add `orders(status, created_at)` as a workflow/operations index and `(orders.user_id, orders.created_at)` for a user's order history. Additional event or reservation indexes depend on contracts and access patterns not yet documented.
- Deletion/retention policy is not specified. Historical-order preservation argues against cascading deletion of order lines, but retention behavior needs confirmation.

Monetary representation and scope are decided for the initial implementation: Java `BigDecimal`, PostgreSQL `NUMERIC(19,4)`, ISO 4217 three-letter currency, four-place intermediate calculations, and `HALF_UP` rounding of the final payable amount to the currency's minor unit. Taxes, discounts, and shipping are out of scope. An order is single-currency; mixed-currency carts are rejected without conversion.

The supplied Inventory OpenAPI contract specifies UUID for `StockReservationResponse.id`, `orderId`, and reservation endpoint `reservationId`; therefore, `inventory_reservation_id` is a nullable UUID. The at-most-one-per-order cardinality is represented by one scalar column, not a reservation table. Its uniqueness constraint prevents one reservation identifier from being associated with more than one order.

## 7. Business Invariants

### Explicitly documented

- Only Order Service changes the order lifecycle status.
- An order is confirmable only after successful inventory reservation.
- An order is not confirmable when product prices have changed.
- A temporary Product Service technical failure is not interpreted as a price change.
- Price-validation failures are retried before `VALIDATION_FAILED`.
- Inventory reservation failure results in `REJECTED`, and a rejected order does not proceed to price validation.
- Product Service is the source of truth for current prices.
- Order lines retain product-name and price snapshots.
- An order has at most one Inventory reservation; its optional reference is absent before successful reservation.
- Monetary values use `BigDecimal`/`NUMERIC(19,4)` and ISO 4217 currency codes. The final payable amount is rounded `HALF_UP` to the applicable currency's minor unit; taxes, discounts, and shipping are excluded from this initial total.
- The checkout request identifies a cart only by required `cartId`; user identity, items, quantities, currency, and monetary values are not accepted from the client.
- Order Service derives nullable `userId` from the Cart Service response. Product Service supplies item price and currency data.
- Every item in an order uses the same currency; mixed-currency carts are rejected, with no implicit conversion.
- Return `202 Accepted` with `orderId`, `PENDING`, and the documented message only after the order has been persisted. This acknowledges asynchronous processing, not final confirmation.

### Implemented outbox persistence guarantee

`OrderCreationService` saves the `PENDING` order, its items, and one unpublished `order.created` outbox row within the same database transaction. A failure writing either the order aggregate or outbox row rolls back the transaction. The outbox payload currently stores only the documented reservation inputs:

```json
{
  "orderId": "11111111-1111-4111-8111-111111111111",
  "items": [
    {
      "productId": "22222222-2222-4222-8222-222222222222",
      "quantity": 2
    }
  ]
}
```

This is the minimum internal persisted payload needed to correlate an order and request reservation of its products and quantities. It is not yet an approved Kafka wire schema; no producer or consumer is implemented.

### Proposed consistency checks requiring confirmation

- Persisted `total_amount` should equal the sum of each line's quantity multiplied by its persisted unit-price snapshot, rounded only for the final amount according to the currency policy.
- A successful reservation reference should correlate to the order that reached price validation and use the identifier type defined by Inventory Service.
- Order line quantity should be valid for reservation; positivity and maximums are not stated in the architecture documents.
- If `confirmed_at` is retained, it should be set when and only when the order reaches `CONFIRMED`.
- Terminal states should not be overwritten by stale or duplicate events; exact conflict handling remains an implementation decision.

## 8. Event Interactions

| Event | Producer → consumer | Domain effect documented |
| --- | --- | --- |
| `order.created` | Order Service → Kafka → Inventory Service | Requests stock validation/reservation for order items. |
| `inventory.reserved` | Inventory Service → Kafka → Order Service | Successful reservation permits the transition to `VALIDATING_PRICE`. |
| `inventory.reservation_failed` | Inventory Service → Kafka → Order Service | Reservation failure transitions the order to `REJECTED`. The state document describes the failure; the architecture lists the event name. |
| `order.confirmed` | Order Service → Kafka | Published after unchanged prices and successful confirmation in the checkout sequence. |
| `order.rejected` | Order Service → Kafka | Listed as an architecture event example, but its precise publication rule/payload is not mapped in the checkout or state documents. |

The source documents do not define event schemas, event IDs, keys/partitioning, delivery guarantees, schema versioning, or complete payloads. At minimum, the events need an order correlation identifier; inventory reservation needs the product identifiers and quantities. The outbox foundation persists `order.created` with only those minimum fields (`orderId` and `items` containing `productId` and `quantity`). That internal shape is not a finalized Kafka contract. Reservation-reference, failure-reason, and price-validation details require explicit contracts. Do not assume price-change or validation-failed events exist: none are documented.

## 9. Architectural Concerns

| Topic | Documented requirement? | Assessment / recommendation |
| --- | --- | --- |
| Transactional Outbox | Persistence foundation implemented. | V2 stores an unpublished `order.created` record atomically with the order and items; `published_at IS NULL` identifies pending records. No publisher, retry/claim mechanism, Kafka integration, or delivery guarantee is implemented. |
| Idempotent event processing | Not specified. | Recommended before consumers are implemented. Define event IDs and deduplicate processed messages, or otherwise make each transition safely repeatable. |
| Duplicate Kafka messages | Not specified. | Consumer logic should anticipate redelivery unless delivery semantics guarantee otherwise. Duplicate `inventory.reserved` must not cause repeated validation or conflicting terminal updates; exact deduplication storage and guarantees need agreement. |
| Concurrent order status updates | Not specified. | Consider optimistic versioning or conditional status updates so concurrent events cannot regress/overwrite a later state. A `version` column is a possible later schema addition, not included in the minimal proposal. |
| Reservation expiration and compensation | Explicitly deferred. | `order-states.md` says release and compensation workflows will be detailed during implementation. Decide reservation TTL and what happens after price change or validation failure while stock is reserved. Do not add statuses without an architecture decision. |
| Product Service price-validation retries | Retries are required before `VALIDATION_FAILED`; policy unspecified. | Define retryable errors, attempt limit, timeout/backoff, and how exhausted attempts are recorded. A technical failure must remain distinct from a price difference. These parameters are open, not invented here. |

## 10. Open Questions and Decisions Requiring Confirmation

1. What are the Product Service price, currency, and product-name contracts, including the precise response and error behavior needed to reject mixed-currency carts?
2. The supplied Inventory OpenAPI contract defines reservation IDs as UUID. What event payload and reservation-ID uniqueness guarantees should Order Service rely on?
3. Inventory failure is shown as `REJECTED` in `order-states.md`, and `architecture.md` lists `inventory.reservation_failed`; what is the complete failure payload and what compensation or follow-up behavior is required?
4. The state document assigns `PRICE_CHANGED` when revalidation detects changed prices and forbids confirmation. What is the complete customer-facing behavior, event publication, and inventory release/compensation behavior after that result?
5. The checkout document's final price-validation note is truncated. What was its intended complete rule? Do not infer it from the fragment.
6. How will order-status retrieval be authorized for registered and guest customers? The request and cart-response identity source are decided, but authentication and secure status access are not implemented.
7. Should the accepted `cartId` be retained on the Order for traceability? What exact guest-cart ownership mechanism or credential will Cart Service require, and how will Order Service pass it securely?
8. What exact status transition/publication ordering is intended between saving `PENDING`, entering `RESERVING_INVENTORY`, and dispatching `order.created`? The initial order and outbox record are now persisted together, but no dispatcher exists.
9. What finalized Kafka payload/envelope, event IDs, schema/version strategy, Kafka keys, and delivery/idempotency guarantees should be used? The outbox currently stores only the minimum internal payload fields and is not a versioned wire contract.
10. Should `order.rejected`, `PRICE_CHANGED`, and `VALIDATION_FAILED` result in events? The architecture lists `order.rejected`; the other terminal-event mappings are absent.
11. What are the price validation retry limits and criteria for technical failure, and how are timeout/outage conditions distinguished from a genuine price change?
12. What is the reservation expiry and compensation behavior if price validation changes/fails after stock was reserved?
13. What are order retention/deletion and audit/history requirements? Is current status plus timestamps sufficient, or is a status-history table required?
14. What quantity limits and empty-cart behavior apply? Should line quantity and order line-count constraints be enforced in the database?
15. Are payments in or out of this checkout workflow? `system-context.md` says payment is simulated initially, but the checkout sequence does not include payment handling.

## 11. Source Document Gaps and Discrepancies

- No documents were inaccessible. However, the checkout sequence file ends mid-bullet at “The final price validation prevents silently”; its missing continuation cannot be analyzed.
- `checkout-sequence.md` describes the successful reservation and confirmation path. It does not show the failure branch that `order-states.md` defines as `REJECTED`; this is a difference in coverage, not a conflicting state rule.
- `architecture.md` lists `order.rejected` as an example event, while the checkout sequence only specifies `order.confirmed` for the successful path. The exact rejected-event trigger and payload are not stated.
- `order-states.md` defines state transitions but not the exact event publication/update ordering for `PENDING` → `RESERVING_INVENTORY`.
- `system-context.md` allows guest checkout and notes simulated payments. This design now decides that Cart Service returns `userId: null` for a guest and that Order Service derives identity from that response; authentication, guest-cart ownership credentials, order-status authorization, and payment steps remain unresolved implementation/workflow boundaries.

---

This document records the approved domain, persistence, and initial checkout API design alongside implementation notes. The repository includes the Order/OrderItem model, repositories and Flyway migrations, checkout preparation and transactional order/outbox persistence, and the GET order endpoint. No POST controller, Kafka producer or consumer, outbox dispatcher, or Inventory integration is implemented.

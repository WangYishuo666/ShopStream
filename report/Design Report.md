# ShopStream — Design Report

Distributed E-Commerce Platform · Semester Project
Spring Boot 3.2 · Spring Cloud 2023.0.0 · Kafka · MySQL · Redis · Elasticsearch · Docker Compose

---

## 1. Goal

Build an e-commerce backend as a set of small services that (a) each own their
data, (b) talk to each other only over REST or Kafka, (c) are found by name, (d)
read their configuration from one place, and (e) are reachable through a single
entry point. The whole system must start with one `docker compose up --build`.

The functional story: a customer browses and searches the catalogue, puts items
in a cart, checks out; the order becomes `PENDING`, stock is reserved
asynchronously, and the order ends up `CONFIRMED` or `REJECTED`, with a
notification written for either outcome.

---

## 2. Architecture

```
                       Client (Postman)
                              |
                     http://localhost:8080
                              |
        +----------------------------------------------+
        |  api-gateway  (Spring Cloud Gateway)          |
        |  routes by path, StripPrefix(1), X-Request-Id |
        +----------------------------------------------+
          |            |             |            |
   /api/products  /api/orders   /api/carts   /api/search
          |            |             |            |
     product-1/2    order-service  cart-service  search-service
     (MySQL,Redis)  (MySQL)        (Redis)       (Elasticsearch)
          |            |
          |            +---- Feign (lb) ---> product-service
          |
          +============ Kafka ============+
          |   order-events                |
          |   inventory-events            |
          |   product-events              |
          +-------------------------------+
                        |
                 notification-service (log only)

   discovery-server (Eureka 8761)   config-server (8888, native folder)
```

Five business services, three infrastructure services, two cross-cutting
concerns (discovery, configuration) and one entry point. Every arrow is either
an HTTP call resolved by service name or a Kafka event; there is no shared
database and no direct container-to-container URL anywhere in the code.

---

## 3. Services and responsibilities

| Service | Port | Storage | Responsibility | Key classes |
|---|---|---|---|---|
| api-gateway | 8080 (only published) | – | Routing, strip prefix, request id | `GatewayRoutesConfig`, `RequestIdGlobalFilter` |
| product-service (×2) | 8080 | MySQL `productdb`, Redis | Product CRUD, Redis cache, stock reservation, product events | `ProductController`, `ProductService`, `StockReservationService`, `OrderEventListener` |
| order-service | 8081 | MySQL `orderdb` | Order creation (PENDING), prices via Feign, inventory listener | `OrderService`, `ProductClient`, `InventoryEventListener` |
| cart-service | 8082 | Redis | Cart CRUD, TTL, checkout | `Cart`, `CartService`, `CartController` |
| search-service | 8083 | Elasticsearch | Index maintenance, `/search` | `ProductDocument`, `ProductEventListener`, `SearchService` |
| notification-service | 8084 | – | One log line per final order status | `NotificationListener` |
| discovery-server | 8761 | – | Eureka registry | `EurekaServerApplication` |
| config-server | 8888 | `config-repo/` | Central configuration | `ConfigServerApplication` |

---

## 4. Data design

**One database per service.** `mysql-product` owns `productdb`, `mysql-order`
owns `orderdb`; they are separate containers with separate named volumes, so a
service can only reach its own schema. `cart-service` and `search-service` have
no relational database at all — their store *is* Redis and Elasticsearch.

**Redis (cart).** `Cart` is a `@RedisHash("carts")` entity keyed by `userId`,
holding a list of `CartItem` and a `@TimeToLive` of 604800 seconds (7 days).
Serialization is `StringRedisSerializer` for keys and
`GenericJackson2JsonRedisSerializer` for values.

**Redis (product cache).** `GET /products/{id}` is `@Cacheable("products")`.
Updates and deletes evict the entry through `@CacheEvict`; a stock reservation
evicts it explicitly with `CacheManager`, because the entity changes inside
`StockReservationService` rather than through `ProductService`.

**Elasticsearch mapping.** Explicit, not dynamic:

| Field | Type | Why |
|---|---|---|
| `name` | `Text` | full-text match |
| `description` | `Text` | full-text match |
| `category` | `Keyword` | exact filter |
| `price` | `Double` | range filter |
| `stock` | `Integer` | exact filter / display |

`id` is the document id, so a replayed `ProductCreated` overwrites instead of
duplicating.

---

## 5. Communication design

### 5.1 Synchronous (only where an answer is needed)

- **order → product**: `@FeignClient(name = "product-service", path = "/products")`.
  The price of every line comes from the product service; no price is trusted
  from the client. Feign + LoadBalancer spread the calls over the two product
  instances.
- **cart → order**: `@FeignClient(name = "order-service", path = "/orders")`.
  Checkout posts the cart items and only clears the cart when the order was
  accepted (`PENDING` or `CONFIRMED`).

### 5.2 Asynchronous (state changes that can wait)

| Topic | Key | Events | Producer | Consumers |
|---|---|---|---|---|
| `order-events` | order id | `OrderPlaced`, `OrderConfirmed`, `OrderRejected` | order-service | product-service, notification-service |
| `inventory-events` | order id | `StockReserved`, `StockRejected` | product-service | order-service, notification-service |
| `product-events` | product id | `ProductCreated`, `ProductUpdated`, `ProductDeleted` | product-service | search-service |

Three partitions each, one replica, created by `TopicBuilder` in
`KafkaTopicConfig`. The message key equals the aggregate id, so all events of
one order (or one product) land on the same partition and stay ordered.

Sequence for a successful order:

```
client -> gateway -> order-service : POST /api/orders
order-service  : save order PENDING, publish OrderPlaced(orderId, items)
product-service: reserve stock in one transaction, publish StockReserved(orderId)
order-service  : status = CONFIRMED, publish OrderConfirmed(orderId)
notification   : "[EMAIL] order ... CONFIRMED ..."
```

A rejected order follows the same path with `StockRejected` / `OrderRejected`,
and the reason travels in the payload.

### 5.3 Why one event class per topic and not a class per event

All four services share the exact same package and class names for
`OrderEvent`, `InventoryEvent` and `ProductEvent` (`com.shopstream.events`).
Spring's `JsonSerializer` writes the fully qualified class name into the
`__TypeId__` header, and the consumer can resolve it because the class exists
with the same name on its side. The event *type* (`OrderPlaced`,
`StockReserved`, …) is a field, so one topic has one class and a `switch` on
`eventType` — no polymorphic deserialization, no per-event classes.

Consumers wrap the JSON deserializer in `ErrorHandlingDeserializer`: a record
that cannot be converted (for example a message left over from an older
version with a different class name) is logged and skipped instead of killing
the listener.

---

## 6. Reliability

**Idempotent stock reservation.** `processed_orders` has the `orderId` as its
primary key. Inside the same transaction that reduces the stock, the service
inserts the order id; a second delivery of the same `OrderPlaced` hits a
duplicate key, the reservation is reported as `DUPLICATE`, and the stock is not
touched. Because the check and the write are in one transaction, two
concurrent consumers cannot both succeed.

**All-or-nothing reservation.** The service first loops over all lines to check
the stock, then loops again to reduce it. A missing product or an insufficient
quantity rejects the whole order instead of leaving it half reserved.

**Events are published after the commit.** `StockReserved` / `StockRejected`
are sent by the listener after `StockReservationService` returns, i.e. after the
transaction committed, so the system never announces a reservation that was
rolled back.

**Terminal states are final.** The order listener ignores any further inventory
event once the order is no longer `PENDING`, so a redelivered `StockReserved`
cannot overwrite a `REJECTED` order.

---

## 7. Discovery and configuration

`discovery-server` is a plain `@EnableEurekaServer`. Every service registers
with `@EnableDiscoveryClient` and uses `prefer-ip-address`, so a container
registers its IP inside the Docker network. `product-service` runs twice on
purpose: the gateway and Feign see two instances of `PRODUCT-SERVICE` and
round-robin between them.

`config-server` (`@EnableConfigServer`, `native` profile) serves the folder
`config-repo/` from this repository:

- `application.yml` — shared: Kafka serializers, the three topic names, Eureka,
  logging.
- `product-service.yml`, `order-service.yml`, `cart-service.yml`,
  `search-service.yml`, `notification-service.yml` — port, datasource, Redis,
  Elasticsearch, consumer group.

Services import it with `spring.config.import: "optional:configserver:..."`.
The import is `optional` on purpose: a developer can start one service in the
IDE without the config server, and in Compose the config server is a
`depends_on` entry anyway. Environment variables still win over the config
server, which is how one image can serve two product instances and how the
container never needs `localhost`.

---

## 8. Gateway and observability

Four routes, all `lb://`:

| Path | Target | Filter |
|---|---|---|
| `/api/products/**` | `lb://product-service` | `StripPrefix=1` |
| `/api/orders/**` | `lb://order-service` | `StripPrefix=1` |
| `/api/carts/**` | `lb://cart-service` | `StripPrefix=1` |
| `/api/search/**` | `lb://search-service` | `StripPrefix=1` |

`StripPrefix=1` removes the `/api` segment, so `/api/products/7` reaches the
product service as `/products/7` — the controller mapping is `/products`.

`RequestIdGlobalFilter` runs before routing (`Ordered = -1`): it takes
`X-Request-Id` from the incoming request or generates a UUID, puts it on the
outgoing request, adds it to the response, and logs
`GET /api/products/7 -> 200 (took 12 ms) [id]`. Because every service logs at
INFO, one id is enough to follow a request across the gateway, product and order
logs.

Only the gateway publishes a port (`8080:8080`). Every other service is
reachable only inside `shopstream-net`; the databases, Kafka, Redis and
Elasticsearch have no host port at all.

---

## 9. Verification

Performed on the local machine (Windows, Docker 29.8, Compose v5.5.1) against
the real containers, not mocks:

| Check | Expected | Observed |
|---|---|---|
| `docker compose config` | valid, 14 services | valid, 14 services |
| Order total from Feign | price × quantity | 4 × 12.34 = **49.36** |
| Order status after stock answer | `CONFIRMED` | `CONFIRMED` within ~1 s |
| Stock after three orders (2+3+4) | 50 − 9 = 41 | **41** |
| Idempotency table | one row per order | 3 rows, replay did not re-deduct |
| Cache behaviour | one DB hit, then Redis | one `cache miss` log, key `products::5` in Redis |
| Event key | product id | `product-events` message key `5`, `eventType=ProductCreated` |
| Notification | one line per final status | `[EMAIL] order ... CONFIRMED ...` |

---

## 10. Limitations and next steps

- The search index is fed by events; a cold Elasticsearch node is filled once
  at start-up by `IndexBootstrap`, which pulls the catalogue from
  `product-service` through Eureka. The bootstrap is best-effort: it retries a
  few times and then leaves the work to `product-events`, so it never blocks
  start-up.
- Notification is a log line by design (the assignment asks for "emails"); a
  real implementation would add a mail adapter and a dead-letter topic.
- Kafka runs as a single broker with replication factor 1 — enough for the
  assignment, not for production.
- `order-service` still contains an unused `RestTemplateConfig` and a
  `product.service.url` property from Step 1; Feign replaced them and they can
  be deleted.

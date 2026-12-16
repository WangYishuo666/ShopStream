# ShopStream — A Distributed E-Commerce Platform

Semester project for the Distributed Systems / Microservices course.
Five Spring Boot business services, three infrastructure services, one Kafka
event backbone, one API gateway, and one command to start everything.

---

## 1. What the system does

A customer browses the catalogue, searches it, puts products into a shopping
cart, and checks out. Checkout creates an order, the product service reserves
the stock, and the final decision travels back to the order as a Kafka event.
Nothing is called synchronously across a service boundary except the two calls
that must return an answer (order → product for prices, cart → order for
checkout), and those go through Feign clients resolved by service name.

```
                     Client (Postman / curl / browser)
                                   |
                        http://localhost:8080
                                   |
                        +--------------------+
                        |    api-gateway     |  X-Request-Id filter
                        | Spring Cloud GW    |  StripPrefix(1)
                        +--------------------+
                          |      |      |     |
              /api/products  /api/orders  /api/carts  /api/search
                          |      |      |     |
                    product   order   cart   search
                    (MySQL)  (MySQL) (Redis) (Elasticsearch)
                       |        |
                       |        +---- Feign ----> product
                       |        |
                       +-- Kafka: order-events / inventory-events / product-events
                                        |
                                  notification (log only)

        discovery-server (Eureka, 8761)  <-- every service registers
        config-server    (8888)          <-- shared + per-service configuration
```

---

## 2. Services

| Service | Folder | Port (inside the network) | Own storage | Responsibility |
|---|---|---|---|---|
| api-gateway | `api-gateway/api-gateway` | 8080 (**the only published port**) | – | Single entry point, routing, `X-Request-Id` |
| product-service | `product-service` | 8080 | MySQL `productdb` + Redis cache | Product CRUD, stock reservation, publishes product events |
| order-service | `order-service` | 8081 | MySQL `orderdb` | Creates orders (PENDING), consumes inventory events |
| cart-service | `cart-service` | 8082 | Redis | Shopping cart, checkout |
| search-service | `search-service` | 8083 | Elasticsearch | Product search index and `/search` |
| notification-service | `notification-service` | 8084 | – | Logs one "email" per final order status |
| discovery-server | `eureka-server` | 8761 | – | Service registry |
| config-server | `config-server` | 8888 | – | Central configuration, backed by `config-repo/` |

Two instances of `product-service` run (`product-service-1`, `product-service-2`)
so that client side load balancing can be demonstrated.

---

## 3. Technology

- Java 17, Spring Boot 3.2.0, Spring Cloud 2023.0.0
- Spring Cloud Gateway, Eureka, Config Server, OpenFeign, LoadBalancer
- Apache Kafka 3.7.0 (single broker, KRaft mode, no Zookeeper)
- MySQL 8.0 (one container per service), Redis 7.2, Elasticsearch 8.11
- Docker Compose (one file, `docker-compose.yml`)

---

## 4. How to run

```bash
git clone https://github.com/WangYishuo666/ShopStream.git
cd ShopStream
docker compose up -d --build
```

First start takes a few minutes (Maven build inside Docker + Elasticsearch
start-up). Check the state with:

```bash
docker compose ps
```

If you already ran earlier single-container experiments on the same machine,
remove them first — they hold the container names `kafka`, `eureka-server`
and `order-service` and the host port 8080:

```bash
docker rm -f kafka eureka-server order-service product-service
```

Docker Desktop needs roughly 6 GB of RAM for the whole stack.

Everything is reached through the gateway on **http://localhost:8080**.
No other service publishes a port to the host, so the internal network is the
only way to reach them.

Eureka (8761) is not published to the host either. To show it during the demo,
either add a temporary `ports:` entry for `eureka-server` or look at it from
inside the network:

```bash
docker compose exec api-gateway curl -s http://eureka-server:8761/eureka/apps -H "Accept: application/json"
```

Stop everything:

```bash
docker compose down          # keeps the named volumes (data survives)
docker compose down -v       # also deletes the data volumes
```

---

## 5. API, all through the gateway

### Products

| Method | Path | Body / notes |
|---|---|---|
| POST | `/api/products` | `{"name":"Phone","description":"...","category":"electronics","price":499.00,"stock":50}` |
| GET | `/api/products` | list all |
| GET | `/api/products/{id}` | cached in Redis (`products::<id>`) |
| PUT | `/api/products/{id}` | same body as POST; evicts the cache entry |
| DELETE | `/api/products/{id}` | evicts the cache entry, publishes `ProductDeleted` |

### Orders

| Method | Path | Body / notes |
|---|---|---|
| POST | `/api/orders` | `{"items":[{"productId":1,"quantity":2}]}` → `201`, status `PENDING` |
| GET | `/api/orders/{id}` | `PENDING` / `CONFIRMED` / `REJECTED` |

### Cart

| Method | Path | Notes |
|---|---|---|
| GET | `/api/carts/{userId}` | current cart |
| POST | `/api/carts/{userId}/items` | `{"productId":1,"quantity":2}` |
| PUT | `/api/carts/{userId}/items/{productId}` | `{"quantity":5}` |
| DELETE | `/api/carts/{userId}/items/{productId}` | remove one item |
| DELETE | `/api/carts/{userId}` | empty the cart |
| POST | `/api/carts/{userId}/checkout` | sends the cart to order-service and clears it only if the order was accepted |

**Cart expiry:** carts are stored with `@RedisHash("carts")` and
`@TimeToLive`. The TTL is **604800 seconds = 7 days**; it is configurable with
`app.cart.ttl-seconds`.

### Search

| Method | Path | Notes |
|---|---|---|
| GET | `/api/search?q=phone&category=electronics&minPrice=100&maxPrice=800&page=0&size=20` | text query on name + description, optional category, optional price range, paging |

`q` is matched with a `match` query against `name` and `description`. When only
`q` is given the derived repository method is used; the combined case is built
with `ElasticsearchOperations` and a `CriteriaQuery`.

The index is filled by `product-events`. On top of that, `IndexBootstrap` runs
once after start-up and pulls the current catalogue from `product-service`
(resolved through Eureka) so a brand new Elasticsearch node is never empty
while MySQL already holds products. Documents whose product disappeared are
removed at the same time.

---

## 6. Events

| Topic | Key | Event types | Producer | Consumers |
|---|---|---|---|---|
| `order-events` | `orderId` | `OrderPlaced`, `OrderConfirmed`, `OrderRejected` | order-service | product-service, notification-service |
| `inventory-events` | `orderId` | `StockReserved`, `StockRejected` | product-service | order-service, notification-service |
| `product-events` | `productId` | `ProductCreated`, `ProductUpdated`, `ProductDeleted` | product-service | search-service |

All topics are created with `NewTopic` / `TopicBuilder`, **3 partitions** each,
one replica (single broker). Events are JSON (`JsonSerializer` /
`JsonDeserializer`) and the key is the order id / product id, so all events of
one order stay on the same partition and therefore in order.

Consumer groups: `product-service`, `order-service`, `search-service`,
`notification-service`.

### Event flows

1. `POST /api/orders` → order saved as `PENDING` → `OrderPlaced` on `order-events`.
2. product-service consumes `OrderPlaced` and reserves the stock **inside one
   database transaction**, then publishes `StockReserved` or `StockRejected` on
   `inventory-events` (after the commit, never before).
3. order-service consumes `inventory-events` and flips the order to `CONFIRMED`
   or `REJECTED`, then publishes `OrderConfirmed` / `OrderRejected`.
4. notification-service logs one `[EMAIL] ...` line per final status.

**Idempotency:** product-service stores every processed order id in the
`processed_orders` table inside the same transaction that reduces the stock.
A redelivered `OrderPlaced` finds the row, reports `DUPLICATE`, and the stock is
not touched again.

---

## 7. Configuration

`config-server` serves `config-repo/` (a folder in this repository, `native`
profile):

- `config-repo/application.yml` – shared values: Kafka serializers, topic
  names, Eureka, logging.
- `config-repo/<service>.yml` – per service: port, datasource, Redis,
  Elasticsearch, consumer group.

Every service reads it through
`spring.config.import: "optional:configserver:..."`, so a service still starts
when the config server is not running (useful in the IDE).

Database URLs, Kafka settings and topic names are **not** hard-coded in the
services: inside containers they come from environment variables, on the host
from `application.yml`. No container configuration points at `localhost`.

---

## 8. Project layout

```
ShopStream/
├── api-gateway/api-gateway/     # Spring Cloud Gateway + X-Request-Id filter
├── product-service/             # products, stock, product events, Redis cache
├── order-service/               # orders, inventory listener, Feign to product
├── cart-service/                # Redis cart + checkout via Feign
├── search-service/              # Elasticsearch index + /search
├── notification-service/        # "emails" as log lines
├── eureka-server/               # discovery-server
├── config-server/               # Spring Cloud Config Server
├── config-repo/                 # the configuration it serves
├── report/                      # design report and demo script
├── docker-compose.yml           # the whole system
└── README.md
```

---

## 9. Things worth knowing

- `product-service` runs twice (`product-service-1`, `product-service-2`); the
  gateway and the Feign client load balance between them because both register
  the same service name in Eureka.
- Stock is reserved with a two-pass loop: first every line is validated, then
  the quantities are reduced, so a partially reserved order can never be
  committed.
- The gateway strips exactly one prefix segment, so `/api/products/1` reaches
  product-service as `/products/1`.
- Every request through the gateway gets an `X-Request-Id` (or keeps the one the
  client sent). The gateway logs `method path -> status (took N ms)` with the
  same id, which is what makes a single request traceable across the logs.
- Consumers use `ErrorHandlingDeserializer`: a record that cannot be mapped to
  an event class (for example an old message with another class name in its
  `__TypeId__` header) is logged and skipped instead of stopping the listener.

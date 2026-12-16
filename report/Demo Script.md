# ShopStream — 15 minute demo script

Everything is shown through the gateway: `http://localhost:8080`.
Open three terminals before you start:

- T1: `docker compose ps` and gateway logs (`docker compose logs -f api-gateway`)
- T2: product / order / notification logs (`docker compose logs -f product-service-1 order-service notification-service`)
- T3: free for `redis-cli` and `mysql`

Postman: import `postman/ShopStream.postman_collection.json`.

---

## 0:00 – 0:30 · What you are looking at

"This is ShopStream: five business services, a Kafka backbone, Redis,
Elasticsearch, two MySQL databases, Eureka, a config server and one gateway.
The only port published to the host is 8080."

```bash
docker compose ps
```

Point at the list: `mysql-product`, `mysql-order`, `kafka`, `redis`,
`elasticsearch`, `config-server`, `eureka-server`, three instances of the app
gateway/product… and note that only one line has a port mapping.

---

## 0:30 – 2:30 · Architecture in one minute

Show the diagram in `report/Design Report.md` (section 2):

- client → gateway → four routes with `StripPrefix(1)`
- order → product and cart → order over Feign, by **service name**, no URLs
- three Kafka topics carrying the state changes
- Eureka for discovery, config-server for configuration

Say the one sentence that matters: "No service has a connection string to
another service, and no service shares a database with another service."

---

## 2:30 – 5:00 · Catalogue and search (Step 1 + Step 3)

1. Postman → **Products → Create product** (headphones, electronics, 149.90, 50 in stock).
   Response: `201` with the generated id.
2. **Get product by id** → 200. Run it twice, then show the cache:

   ```bash
   docker compose exec redis redis-cli -a shopstream-redis keys "products::*"
   docker compose exec redis redis-cli -a shopstream-redis get "products::<id>"
   ```

   "The second GET never touched MySQL — the log line `cache miss` appears once."

3. **Update product** (price 179) then **Get** again → the value changed and the
   Redis key was evicted and refilled.

4. Search:

   ```
   GET /api/search?q=headphones
   GET /api/search?q=headphones&category=electronics&minPrice=100&maxPrice=200&page=0&size=20
   ```

   "The index is maintained by `product-events`: create/update/delete in the
   product service, and the document appears, changes or disappears in
   Elasticsearch."

   If the index is empty (fresh stack), create one more product and re-run the
   query — that is the event doing the work, say it out loud.

---

## 5:00 – 7:30 · Cart in Redis (Step 4)

1. **Cart → Add item** (`userId=user-1`, productId, quantity 2).
2. **Get cart** → the cart JSON.
3. Show the TTL:

   ```bash
   docker compose exec redis redis-cli -a shopstream-redis ttl "carts::user-1"
   ```

   "Just under 604800 — seven days — because the entity carries
   `@TimeToLive`."

4. **Change quantity** to 5, **Remove item**, **Add** again.
5. **Checkout** → returns the created order. Then **Get cart** → empty.
   "The cart is cleared only because the order was accepted; if order-service
   had refused, the cart would still be there."

---

## 7:30 – 11:00 · Kafka round trip (Step 2)

1. Place an order in Postman → response says `PENDING`.
   Say: "Nothing has been decided yet. This is the event being on its way."
2. Switch to T2 and read the sequence out loud as it appears:

   ```
   order-service      : Order ... placed with 1 line(s), total ...
   product-service    : Received OrderPlaced for order ...
   product-service    : Stock reserved for order ...
   order-service      : Order ... CONFIRMED
   notification-service: [EMAIL] order ... CONFIRMED ...
   ```

3. **Get order** → `CONFIRMED`. **Get product** → stock reduced by the quantity.
4. Show the message key in Kafka (proves the ordering guarantee):

   ```bash
   docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
     --bootstrap-server localhost:9092 --topic product-events \
     --from-beginning --max-messages 2 --property print.key=true
   ```

   "The key is the product id, so every event of one product stays on one
   partition and arrives in order."

5. Two product instances, load balanced:

   ```bash
   docker compose exec api-gateway curl -s http://eureka-server:8761/eureka/apps -H "Accept: application/json"
   ```

   Or simply point out that `product-service-1` and `product-service-2` both
   register `PRODUCT-SERVICE`. Feign and the gateway pick between them.

---

## 11:00 – 13:00 · Idempotency and gateway tracing

1. Replay the same `OrderPlaced` message by hand — easiest is to send it again
   with the console producer, or simply re-run the same POST with the same body
   after copying the order id into `processed_orders`.
2. Show the table and the log:

   ```bash
   docker compose exec mysql-product mysql -uroot -proot123456 \
     -e "select * from productdb.processed_orders;"
   ```

   "The order id is the primary key of `processed_orders`. A second delivery is
   reported as DUPLICATE and the stock is not reduced again."

3. Gateway request id:

   ```bash
   docker compose logs --tail=5 api-gateway
   ```

   "Every request gets an `X-Request-Id`, and the same id is in the response
   header, so one id is enough to grep a request across all service logs."

---

## 13:00 – 14:00 · Configuration and discovery

- `config-server` serves `config-repo/`: show the shared `application.yml` with
  the three topic names and one service file with its datasource.
- "Every service imports it with `spring.config.import`, so the topic names and
  the database URLs exist in exactly one place."
- Point at `docker compose ps` again: only the gateway has a port.

---

## 14:00 – 15:00 · Limits and next steps

Say them before the teacher asks:

- the search index is built from events only, so a fresh stack needs one
  product create/update before `/search` returns anything (a startup re-index
  endpoint is the obvious next step);
- one Kafka broker, replication factor 1 — correct for the assignment, not for
  production;
- notification writes an `[EMAIL]` log line on purpose;
- `order-service` still carries the Step-1 `RestTemplateConfig`, unused since
  Feign replaced it.

---

## If something breaks during the demo

| Symptom | Quick fix |
|---|---|
| Gateway returns 503 | the target service is not registered yet: `docker compose logs <service>` and wait for Eureka (30 s leases) |
| Order stays `PENDING` | product-service is not consuming: check `docker compose logs product-service-1` for the listener, and that the topic has 3 partitions |
| `/search` returns 0 hits | index empty: create/update one product, wait 1–2 s |
| Port 8080 busy | a local instance is still running from the IDE: stop it, or `docker compose down` and start again |
| Everything looks stale | `docker compose up -d --build` — images are rebuilt from the current source |

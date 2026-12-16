# ShopStream —— 对齐课件五步的改动清单（已全部落地）

> 这份文件记录的是**已经装进工程**的改动，不再是"请你手动粘贴"的待办。
> 你原来写的每个被改动的文件都留有原件备份：`_backup_original_20261216\`（文件名里的 `__` 就是目录分隔符）。
> 旧的 `OrderPlaced.java` / `StockReserved.java` / `StockRejected.java` 一个都没删、没改。

---

## 1. 我改了你哪几个原有文件（只有 6 个）

| 文件 | 改了什么 | 原来的行为变了吗 |
|---|---|---|
| `product-service/.../product/ProductService.java` | 事件改用统一的 `com.shopstream.events.ProductEvent` 并带商品 id 作 key；`getById` 加 `@Cacheable`；增删改加 `@CacheEvict`；库存监听搬去 `OrderEventListener` | CRUD 方法签名、返回类型、路径都没变 |
| `product-service/src/main/resources/application.yml` | 加 Redis、`app.topics`、`spring.config.import`（optional）、消费者改用 `ErrorHandlingDeserializer` | 数据库地址、端口、Eureka 地址都没动 |
| `product-service/pom.xml` | 加 `data-redis`、`cache`、`spring-cloud-starter-config` | 原有依赖没删 |
| `order-service/.../orderservice/OrderService.java` | 取价从 RestTemplate 换成 Feign `ProductClient`；发 `OrderEvent`（带 orderId key）；`getOrderById` 在事务内初始化 items（修掉 GET 500） | 下单入参、总价算法、PENDING 初始状态都没变 |
| `order-service/src/main/resources/application.yml` | 加 `spring.config.import`（optional）、消费者改用 `ErrorHandlingDeserializer` | 端口 8081、Eureka、Kafka 地址都没动 |
| `order-service/pom.xml` | 加 `openfeign`、`loadbalancer`、`spring-cloud-starter-config` | 原有依赖没删 |

`order-service` 的启动类 **没有动**。`@EnableFeignClients` 写在新增的 `FeignClientsConfig.java` 里。

---

## 2. 我新增了什么

### product-service（新增 7 个类 + 1 个包）
- `com/shopstream/events/`：`ProductEvent`、`OrderEvent`、`InventoryEvent`（与其它服务同包同名，Kafka 类型头才能对上）
- `product/CacheConfig`：Redis 缓存管理器（Step 4.5）
- `product/OrderEventListener`：消费 `order-events` 里 `eventType=OrderPlaced` 的消息（Step 2.5）
- `product/StockReservationService` + `ReservationResult`：两遍循环先全量校验再扣减，事务提交后才发事件
- `product/ProcessedOrder` + `ProcessedOrderRepository`：`processed_orders` 表做幂等（Step 2.8）

### order-service（新增 5 个）
- `com/shopstream/events/OrderEvent`、`InventoryEvent`
- `orderservice/ProductClient`：`@FeignClient(name="product-service", path="/api/products")`（Step 5.3）
- `orderservice/InventoryEventListener`：消费 `inventory-events`，PENDING → CONFIRMED / REJECTED（Step 2.6）
- `orderservice/FeignClientsConfig`：`@EnableFeignClients`（不碰你的启动类）

### 其它
- `config-server/` + `config-repo/`：集中配置（Step 5.2）
- `cart-service/`：`@RedisHash("carts")` + `@TimeToLive`（7 天 = 604800 秒）+ Feign 下单（Step 4）
- `search-service/`：`@Document(indexName="products")` + 组合查询 `/search`（Step 3）
- `notification-service/`：只打 `[EMAIL]` 日志（Step 2.7）
- `api-gateway/api-gateway/`：`GatewayRoutesConfig`（四条路由 + StripPrefix）、`RequestIdGlobalFilter`（X-Request-Id）、`Dockerfile`
- `docker-compose.yml`：14 个服务的完整栈，只有网关 8080 对外（旧的那份在 `_backup_original_20261216\docker-compose.yml.bak`）
- `postman/ShopStream.postman_collection.json`：15 个请求，全部走 8080 网关
- `report/Design Report.md` 与 `report/Demo Script.md`：设计报告与演示脚本
- `patch/`：当初给你手动粘贴用的原件，现在只是留档，可以删

---

## 3. 三个真实 bug（联调时暴露、已修）

1. **旧消息毒死消费者**：`order-events` 里还留着旧代码写的 `com.shopstream.orderservice.OrderPlaced`，新消费者按类型头找不到类，监听器直接抛 `SerializationException` 停摆。修法：三个消费端全改 `ErrorHandlingDeserializer`，坏记录跳过而不是崩。
2. **GET /orders/{id} 必 500**：`Order.items` 是 LAZY，`open-in-view: false`，Jackson 序列化时 session 已关 → `LazyInitializationException`。修法：在事务内 `order.getItems().size()` 预热。
3. **api-gateway 没有 Dockerfile**：compose 里 `build: ./api-gateway/api-gateway` 会直接失败。已补。

---

## 4. 怎么跑

```powershell
cd C:\Users\21727\Desktop\ShopStream
docker compose up -d --build
```

- 全栈对外只开 `http://localhost:8080`
- 想在 VS Code 里本地调试，需要 Redis 在 6379（`docker start shopstream-redis-tmp`）
- 网关路由（统一 stripPrefix(1)）：`/api/products/**`、`/api/orders/**`、`/api/carts/**`、`/api/search/**`

---

## 5. 联调实测结果（2026-12-16）

| 验证项 | 结果 |
|---|---|
| product-service 启动 | `Started ProductServiceApplication in 19.2s` |
| order-service 启动 | `Started OrderServiceApplication in 19.3s` |
| Feign 取价（Step 5.3） | 下单 total=49.36 = 12.34 × 4，价格来自 product-service |
| 商品事件带 key（Step 2.3 / 3.2） | `product-events` 消息 key=`5`、`eventType=ProductCreated`（旧消息 key 为 null） |
| Redis 缓存（Step 4.5） | 两次 GET 只打一次 `cache miss`，Redis 里出现 `products::5` |
| 库存闭环（Step 2.5 / 2.6） | 下单 PENDING → 预留库存 → `inventory-events` → 订单变 `CONFIRMED`，库存 50 → 41 |
| 幂等（Step 2.8） | `processed_orders` 有记录，重放不再重复扣减 |
| compose 校验 | `docker compose config` 通过，14 服务 |

---

## 6. 课件条目 ↔ 文件对照

| 课件 | 落点 |
|---|---|
| 1.1 商品 CRUD | `product/ProductController.java`（你原有） |
| 1.2 POST/GET orders | `orderservice/OrderController.java`（你原有） |
| 1.3 每服务 Dockerfile | 各服务根目录 `Dockerfile` |
| 1.4 每服务一个 MySQL | `docker-compose.full.yml` → `mysql-product` / `mysql-order` + 命名卷 |
| 1.5 全环境变量、无 localhost | 同上 `SPRING_APPLICATION_JSON` |
| 2.2 三 topic / 3 分区 | `orderservice/KafkaTopicConfig.java`（你原有）+ `KAFKA_NUM_PARTITIONS: 3` |
| 2.3 JSON + key | `ProductService.publish` / `OrderService.createOrder` |
| 2.4 PENDING + OrderPlaced | `OrderService.createOrder` |
| 2.5 预留库存 + 发事件 | `StockReservationService` + `OrderEventListener` |
| 2.6 消费 inventory 改状态 | `InventoryEventListener` |
| 2.7 notification | `notification-service/.../NotificationListener` |
| 2.8 幂等 | `ProcessedOrder` / `processed_orders` |
| 3.3–3.5 ES 索引与查询 | `search-service/.../ProductEventListener`、`SearchService`、`SearchController` |
| 4.2–4.4 购物车 | `cart-service/.../Cart`、`CartService`、`CartController` |
| 4.5 商品缓存 | `product/CacheConfig` + `ProductService` 上的 `@Cacheable/@CacheEvict` |
| 5.1 Eureka + 双实例 | `eureka-server` + compose 里的 `product-service-1/-2` |
| 5.2 集中配置 | `config-server` + `config-repo` + 各服务 `spring.config.import` |
| 5.3 Feign | `ProductClient`（order→product）、`OrderClient`（cart→order） |
| 5.4 网关 + StripPrefix | `GatewayRoutesConfig` |
| 5.5 X-Request-Id | `RequestIdGlobalFilter` |
| 5.6 只暴露网关 | `docker-compose.full.yml` 里只有 8080 有 `ports` |

# ShopStream Semester Project
This is a Spring Cloud microservice project for the semester assignment.

## Project Components
1. **Eureka Server**
Service registration and discovery center. All microservices register here.
Annotation: `@EnableEurekaServer`

2. **Order Consumer (Kafka Consumer)**
Listens to the Kafka topic and receives order messages.
After receiving messages, it saves the data into Elasticsearch for searching and stores it in Redis as cache.
Annotations: `@KafkaListener`, `@EnableDiscoveryClient`, `@EnableElasticsearchRepositories`, `@Component`

3. **Zookeeper**
Coordination service for Kafka.

4. **Kafka**
Message broker for asynchronous communication to decouple services.

5. **Redis**
In-memory cache for order data.

6. **Elasticsearch**
Store order information and support fast search.

## Environment
- Java 17
- Spring Boot, Spring Cloud
- Docker & Docker Compose
- Kafka 7.5.0
- Elasticsearch 7.17.14
- Redis 7

## How to Run
1. Start middleware containers
```bash
docker-compose up -d
This starts Zookeeper, Kafka, Redis and Elasticsearch.

2. Start Eureka Server
Run the Eureka main application class.
Eureka dashboard: `http://localhost:8761`
3. Start Order Consumer
Run the consumer application. It registers to Eureka and listens for Kafka messages.
4. Test
Send messages to the Kafka topic using the console producer.
Check results:

- Consumer logs in VS Code
- Data in Redis cache
- Elasticsearch search result: `http://localhost:9200/order/_search`

## Ports

- Eureka: 8761
- Zookeeper: 2181
- Kafka: 9092
- Redis: 6379
- Elasticsearch: 9200, 9300
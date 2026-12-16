package com.shopstream.product;

import com.shopstream.events.InventoryEvent;
import com.shopstream.events.OrderEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * NEW FILE - Step 2.5.
 * product-service consumes order-events in the consumer group "product-service".
 * OrderConfirmed / OrderRejected travel on the same topic, so they are filtered
 * out by eventType - otherwise every confirmation would reserve stock again.
 *
 * The stock transaction is committed by StockReservationService BEFORE the
 * inventory event is published, so a rollback can never announce a reservation.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class OrderEventListener {

    private final StockReservationService stockReservationService;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${app.topics.inventory-events:inventory-events}")
    private String inventoryEventsTopic;

    @KafkaListener(topics = "${app.topics.order-events:order-events}", groupId = "product-service")
    // Step 4.5: a reserved reservation changes the stock, so the cached
    // GET /products/{id} entries are dropped with @CacheEvict as well.
    @CacheEvict(cacheNames = "products", allEntries = true)
    public void onOrderEvent(OrderEvent event) {

        if (event == null || event.getOrderId() == null) {
            log.warn("Ignoring empty order event");
            return;
        }
        if (!"OrderPlaced".equals(event.getEventType())) {
            return;
        }

        log.info("Received OrderPlaced for order {}", event.getOrderId());
        ReservationResult result = stockReservationService.reserve(event.getOrderId(), event.getItems());

        switch (result.status()) {
            case RESERVED -> kafkaTemplate.send(inventoryEventsTopic, event.getOrderId(),
                    InventoryEvent.reserved(event.getOrderId()));
            case REJECTED -> kafkaTemplate.send(inventoryEventsTopic, event.getOrderId(),
                    InventoryEvent.rejected(event.getOrderId(), result.reason()));
            case DUPLICATE -> log.info("Duplicate OrderPlaced for order {}, nothing published", event.getOrderId());
        }
    }
}

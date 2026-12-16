package com.shopstream.notification;

import com.shopstream.events.InventoryEvent;
import com.shopstream.events.OrderEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Step 2.7 - one consumer group on both topics. For every FINAL order status
 * the service writes one line that stands for the email it would send.
 *
 * Consumer group: notification-service
 */
@Component
@Slf4j
public class NotificationListener {

    @KafkaListener(topics = "${app.topics.order-events:order-events}", groupId = "notification-service")
    public void onOrderEvent(OrderEvent event) {
        if (event == null || event.getOrderId() == null) {
            return;
        }
        String type = event.getEventType() == null ? "" : event.getEventType();
        switch (type) {
            case "OrderConfirmed" -> log.info(
                    "[EMAIL] order {} CONFIRMED - total {} - thank you for shopping with ShopStream",
                    event.getOrderId(), event.getTotalPrice());
            case "OrderRejected" -> log.info(
                    "[EMAIL] order {} REJECTED - reason: {} - nothing was charged",
                    event.getOrderId(), event.getReason());
            case "OrderPlaced" -> log.info("order {} placed, waiting for the stock answer", event.getOrderId());
            default -> log.debug("order event of type {} ignored", type);
        }
    }

    @KafkaListener(topics = "${app.topics.inventory-events:inventory-events}", groupId = "notification-service")
    public void onInventoryEvent(InventoryEvent event) {
        if (event == null || event.getOrderId() == null) {
            return;
        }
        if ("StockRejected".equals(event.getEventType())) {
            log.info("[EMAIL] order {} could not be fulfilled: {}", event.getOrderId(), event.getReason());
        } else {
            log.debug("stock reserved for order {}", event.getOrderId());
        }
    }
}

package com.shopstream.orderservice;

import com.shopstream.events.InventoryEvent;
import com.shopstream.events.OrderEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * NEW FILE - Step 2.6.
 * order-service consumes inventory-events and turns PENDING into CONFIRMED or
 * REJECTED, then announces the final status on order-events.
 *
 * Already finished orders are not touched again, so a redelivered
 * StockReserved cannot overwrite a REJECTED order.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class InventoryEventListener {

    private final OrderRepository orderRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${app.topics.order-events:order-events}")
    private String orderEventsTopic;

    @KafkaListener(topics = "${app.topics.inventory-events:inventory-events}", groupId = "order-service")
    @Transactional
    public void onInventoryEvent(InventoryEvent event) {
        if (event == null || event.getOrderId() == null) {
            log.warn("Ignoring empty inventory event");
            return;
        }

        Order order = orderRepository.findById(event.getOrderId()).orElse(null);
        if (order == null) {
            log.warn("Inventory event for unknown order {}", event.getOrderId());
            return;
        }
        if (!"PENDING".equals(order.getStatus())) {
            log.info("Order {} already {}, event {} ignored",
                    order.getId(), order.getStatus(), event.getEventType());
            return;
        }

        if ("StockReserved".equals(event.getEventType())) {
            order.setStatus("CONFIRMED");
            orderRepository.save(order);
            kafkaTemplate.send(orderEventsTopic, order.getId(),
                    OrderEvent.confirmed(order.getId(), order.getTotalPrice()));
            log.info("Order {} CONFIRMED", order.getId());

        } else if ("StockRejected".equals(event.getEventType())) {
            order.setStatus("REJECTED");
            orderRepository.save(order);
            kafkaTemplate.send(orderEventsTopic, order.getId(),
                    OrderEvent.rejected(order.getId(), order.getTotalPrice(), event.getReason()));
            log.info("Order {} REJECTED: {}", order.getId(), event.getReason());

        } else {
            log.warn("Unknown inventory event type {}", event.getEventType());
        }
    }
}

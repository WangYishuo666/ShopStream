package com.shopstream.orderservice;

import com.shopstream.events.OrderEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * REPLACES order-service/.../orderservice/OrderService.java
 *
 * What changed compared to the old file:
 *  1. The hard coded RestTemplate URL is replaced by the Feign client
 *     ProductClient, which resolves product-service through Eureka (Step 5.3).
 *  2. The order is saved as PENDING and OrderPlaced is published with the order
 *     id as message key (Step 2.4) using the shared OrderEvent of
 *     com.shopstream.events, so product-service and notification-service can
 *     read it.
 *  3. Everything else (total price calculation, GET by id) is unchanged.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {

    private final OrderRepository orderRepository;
    private final ProductClient productClient;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${app.topics.order-events:order-events}")
    private String orderEventsTopic;

    @Transactional
    public Order createOrder(CreateOrderRequest request) {
        if (request == null || request.getItems() == null || request.getItems().isEmpty()) {
            throw new IllegalArgumentException("an order needs at least one item");
        }

        List<OrderItem> orderItems = new ArrayList<>();
        List<OrderEvent.Item> eventItems = new ArrayList<>();

        for (CreateOrderRequest.OrderItemRequest itemRequest : request.getItems()) {
            ProductDto product = productClient.getById(itemRequest.getProductId());

            OrderItem item = new OrderItem();
            item.setProductId(itemRequest.getProductId());
            item.setQuantity(itemRequest.getQuantity());
            item.setProductPrice(product.getPrice());
            orderItems.add(item);

            eventItems.add(new OrderEvent.Item(itemRequest.getProductId(), itemRequest.getQuantity()));
        }

        BigDecimal total = BigDecimal.ZERO;
        for (OrderItem item : orderItems) {
            total = total.add(item.getProductPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
        }

        Order order = new Order();
        order.setItems(orderItems);
        order.setTotalPrice(total);
        order.setStatus("PENDING");

        Order saved = orderRepository.save(order);

        kafkaTemplate.send(orderEventsTopic, saved.getId(),
                OrderEvent.placed(saved.getId(), eventItems, saved.getTotalPrice()));

        log.info("Order {} placed with {} line(s), total {}", saved.getId(), orderItems.size(), total);
        return saved;
    }

    @Transactional(readOnly = true)
    public Order getOrderById(String orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("order not found: " + orderId));
        // Order.items is a LAZY @OneToMany and open-in-view is false, so the
        // collection must be touched while the transaction/session is still open,
        // otherwise Jackson fails with LazyInitializationException when it
        // serialises the response.
        order.getItems().size();
        return order;
    }
}

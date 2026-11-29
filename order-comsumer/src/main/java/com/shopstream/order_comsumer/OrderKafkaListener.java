package com.shopstream.order_comsumer;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class OrderKafkaListener {

    private final OrderRepository orderRepository;

    public OrderKafkaListener(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @KafkaListener(topics = "order-topic")
    public void listen(String msg) {
        System.out.println("Kafka received message: " + msg);
        Order order = new Order();
        order.setId(String.valueOf(System.currentTimeMillis()));
        order.setContent(msg);
        orderRepository.save(order);
        System.out.println("Saved order into Elasticsearch successfully");
    }
}



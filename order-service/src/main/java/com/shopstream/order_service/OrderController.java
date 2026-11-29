package com.shopstream.order_service;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/order")
public class OrderController {

    private final KafkaTemplate<String, String> kafkaTemplate;

    public OrderController(KafkaTemplate<String, String> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @GetMapping("/create")
    public String createOrder() {
        try {
            String message = "New order: order001";
            kafkaTemplate.send("order-topic", message).get();
            return "Success: " + message;
        } catch (Exception e) {
            e.printStackTrace();
            return "Failed: " + e.getClass().getSimpleName() + " | " + e.getMessage();
        }
    }
}


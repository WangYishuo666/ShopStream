package com.shopstream.cart;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * Step 5.3 - client side load balancing: only the service name is used,
 * the real address comes from Eureka.
 */
@FeignClient(name = "order-service", path = "/orders")
public interface OrderClient {

    @PostMapping
    OrderResponse create(@RequestBody CreateOrderRequest request);
}

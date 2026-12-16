package com.shopstream.orderservice;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * NEW FILE - Step 5.3 client side load balancing.
 * Only the service NAME is used, the address comes from Eureka, so the two
 * product-service instances are used alternately.
 *
 * NOTE: product-service exposes /products; the gateway strips the /api prefix
 * before the request reaches it, so the Feign client uses the same path.
 */
@FeignClient(name = "product-service", path = "/products")
public interface ProductClient {

    @GetMapping("/{id}")
    ProductDto getById(@PathVariable("id") Long id);
}

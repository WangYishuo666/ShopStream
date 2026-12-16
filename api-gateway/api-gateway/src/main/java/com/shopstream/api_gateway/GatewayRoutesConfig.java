package com.shopstream.api_gateway;

import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Step 5.4 - every client request enters through the gateway and is routed by
 * path to a service NAME (lb://). The /api prefix is removed with StripPrefix,
 * so /api/products is forwarded to product-service as /products (and the same
 * for orders, carts and search).
 */
@Configuration
public class GatewayRoutesConfig {

    @Bean
    public RouteLocator shopStreamRoutes(RouteLocatorBuilder builder) {
        return builder.routes()
                .route("api-products", r -> r.path("/api/products/**")
                        .filters(f -> f.stripPrefix(1))
                        .uri("lb://product-service"))
                .route("api-orders", r -> r.path("/api/orders/**")
                        .filters(f -> f.stripPrefix(1))
                        .uri("lb://order-service"))
                .route("api-carts", r -> r.path("/api/carts/**")
                        .filters(f -> f.stripPrefix(1))
                        .uri("lb://cart-service"))
                .route("api-search", r -> r.path("/api/search/**")
                        .filters(f -> f.stripPrefix(1))
                        .uri("lb://search-service"))
                .build();
    }
}

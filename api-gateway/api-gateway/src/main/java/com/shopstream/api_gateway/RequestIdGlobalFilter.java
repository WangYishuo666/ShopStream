package com.shopstream.api_gateway;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * Step 5.5 - one custom global filter.
 * It makes sure every request carries an X-Request-Id header, logs it, and
 * writes the same id into the response header. Grep that id in the service logs
 * to follow one request through cart -> order -> product.
 */
@Component
public class RequestIdGlobalFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(RequestIdGlobalFilter.class);
    private static final String HEADER = "X-Request-Id";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();

        String requestId = request.getHeaders().getFirst(HEADER);
        if (requestId == null || requestId.isBlank()) {
            requestId = UUID.randomUUID().toString();
        }

        final String id = requestId;
        ServerHttpRequest mutated = request.mutate().header(HEADER, id).build();

        log.info("[{}] --> {} {}", id, request.getMethod(), request.getURI().getPath());
        exchange.getResponse().getHeaders().add(HEADER, id);

        long started = System.currentTimeMillis();
        String path = request.getURI().getPath();

        return chain.filter(exchange.mutate().request(mutated).build())
                .doFinally(signal -> log.info("[{}] <-- {} status={} took={}ms",
                        id, path,
                        exchange.getResponse().getStatusCode(),
                        System.currentTimeMillis() - started));
    }

    @Override
    public int getOrder() {
        return -1;
    }
}

package com.shopstream.cart;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.redis.core.RedisHash;
import org.springframework.data.redis.core.TimeToLive;

import java.util.ArrayList;
import java.util.List;

/**
 * Step 4.2 - the cart lives in Redis under the key carts:<userId>.
 * ttl is written by Spring Data Redis as an expiry on every save.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@RedisHash("carts")
public class Cart {

    @Id
    private String userId;

    private List<CartItem> items = new ArrayList<>();

    @TimeToLive
    private Long ttl;
}

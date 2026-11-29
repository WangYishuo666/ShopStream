package com.shopstream.product_service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/product")
public class ProductController {

    private final StringRedisTemplate stringRedisTemplate;

    public ProductController(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @GetMapping("/hello")
    public String hello(){
        return "Product service works!";
    }

    @GetMapping("/cache")
    public String testRedis(){
        stringRedisTemplate.opsForValue().set("product:demo","This product data cached in Redis");
        String value = stringRedisTemplate.opsForValue().get("product:demo");
        return "Redis get value: " + value;
    }
}

package com.shopstream.orderservice;

import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

/**
 * NEW FILE - Step 5.3.
 *
 * @EnableFeignClients is put on this small configuration class instead of on
 * OrderServiceApplication, so the existing application class stays untouched.
 * Spring does not care where the annotation lives as long as it is in a
 * component-scanned package.
 */
@Configuration
@EnableFeignClients(basePackages = "com.shopstream.orderservice")
public class FeignClientsConfig {
}

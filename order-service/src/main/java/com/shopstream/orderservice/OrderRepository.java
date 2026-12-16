package com.shopstream.orderservice;

import com.shopstream.orderservice.Order;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order, String> {
}

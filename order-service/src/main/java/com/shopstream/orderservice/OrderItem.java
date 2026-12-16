package com.shopstream.orderservice;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Entity
@Table(name = "t_order_item")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 商品ID（来自product‑service）
    private Long productId;

    // 购买数量
    private Integer quantity;

    // 下单时从product‑service拿到的商品价格
    private BigDecimal productPrice;
}

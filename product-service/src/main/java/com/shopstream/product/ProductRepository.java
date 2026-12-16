package com.shopstream.product;


import org.springframework.data.jpa.repository.JpaRepository;

import com.shopstream.product.Product;

public interface ProductRepository extends JpaRepository<Product, Long> {
}

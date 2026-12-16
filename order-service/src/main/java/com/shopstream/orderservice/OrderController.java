package com.shopstream.orderservice;

import com.shopstream.orderservice.CreateOrderRequest;
import com.shopstream.orderservice.Order;
import com.shopstream.orderservice.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Order create(@RequestBody CreateOrderRequest request){
        return orderService.createOrder(request);
    }

    @GetMapping("/{id}")
    public Order getOne(@PathVariable String id){
        return orderService.getOrderById(id);
    }
}

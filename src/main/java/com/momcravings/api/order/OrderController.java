package com.momcravings.api.order;

import java.util.List;

import com.momcravings.api.order.OrderDtos.OrderDto;
import com.momcravings.api.order.OrderDtos.PlaceOrderRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Customer orders. The customer is always the token's subject, never a value from the request. */
@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    private final OrderService orders;

    public OrderController(OrderService orders) {
        this.orders = orders;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderDto place(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PlaceOrderRequest request) {
        return orders.place(jwt.getSubject(), request);
    }

    @GetMapping("/my")
    public List<OrderDto> mine(@AuthenticationPrincipal Jwt jwt) {
        return orders.mine(jwt.getSubject());
    }

    @GetMapping("/my/{id}")
    public OrderDto one(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        return orders.mine(jwt.getSubject(), id);
    }

    @PostMapping("/my/{id}/cancel")
    public OrderDto cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        return orders.cancel(jwt.getSubject(), id);
    }
}

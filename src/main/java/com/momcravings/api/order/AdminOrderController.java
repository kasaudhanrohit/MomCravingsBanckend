package com.momcravings.api.order;

import java.time.LocalDate;
import java.util.List;

import com.momcravings.api.order.OrderDtos.OrderDto;
import com.momcravings.api.order.OrderDtos.PaymentStatus;
import com.momcravings.api.order.OrderDtos.Status;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin: every customer's orders. SecurityConfig restricts these paths to ADMIN; /orders/my/** stays with
 * OrderController (a literal path segment wins over {id}).
 */
@RestController
@RequestMapping("/api/v1/orders")
public class AdminOrderController {

    public record StatusRequest(@NotNull Status status, @Size(max = 200) String note) {}

    /** deliveryPersonId null or blank removes the rider. */
    public record DeliveryPersonRequest(@Size(max = 40) String deliveryPersonId) {}

    public record PaymentRequest(@NotNull PaymentStatus paymentStatus) {}

    private final OrderService orders;

    public AdminOrderController(OrderService orders) {
        this.orders = orders;
    }

    @GetMapping
    public List<OrderDto> list(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                               @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                               @RequestParam(required = false) Status status,
                               @RequestParam(required = false) String search) {
        return orders.search(from, to, status, search);
    }

    @GetMapping("/{id}")
    public OrderDto one(@PathVariable String id) {
        return orders.get(id);
    }

    @PatchMapping("/{id}/status")
    public OrderDto status(@PathVariable String id, @Valid @RequestBody StatusRequest request) {
        return orders.updateStatus(id, request.status(), request.note());
    }

    @PatchMapping("/{id}/delivery-person")
    public OrderDto deliveryPerson(@PathVariable String id, @Valid @RequestBody DeliveryPersonRequest request) {
        return orders.assignDeliveryPerson(id, request.deliveryPersonId());
    }

    @PatchMapping("/{id}/payment")
    public OrderDto payment(@PathVariable String id, @Valid @RequestBody PaymentRequest request) {
        return orders.setPaymentStatus(id, request.paymentStatus());
    }
}

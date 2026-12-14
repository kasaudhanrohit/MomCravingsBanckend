package com.momcravings.api.order;

import com.momcravings.api.order.OrderDtos.OrderDto;

/**
 * Published when the kitchen marks a delivery order Delivered, or any order Cancelled; OrderNotifier emails the customer once the
 * transaction commits.
 *
 * @param kind DELIVERED or CANCELLED
 * @param note the admin's note for the customer, or null
 */
public record OrderStatusEmailEvent(OrderDto order, OrderConfirmationEmail.Kind kind, String note) {}

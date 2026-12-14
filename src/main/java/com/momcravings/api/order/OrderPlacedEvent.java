package com.momcravings.api.order;

import com.momcravings.api.order.OrderDtos.OrderDto;

/** Published when an order is saved; OrderNotifier emails the customer once the transaction commits. */
public record OrderPlacedEvent(OrderDto order, String customerEmail) {}

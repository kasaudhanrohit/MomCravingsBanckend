package com.momcravings.api.order;

import java.util.ArrayList;
import java.util.List;

import com.momcravings.api.order.OrderDtos.FulfilmentType;
import com.momcravings.api.order.OrderDtos.Status;

/**
 * The steps an order goes through in the kitchen. Same rules as the frontend's nextOrderStatuses()
 * (core/utils/order-flow.ts).
 *
 * <p>The kitchen may move an order forward to any later step of its flow (skipping steps is allowed, e.g.
 * straight from Confirmed to Out for delivery) and may cancel it until it is delivered. It never moves back.
 */
public final class OrderFlow {

    private static final List<Status> DELIVERY = List.of(
            Status.PENDING, Status.CONFIRMED, Status.PREPARING, Status.OUT_FOR_DELIVERY, Status.DELIVERED);
    private static final List<Status> PICKUP = List.of(
            Status.PENDING, Status.CONFIRMED, Status.PREPARING, Status.READY_FOR_PICKUP, Status.DELIVERED);

    private OrderFlow() {}

    public static List<Status> steps(FulfilmentType type) {
        return type == FulfilmentType.PICKUP ? PICKUP : DELIVERY;
    }

    public static boolean isFinished(Status status) {
        return status == Status.DELIVERED || status == Status.CANCELLED;
    }

    /** Where the kitchen can move an order next, in flow order, with CANCELLED last. Empty once finished. */
    public static List<Status> next(FulfilmentType type, Status current) {
        if (isFinished(current)) {
            return List.of();
        }
        List<Status> steps = steps(type);
        List<Status> next = new ArrayList<>(steps.subList(steps.indexOf(current) + 1, steps.size()));
        next.add(Status.CANCELLED);
        return next;
    }
}

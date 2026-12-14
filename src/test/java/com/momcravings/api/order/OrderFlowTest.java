package com.momcravings.api.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.momcravings.api.order.OrderDtos.FulfilmentType;
import com.momcravings.api.order.OrderDtos.Status;
import org.junit.jupiter.api.Test;

/** Same cases as the frontend's nextOrderStatuses() in core/utils/order-flow.ts. */
class OrderFlowTest {

    @Test
    void deliveryOrdersMoveForwardOrCancel() {
        assertThat(OrderFlow.next(FulfilmentType.DELIVERY, Status.PENDING)).containsExactly(
                Status.CONFIRMED, Status.PREPARING, Status.OUT_FOR_DELIVERY, Status.DELIVERED, Status.CANCELLED);
        assertThat(OrderFlow.next(FulfilmentType.DELIVERY, Status.OUT_FOR_DELIVERY)).containsExactly(Status.DELIVERED, Status.CANCELLED);
    }

    @Test
    void pickupOrdersGoThroughReadyForPickup() {
        assertThat(OrderFlow.next(FulfilmentType.PICKUP, Status.PREPARING)).containsExactly(
                Status.READY_FOR_PICKUP, Status.DELIVERED, Status.CANCELLED);
        assertThat(OrderFlow.next(FulfilmentType.PICKUP, Status.CONFIRMED)).doesNotContain(Status.OUT_FOR_DELIVERY);
    }

    @Test
    void finishedOrdersStayPut() {
        assertThat(OrderFlow.next(FulfilmentType.DELIVERY, Status.DELIVERED)).isEmpty();
        assertThat(OrderFlow.next(FulfilmentType.PICKUP, Status.CANCELLED)).isEmpty();
    }
}

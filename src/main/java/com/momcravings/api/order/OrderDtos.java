package com.momcravings.api.order;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.momcravings.api.user.Address;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Order request and response bodies (frontend models in order.model.ts). */
public final class OrderDtos {

    private OrderDtos() {}

    public enum Status { PENDING, CONFIRMED, PREPARING, READY_FOR_PICKUP, OUT_FOR_DELIVERY, DELIVERED, CANCELLED }

    public enum FulfilmentType { DELIVERY, PICKUP }

    public enum PaymentMethod { ONLINE, COD }

    /** Cash / UPI paid to the rider or at pickup (frontend PaymentStatus, the values in use so far). */
    public enum PaymentStatus { COD_PENDING, COD_COLLECTED }

    /** Maximum quantity of one dish, same as the cart's MAX_QTY_PER_ITEM. */
    public static final int MAX_QTY = 20;

    public record ItemRequest(@NotBlank @Size(max = 40) String foodId, @Min(1) @Max(MAX_QTY) int quantity) {}

    /** Prices are never taken from the client: they are read from the catalogue when the order is placed. */
    public record PlaceOrderRequest(
            @NotEmpty @Size(max = 30) List<@NotNull @Valid ItemRequest> items,
            @Size(max = 30) String couponCode,
            @NotNull FulfilmentType fulfilmentType,
            @Size(max = 40) String addressId,
            @Size(max = 40) String pickupLocationId,
            @NotNull LocalDate scheduledDate,
            @NotBlank @Size(max = 40) String slotId,
            @NotNull PaymentMethod paymentMethod,
            @Size(max = 300) String notes) {}

    public record Item(String foodId, String name, int unitPrice, int quantity, int lineTotal) {}

    public record StatusEvent(Status status, Instant at, String note) {}

    /** Frontend Order. Optional fields are left out of the JSON when null. */
    public record OrderDto(
            String id,
            String orderNumber,
            String customerId,
            String customerName,
            String customerMobile,
            List<Item> items,
            int subtotal,
            int discount,
            String couponCode,
            int deliveryCharge,
            int total,
            FulfilmentType fulfilmentType,
            Address deliveryAddress,
            String pickupLocationId,
            LocalDate scheduledDate,
            OrderingRules.Slot slot,
            PaymentMethod paymentMethod,
            String paymentId,
            PaymentStatus paymentStatus,
            Status status,
            List<StatusEvent> history,
            String deliveryPersonId,
            String notes,
            Instant createdAt) {}
}

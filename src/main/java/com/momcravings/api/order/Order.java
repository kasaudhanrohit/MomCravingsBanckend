package com.momcravings.api.order;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.momcravings.api.order.OrderDtos.FulfilmentType;
import com.momcravings.api.order.OrderDtos.Item;
import com.momcravings.api.order.OrderDtos.OrderDto;
import com.momcravings.api.order.OrderDtos.PaymentMethod;
import com.momcravings.api.order.OrderDtos.Status;
import com.momcravings.api.order.OrderDtos.StatusEvent;
import com.momcravings.api.user.Address;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "orders")
public class Order {

    @Id
    private String id;
    private String orderNumber;
    private String customerId;
    private String customerName;
    private String customerMobile;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<Item> items = new ArrayList<>();
    private int subtotal;
    private int discount;
    private String couponCode;
    private int deliveryCharge;
    private int total;
    @Enumerated(EnumType.STRING)
    private FulfilmentType fulfilmentType;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Address deliveryAddress;
    private String pickupLocationId;
    private LocalDate scheduledDate;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private OrderingRules.Slot slot;
    @Enumerated(EnumType.STRING)
    private PaymentMethod paymentMethod;
    private String paymentId;
    @Enumerated(EnumType.STRING)
    private Status status;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<StatusEvent> history = new ArrayList<>();
    private String deliveryPersonId;
    private String notes;
    private Instant createdAt;

    protected Order() {}

    /** Everything an order holds when it is placed. */
    public record Draft(String customerId, String customerName, String customerMobile, List<Item> items,
                        int subtotal, int discount, String couponCode, int deliveryCharge,
                        FulfilmentType fulfilmentType, Address deliveryAddress, String pickupLocationId,
                        LocalDate scheduledDate, OrderingRules.Slot slot, PaymentMethod paymentMethod, String notes) {}

    /** A new order starts PENDING until the kitchen confirms it. */
    public Order(String id, String orderNumber, Draft d, Instant now) {
        this.id = id;
        this.orderNumber = orderNumber;
        this.customerId = d.customerId();
        this.customerName = d.customerName();
        this.customerMobile = d.customerMobile();
        this.items = new ArrayList<>(d.items());
        this.subtotal = d.subtotal();
        this.discount = d.discount();
        this.couponCode = d.couponCode();
        this.deliveryCharge = d.deliveryCharge();
        this.total = d.subtotal() - d.discount() + d.deliveryCharge();
        this.fulfilmentType = d.fulfilmentType();
        this.deliveryAddress = d.deliveryAddress();
        this.pickupLocationId = d.pickupLocationId();
        this.scheduledDate = d.scheduledDate();
        this.slot = d.slot();
        this.paymentMethod = d.paymentMethod();
        this.status = Status.PENDING;
        this.history = new ArrayList<>(List.of(new StatusEvent(Status.PENDING, now, "Order placed")));
        this.notes = d.notes();
        this.createdAt = now;
    }

    public Status getStatus() { return status; }
    public LocalDate getScheduledDate() { return scheduledDate; }
    public OrderingRules.Slot getSlot() { return slot; }

    /** Customer cancellation; OrderService decides whether it is still allowed. */
    public void cancel(Instant now, String note) {
        status = Status.CANCELLED;
        List<StatusEvent> events = new ArrayList<>(history);
        events.add(new StatusEvent(Status.CANCELLED, now, note));
        history = events;
    }

    public OrderDto toDto() {
        return new OrderDto(id, orderNumber, customerId, customerName, customerMobile, items, subtotal, discount,
                couponCode, deliveryCharge, total, fulfilmentType, deliveryAddress, pickupLocationId, scheduledDate,
                slot, paymentMethod, paymentId, status, history, deliveryPersonId, notes, createdAt);
    }
}

package com.momcravings.api.order;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OrderRepository extends JpaRepository<Order, String> {

    /** Order totals of one customer, for the admin customer list. */
    interface CustomerOrderStats {
        String getCustomerId();
        long getOrders();
        long getSpent();
        Instant getLastOrderAt();
    }

    boolean existsByOrderNumber(String orderNumber);

    List<Order> findByCustomerIdOrderByCreatedAtDesc(String customerId, Pageable page);

    Optional<Order> findByIdAndCustomerId(String id, String customerId);

    /** Admin order list: newest meal first, newest order first within a day. */
    List<Order> findByScheduledDateBetweenOrderByScheduledDateDescCreatedAtDesc(LocalDate from, LocalDate to, Pageable page);

    @Query("select count(o) from Order o where o.deliveryPersonId = :id"
            + " and o.status not in (com.momcravings.api.order.OrderDtos.Status.DELIVERED, com.momcravings.api.order.OrderDtos.Status.CANCELLED)")
    long countOpenForDeliveryPerson(String id);

    long countByPickupLocationId(String pickupLocationId);

    /** Spent counts every order that wasn't cancelled. */
    @Query("select o.customerId as customerId, count(o) as orders,"
            + " coalesce(sum(case when o.status <> com.momcravings.api.order.OrderDtos.Status.CANCELLED then o.total else 0 end), 0) as spent,"
            + " max(o.createdAt) as lastOrderAt from Order o group by o.customerId")
    List<CustomerOrderStats> statsByCustomer();
}

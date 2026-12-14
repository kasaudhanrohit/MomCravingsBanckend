package com.momcravings.api.subscription;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SubscriptionRepository extends JpaRepository<CustomerSubscription, String> {

    /** Number of live (active or paused) subscriptions of one customer. */
    interface CustomerLiveCount {
        String getCustomerId();
        long getLive();
    }

    List<CustomerSubscription> findByCustomerIdOrderByCreatedAtDesc(String customerId);

    Optional<CustomerSubscription> findByIdAndCustomerId(String id, String customerId);

    boolean existsBySubscriptionNumber(String subscriptionNumber);

    /** Admin list, newest first. */
    List<CustomerSubscription> findAllByOrderByCreatedAtDesc(Pageable page);

    /** Counted as stored: a subscription whose last meal has just passed may still count until it is next read. */
    @Query("select s.customerId as customerId, count(s) as live from CustomerSubscription s"
            + " where s.status in (com.momcravings.api.subscription.CustomerSubscription.Status.ACTIVE,"
            + " com.momcravings.api.subscription.CustomerSubscription.Status.PAUSED) group by s.customerId")
    List<CustomerLiveCount> liveByCustomer();
}

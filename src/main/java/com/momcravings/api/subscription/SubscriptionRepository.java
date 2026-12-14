package com.momcravings.api.subscription;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SubscriptionRepository extends JpaRepository<CustomerSubscription, String> {

    List<CustomerSubscription> findByCustomerIdOrderByCreatedAtDesc(String customerId);

    Optional<CustomerSubscription> findByIdAndCustomerId(String id, String customerId);

    boolean existsBySubscriptionNumber(String subscriptionNumber);
}

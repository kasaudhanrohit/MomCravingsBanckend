package com.momcravings.api.plan;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanRepository extends JpaRepository<SubscriptionPlan, String> {

    List<SubscriptionPlan> findAllByOrderByPriceAsc();
}

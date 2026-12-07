package com.momcravings.api.plan;

import java.util.List;

import com.momcravings.api.common.ApiException;
import com.momcravings.api.common.Ids;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Subscription plans. GET returns inactive plans too; the frontend shows only active ones to customers. */
@RestController
@RequestMapping("/api/v1/subscription-plans")
@Transactional
public class PlanController {

    private final PlanRepository plans;

    public PlanController(PlanRepository plans) {
        this.plans = plans;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<SubscriptionPlan.Dto> list() {
        return plans.findAllByOrderByPriceAsc().stream().map(SubscriptionPlan::toDto).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SubscriptionPlan.Dto create(@Valid @RequestBody SubscriptionPlan.Request request) {
        SubscriptionPlan plan = new SubscriptionPlan(Ids.newId("p-"));
        plan.apply(request);
        return plans.save(plan).toDto();
    }

    @PutMapping("/{id}")
    public SubscriptionPlan.Dto update(@PathVariable String id, @Valid @RequestBody SubscriptionPlan.Request request) {
        SubscriptionPlan plan = plans.findById(id).orElseThrow(() -> ApiException.notFound("Plan"));
        plan.apply(request);
        return plan.toDto();
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        plans.delete(plans.findById(id).orElseThrow(() -> ApiException.notFound("Plan")));
    }
}

package com.momcravings.api.subscription;

import java.time.LocalDate;
import java.util.List;

import com.momcravings.api.order.OrderDtos.PaymentMethod;
import com.momcravings.api.order.OrderingRules.MealPeriod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** A customer's own tiffin subscriptions. The customer is always the token's subject. */
@RestController
@RequestMapping("/api/v1/subscriptions")
public class SubscriptionController {

    /** Frontend SubscribeRequest. */
    public record SubscribeRequest(
            @NotBlank @Size(max = 40) String planId,
            @NotNull LocalDate startDate,
            @NotBlank @Size(max = 40) String addressId,
            @NotNull PaymentMethod paymentMethod) {}

    /** Frontend SkipMealRequest. */
    public record SkipMealRequest(@NotNull LocalDate date, @NotNull MealPeriod period) {}

    private final SubscriptionService subscriptions;

    public SubscriptionController(SubscriptionService subscriptions) {
        this.subscriptions = subscriptions;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CustomerSubscription.Dto subscribe(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SubscribeRequest request) {
        return subscriptions.subscribe(jwt.getSubject(), request);
    }

    @GetMapping("/my")
    public List<CustomerSubscription.Dto> mine(@AuthenticationPrincipal Jwt jwt) {
        return subscriptions.mine(jwt.getSubject());
    }

    @GetMapping("/my/{id}")
    public CustomerSubscription.Dto one(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        return subscriptions.mine(jwt.getSubject(), id);
    }

    @PostMapping("/my/{id}/skip")
    public CustomerSubscription.Dto skip(@AuthenticationPrincipal Jwt jwt, @PathVariable String id,
                                         @Valid @RequestBody SkipMealRequest request) {
        return subscriptions.change(jwt.getSubject(), id, (sub, s, now) -> sub.skip(s, request.date(), request.period(), now));
    }

    @PostMapping("/my/{id}/pause")
    public CustomerSubscription.Dto pause(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        return subscriptions.change(jwt.getSubject(), id, CustomerSubscription::pause);
    }

    @PostMapping("/my/{id}/resume")
    public CustomerSubscription.Dto resume(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        return subscriptions.change(jwt.getSubject(), id, CustomerSubscription::resume);
    }

    @PostMapping("/my/{id}/cancel")
    public CustomerSubscription.Dto cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        return subscriptions.change(jwt.getSubject(), id, CustomerSubscription::cancel);
    }
}

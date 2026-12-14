package com.momcravings.api.subscription;

import java.util.List;

import com.momcravings.api.order.AdminOrderController.PaymentRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin: every customer's subscriptions. Pause, resume and cancel follow the same rules as for the customer.
 * SecurityConfig restricts these paths to ADMIN; /subscriptions/my/** stays with SubscriptionController.
 */
@RestController
@RequestMapping("/api/v1/subscriptions")
public class AdminSubscriptionController {

    private final SubscriptionService subscriptions;

    public AdminSubscriptionController(SubscriptionService subscriptions) {
        this.subscriptions = subscriptions;
    }

    @GetMapping
    public List<CustomerSubscription.Dto> list(@RequestParam(required = false) CustomerSubscription.Status status) {
        return subscriptions.all(status);
    }

    @GetMapping("/{id}")
    public CustomerSubscription.Dto one(@PathVariable String id) {
        return subscriptions.changeAny(id, (sub, s, now) -> {});
    }

    @PostMapping("/{id}/pause")
    public CustomerSubscription.Dto pause(@PathVariable String id) {
        return subscriptions.changeAny(id, CustomerSubscription::pause);
    }

    @PostMapping("/{id}/resume")
    public CustomerSubscription.Dto resume(@PathVariable String id) {
        return subscriptions.changeAny(id, CustomerSubscription::resume);
    }

    @PostMapping("/{id}/cancel")
    public CustomerSubscription.Dto cancel(@PathVariable String id) {
        return subscriptions.changeAny(id, CustomerSubscription::cancel);
    }

    @PatchMapping("/{id}/payment")
    public CustomerSubscription.Dto payment(@PathVariable String id, @Valid @RequestBody PaymentRequest request) {
        return subscriptions.setPaymentStatus(id, request.paymentStatus());
    }
}

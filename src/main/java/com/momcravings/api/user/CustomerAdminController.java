package com.momcravings.api.user;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.momcravings.api.common.ApiException;
import com.momcravings.api.order.OrderRepository;
import com.momcravings.api.order.OrderRepository.CustomerOrderStats;
import com.momcravings.api.subscription.SubscriptionRepository;
import com.momcravings.api.subscription.SubscriptionRepository.CustomerLiveCount;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Admin: customer accounts with their order totals. Admin accounts are not listed and can't be blocked here. */
@RestController
@RequestMapping("/api/v1/admin/customers")
@Transactional
public class CustomerAdminController {

    /** Frontend CustomerSummary. spent leaves out cancelled orders; lastOrderAt is omitted when there are none. */
    public record CustomerSummary(UserDto user, long orders, long spent, Instant lastOrderAt, long liveSubscriptions) {}

    public record StatusRequest(@NotNull User.Status status) {}

    private final UserRepository users;
    private final OrderRepository orders;
    private final SubscriptionRepository subscriptions;

    public CustomerAdminController(UserRepository users, OrderRepository orders, SubscriptionRepository subscriptions) {
        this.users = users;
        this.orders = orders;
        this.subscriptions = subscriptions;
    }

    /** Newest customers first. */
    @GetMapping
    @Transactional(readOnly = true)
    public List<CustomerSummary> list() {
        Map<String, CustomerOrderStats> stats = orders.statsByCustomer().stream()
                .collect(Collectors.toMap(CustomerOrderStats::getCustomerId, Function.identity()));
        Map<String, Long> live = subscriptions.liveByCustomer().stream()
                .collect(Collectors.toMap(CustomerLiveCount::getCustomerId, CustomerLiveCount::getLive));
        return users.findByRoleOrderByCreatedAtDesc(User.Role.CUSTOMER).stream().map(u -> {
            CustomerOrderStats s = stats.get(u.getId());
            return new CustomerSummary(UserDto.from(u), s == null ? 0 : s.getOrders(), s == null ? 0 : s.getSpent(),
                    s == null ? null : s.getLastOrderAt(), live.getOrDefault(u.getId(), 0L));
        }).toList();
    }

    /** Blocks or unblocks a customer. A blocked customer can't sign in or use a token they already hold. */
    @PatchMapping("/{id}/status")
    public UserDto status(@PathVariable String id, @Valid @RequestBody StatusRequest request) {
        User user = users.findByIdAndRole(id, User.Role.CUSTOMER).orElseThrow(() -> ApiException.notFound("Customer"));
        user.setStatus(request.status());
        return UserDto.from(user);
    }
}

package com.momcravings.api.subscription;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.momcravings.api.auth.AccountService;
import com.momcravings.api.common.ApiException;
import com.momcravings.api.common.Ids;
import com.momcravings.api.order.OrderDtos.PaymentMethod;
import com.momcravings.api.order.OrderDtos.PaymentStatus;
import com.momcravings.api.order.OrderingRules.MealPeriod;
import com.momcravings.api.plan.PlanRepository;
import com.momcravings.api.plan.SubscriptionPlan;
import com.momcravings.api.settings.BusinessSettings;
import com.momcravings.api.settings.SettingsRepository;
import com.momcravings.api.subscription.SubscriptionController.SubscribeRequest;
import com.momcravings.api.subscription.SubscriptionRules.Meal;
import com.momcravings.api.user.Address;
import com.momcravings.api.user.User;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Customer subscriptions. Reads also settle meals whose window has passed (DELIVERED) and expire finished
 * subscriptions, so every response reflects the current time.
 */
@Service
@Transactional
public class SubscriptionService {

    /** Most subscriptions the admin list returns. */
    public static final int MAX_RESULTS = 1000;

    /** A change to one subscription, given the business settings and the current time. */
    @FunctionalInterface
    public interface Change {
        void apply(CustomerSubscription subscription, BusinessSettings settings, LocalDateTime now);
    }

    private final SubscriptionRepository subscriptions;
    private final PlanRepository plans;
    private final AccountService accounts;
    private final SettingsRepository settings;
    private final Clock clock;

    public SubscriptionService(SubscriptionRepository subscriptions, PlanRepository plans, AccountService accounts,
                               SettingsRepository settings, Clock clock) {
        this.subscriptions = subscriptions;
        this.plans = plans;
        this.accounts = accounts;
        this.settings = settings;
        this.clock = clock;
    }

    public CustomerSubscription.Dto subscribe(String userId, SubscribeRequest request) {
        User user = accounts.current(userId);
        if (request.paymentMethod() == PaymentMethod.ONLINE) {
            throw invalid("Payment method unavailable", "Online payment isn't available yet. Please choose Cash on Delivery.",
                    "paymentMethod", "Not available yet");
        }
        SubscriptionPlan.Dto plan = plans.findById(request.planId()).map(SubscriptionPlan::toDto)
                .filter(SubscriptionPlan.Dto::active)
                .orElseThrow(() -> invalid("Plan unavailable", "This plan is no longer offered. Please choose another plan.",
                        "planId", "Unknown plan"));
        Address address = user.getAddresses().stream().filter(a -> a.id().equals(request.addressId())).findFirst()
                .orElseThrow(() -> invalid("Address required", "Please choose one of your saved delivery addresses.",
                        "addressId", "Unknown address"));

        BusinessSettings s = settings();
        LocalDateTime now = LocalDateTime.now(clock);
        String closed = SubscriptionRules.startClosedReason(s, plan.mealType(), request.startDate(), now);
        if (closed != null) {
            throw invalid("Start date unavailable", closed, "startDate", "Not available");
        }

        List<MealPeriod> wanted = SubscriptionRules.periods(plan.mealType());
        for (CustomerSubscription existing : settled(userId, s, now)) {
            if (existing.isLive() && SubscriptionRules.periods(existing.getMealType()).stream().anyMatch(wanted::contains)) {
                String meal = wanted.size() > 1 ? "lunch or dinner" : wanted.getFirst().name().toLowerCase(Locale.ROOT);
                throw ApiException.conflict("Already subscribed",
                        "You already have a " + meal + " subscription. Cancel it or let it finish before starting another.",
                        "planId", "Overlaps an existing subscription");
            }
        }

        List<Meal> schedule = SubscriptionRules.schedule(s, plan.mealType(), request.startDate(), null, plan.totalMeals(), now);
        if (schedule.size() < plan.totalMeals()) {
            throw ApiException.badRequest("Can't schedule meals", "The kitchen's working days don't leave room for this plan.");
        }
        CustomerSubscription sub = new CustomerSubscription(Ids.newId("s-"), newNumber(), user, plan, address,
                request.paymentMethod(), schedule, clock.instant());
        return subscriptions.save(sub).toDto();
    }

    /** The customer's subscriptions, newest first. */
    public List<CustomerSubscription.Dto> mine(String userId) {
        accounts.current(userId);
        return settled(userId, settings(), LocalDateTime.now(clock)).stream().map(CustomerSubscription::toDto).toList();
    }

    public CustomerSubscription.Dto mine(String userId, String id) {
        return change(userId, id, (sub, s, now) -> {});
    }

    /** Loads the customer's own subscription, settles it, applies the change and returns the result. */
    public CustomerSubscription.Dto change(String userId, String id, Change change) {
        accounts.current(userId);
        CustomerSubscription sub = subscriptions.findByIdAndCustomerId(id, userId)
                .orElseThrow(() -> ApiException.notFound("Subscription"));
        BusinessSettings s = settings();
        LocalDateTime now = LocalDateTime.now(clock);
        sub.settle(s, now);
        change.apply(sub, s, now);
        return sub.toDto();
    }

    // ---- Admin --------------------------------------------------------------------------------

    /** Every customer's subscriptions, newest first, optionally of one status (after settling). */
    public List<CustomerSubscription.Dto> all(CustomerSubscription.Status status) {
        BusinessSettings s = settings();
        LocalDateTime now = LocalDateTime.now(clock);
        List<CustomerSubscription> list = subscriptions.findAllByOrderByCreatedAtDesc(PageRequest.of(0, MAX_RESULTS));
        list.forEach(sub -> sub.settle(s, now));
        return list.stream()
                .filter(sub -> status == null || sub.getStatus() == status)
                .map(CustomerSubscription::toDto)
                .toList();
    }

    /** Any customer's subscription: settles it, applies the change (same rules as for the customer) and returns it. */
    public CustomerSubscription.Dto changeAny(String id, Change change) {
        CustomerSubscription sub = subscriptions.findById(id).orElseThrow(() -> ApiException.notFound("Subscription"));
        BusinessSettings s = settings();
        LocalDateTime now = LocalDateTime.now(clock);
        sub.settle(s, now);
        change.apply(sub, s, now);
        return sub.toDto();
    }

    public CustomerSubscription.Dto setPaymentStatus(String id, PaymentStatus paymentStatus) {
        return changeAny(id, (sub, s, now) -> sub.setPaymentStatus(paymentStatus));
    }

    private List<CustomerSubscription> settled(String userId, BusinessSettings s, LocalDateTime now) {
        List<CustomerSubscription> list = subscriptions.findByCustomerIdOrderByCreatedAtDesc(userId);
        list.forEach(sub -> sub.settle(s, now));
        return list;
    }

    private BusinessSettings settings() {
        return settings.findById(BusinessSettings.ID).orElseThrow(() -> ApiException.notFound("Business settings"));
    }

    private String newNumber() {
        String number;
        do {
            number = Ids.referenceNumber("SUB", LocalDate.now(clock));
        } while (subscriptions.existsBySubscriptionNumber(number));
        return number;
    }

    private static ApiException invalid(String title, String detail, String field, String fieldMessage) {
        return new ApiException(HttpStatus.BAD_REQUEST, title, detail, Map.of(field, fieldMessage));
    }
}

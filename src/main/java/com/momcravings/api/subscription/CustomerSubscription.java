package com.momcravings.api.subscription;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.momcravings.api.common.ApiException;
import com.momcravings.api.order.OrderDtos.PaymentMethod;
import com.momcravings.api.order.OrderDtos.PaymentStatus;
import com.momcravings.api.order.OrderingRules.MealPeriod;
import com.momcravings.api.plan.SubscriptionPlan;
import com.momcravings.api.plan.SubscriptionPlan.PlanMealType;
import com.momcravings.api.settings.BusinessSettings;
import com.momcravings.api.subscription.SubscriptionRules.Meal;
import com.momcravings.api.subscription.SubscriptionRules.MealStatus;
import com.momcravings.api.user.Address;
import com.momcravings.api.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A customer's tiffin subscription. Plan, customer and address are snapshots taken when it is bought, so
 * later edits to the plan or profile don't change it.
 *
 * <p>Invariant while ACTIVE: the meals that aren't SKIPPED number exactly {@code totalMeals}. Skipping a meal
 * adds one at the end; pausing removes upcoming meals and resuming schedules them again.
 */
@Entity
@Table(name = "customer_subscriptions")
public class CustomerSubscription {

    public enum Status { PENDING, ACTIVE, PAUSED, EXPIRED, CANCELLED }

    /** Frontend CustomerSubscription. */
    public record Dto(String id, String subscriptionNumber, String customerId, String customerName, String planId,
                      String planName, PlanMealType mealType, LocalDate startDate, LocalDate endDate, int totalMeals,
                      int mealsConsumed, Status status, int amountPaid, PaymentMethod paymentMethod,
                      PaymentStatus paymentStatus, Address deliveryAddress, LocalDate pausedOn, List<Meal> schedule, Instant createdAt) {}

    @Id
    private String id;
    private String subscriptionNumber;
    private String customerId;
    private String customerName;
    private String planId;
    private String planName;
    @Enumerated(EnumType.STRING)
    private PlanMealType mealType;
    private LocalDate startDate;
    private LocalDate endDate;
    private int totalMeals;
    private int mealsConsumed;
    @Enumerated(EnumType.STRING)
    private Status status;
    private int amountPaid;
    @Enumerated(EnumType.STRING)
    private PaymentMethod paymentMethod;
    @Enumerated(EnumType.STRING)
    private PaymentStatus paymentStatus = PaymentStatus.COD_PENDING;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Address deliveryAddress;
    private LocalDate pausedOn;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<Meal> schedule = new ArrayList<>();
    private Instant createdAt;

    protected CustomerSubscription() {}

    /** Starts ACTIVE: payment is cash on delivery, collected with the first meal. */
    public CustomerSubscription(String id, String number, User user, SubscriptionPlan.Dto plan, Address address,
                                PaymentMethod paymentMethod, List<Meal> schedule, Instant now) {
        this.id = id;
        this.subscriptionNumber = number;
        this.customerId = user.getId();
        this.customerName = user.getFullName();
        this.planId = plan.id();
        this.planName = plan.name();
        this.mealType = plan.mealType();
        this.totalMeals = plan.totalMeals();
        this.amountPaid = plan.price();
        this.paymentMethod = paymentMethod;
        this.deliveryAddress = address;
        this.status = Status.ACTIVE;
        this.schedule = new ArrayList<>(schedule);
        this.startDate = schedule.getFirst().date();
        this.endDate = schedule.getLast().date();
        this.createdAt = now;
    }

    public String getId() { return id; }
    public String getCustomerId() { return customerId; }

    public void setPaymentStatus(PaymentStatus paymentStatus) {
        this.paymentStatus = paymentStatus;
    }
    public PlanMealType getMealType() { return mealType; }
    public Status getStatus() { return status; }

    /** ACTIVE and PAUSED subscriptions still hold meals for the customer. */
    public boolean isLive() {
        return status == Status.ACTIVE || status == Status.PAUSED;
    }

    /** Meals whose window has ended count as delivered; an ACTIVE subscription with none left expires. */
    public void settle(BusinessSettings s, LocalDateTime now) {
        List<Meal> settled = schedule.stream()
                .map(m -> m.status() == MealStatus.SCHEDULED && SubscriptionRules.isServed(s, m.date(), m.period(), now)
                        ? m.with(MealStatus.DELIVERED) : m)
                .toList();
        setSchedule(settled);
        if (status == Status.ACTIVE && schedule.stream().noneMatch(m -> m.status() == MealStatus.SCHEDULED)) {
            status = Status.EXPIRED;
        }
    }

    public void skip(BusinessSettings s, LocalDate date, MealPeriod period, LocalDateTime now) {
        requireStatus(Status.ACTIVE, "Only an active subscription's meals can be skipped.");
        int index = indexOf(date, period);
        if (index < 0 || schedule.get(index).status() != MealStatus.SCHEDULED) {
            throw ApiException.notFound("Scheduled meal");
        }
        if (!SubscriptionRules.isOpen(s, date, period, now)) {
            throw ApiException.conflict("Too late to skip", "The kitchen has started preparing this meal.", null, null);
        }
        List<Meal> meals = new ArrayList<>(schedule);
        meals.set(index, meals.get(index).with(MealStatus.SKIPPED));
        Meal last = meals.getLast();
        meals.addAll(SubscriptionRules.schedule(s, mealType, last.date(), last.period(), 1, now));
        setSchedule(meals);
    }

    public void pause(BusinessSettings s, LocalDateTime now) {
        requireStatus(Status.ACTIVE, "Only an active subscription can be paused.");
        if (!dropUpcoming(s, now)) {
            throw ApiException.conflict("Nothing to pause", "There are no upcoming meals left to pause.", null, null);
        }
        status = Status.PAUSED;
        pausedOn = now.toLocalDate();
    }

    /** Schedules the meals still owed from the next open meal after the last one kept. */
    public void resume(BusinessSettings s, LocalDateTime now) {
        requireStatus(Status.PAUSED, "Only a paused subscription can be resumed.");
        int owed = totalMeals - (int) schedule.stream().filter(m -> m.status() != MealStatus.SKIPPED).count();
        LocalDate today = now.toLocalDate();
        Meal last = schedule.isEmpty() ? null : schedule.getLast();
        boolean continueAfterLast = last != null && !last.date().isBefore(today);
        List<Meal> meals = new ArrayList<>(schedule);
        meals.addAll(SubscriptionRules.schedule(s, mealType, continueAfterLast ? last.date() : today,
                continueAfterLast ? last.period() : null, owed, now));
        setSchedule(meals);
        status = Status.ACTIVE;
        pausedOn = null;
    }

    public void cancel(BusinessSettings s, LocalDateTime now) {
        if (!isLive() && status != Status.PENDING) {
            throw ApiException.conflict("Subscription can't be cancelled", "This subscription has already ended.", null, null);
        }
        dropUpcoming(s, now);
        status = Status.CANCELLED;
        pausedOn = null;
    }

    public Dto toDto() {
        return new Dto(id, subscriptionNumber, customerId, customerName, planId, planName, mealType, startDate, endDate,
                totalMeals, mealsConsumed, status, amountPaid, paymentMethod, paymentStatus, deliveryAddress, pausedOn, schedule, createdAt);
    }

    /** Removes scheduled meals that are still before their cut-off. Returns whether any were removed. */
    private boolean dropUpcoming(BusinessSettings s, LocalDateTime now) {
        List<Meal> kept = schedule.stream()
                .filter(m -> m.status() != MealStatus.SCHEDULED || !SubscriptionRules.isOpen(s, m.date(), m.period(), now))
                .toList();
        boolean changed = kept.size() != schedule.size();
        setSchedule(kept);
        return changed;
    }

    private void setSchedule(List<Meal> meals) {
        schedule = new ArrayList<>(meals);
        mealsConsumed = (int) schedule.stream().filter(m -> m.status() == MealStatus.DELIVERED).count();
        if (!schedule.isEmpty()) {
            endDate = schedule.getLast().date();
        }
    }

    private int indexOf(LocalDate date, MealPeriod period) {
        for (int i = 0; i < schedule.size(); i++) {
            if (schedule.get(i).date().equals(date) && schedule.get(i).period() == period) {
                return i;
            }
        }
        return -1;
    }

    private void requireStatus(Status required, String detail) {
        if (status != required) {
            throw ApiException.conflict("Not allowed", detail, null, null);
        }
    }
}

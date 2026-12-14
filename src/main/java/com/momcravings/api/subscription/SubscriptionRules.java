package com.momcravings.api.subscription;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.momcravings.api.order.OrderingRules;
import com.momcravings.api.order.OrderingRules.MealPeriod;
import com.momcravings.api.plan.SubscriptionPlan.PlanMealType;
import com.momcravings.api.settings.BusinessSettings;

/**
 * How subscription meals are scheduled. Port of the frontend's core/utils/subscription.ts: keep both in step.
 *
 * <ul>
 *   <li>Meals fall on working days only. A LUNCH_DINNER plan gets lunch then dinner each day.</li>
 *   <li>A meal can be booked, skipped, paused or cancelled until its cut-off time (lunchCutoff / dinnerCutoff).</li>
 *   <li>A subscription can start from today up to {@link #START_DAYS_AHEAD} - 1 days ahead.</li>
 *   <li>A scheduled meal counts as delivered once its meal window (lunchTo / dinnerTo) has ended.</li>
 * </ul>
 */
public final class SubscriptionRules {

    public enum MealStatus { SCHEDULED, DELIVERED, SKIPPED }

    /** Frontend MealDelivery. */
    public record Meal(LocalDate date, MealPeriod period, MealStatus status) {
        public Meal with(MealStatus newStatus) {
            return new Meal(date, period, newStatus);
        }

        boolean isAfter(LocalDate otherDate, MealPeriod otherPeriod) {
            int byDate = date.compareTo(otherDate);
            return byDate > 0 || (byDate == 0 && period.ordinal() > otherPeriod.ordinal());
        }
    }

    /** Today plus the next 13 days. */
    public static final int START_DAYS_AHEAD = 14;
    /** Safety stop when looking for working days (a kitchen closed every day would never fill a plan). */
    private static final int MAX_SCAN_DAYS = 400;

    private SubscriptionRules() {}

    public static List<MealPeriod> periods(PlanMealType type) {
        return switch (type) {
            case LUNCH -> List.of(MealPeriod.LUNCH);
            case DINNER -> List.of(MealPeriod.DINNER);
            case LUNCH_DINNER -> List.of(MealPeriod.LUNCH, MealPeriod.DINNER);
        };
    }

    /** The meal can still be booked or changed: a working day, before that meal's cut-off. */
    public static boolean isOpen(BusinessSettings s, LocalDate date, MealPeriod period, LocalDateTime now) {
        return OrderingRules.isWorkingDay(s, date) && now.isBefore(OrderingRules.cutoffAt(s, date, period));
    }

    public static boolean isServed(BusinessSettings s, LocalDate date, MealPeriod period, LocalDateTime now) {
        return !now.isBefore(OrderingRules.windowEndAt(s, date, period));
    }

    /** Why a subscription can't start on that date, or null when it can. Same messages as the frontend. */
    public static String startClosedReason(BusinessSettings s, PlanMealType type, LocalDate start, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        if (start.isBefore(today) || !start.isBefore(today.plusDays(START_DAYS_AHEAD))) {
            return "A subscription can start from today up to " + (START_DAYS_AHEAD - 1) + " days ahead.";
        }
        if (!OrderingRules.isWorkingDay(s, start)) {
            return "Our kitchen is closed on " + start.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + "s.";
        }
        if (periods(type).stream().noneMatch(p -> isOpen(s, start, p, now))) {
            return "Today's meals can no longer be booked. Please start from the next working day.";
        }
        return null;
    }

    /**
     * The next {@code count} open meals from {@code from}; on that first day, periods up to and including
     * {@code after} are left out (null keeps them all).
     */
    public static List<Meal> schedule(BusinessSettings s, PlanMealType type, LocalDate from, MealPeriod after,
                                      int count, LocalDateTime now) {
        List<Meal> meals = new ArrayList<>();
        LocalDate date = from;
        for (int day = 0; meals.size() < count && day < MAX_SCAN_DAYS; day++, date = date.plusDays(1)) {
            for (MealPeriod period : periods(type)) {
                boolean alreadyCovered = day == 0 && after != null && period.ordinal() <= after.ordinal();
                if (!alreadyCovered && meals.size() < count && isOpen(s, date, period, now)) {
                    meals.add(new Meal(date, period, MealStatus.SCHEDULED));
                }
            }
        }
        return meals;
    }
}

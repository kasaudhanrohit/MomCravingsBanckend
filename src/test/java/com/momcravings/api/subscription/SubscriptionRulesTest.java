package com.momcravings.api.subscription;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.momcravings.api.order.OrderingRules.MealPeriod;
import com.momcravings.api.plan.SubscriptionPlan.PlanMealType;
import com.momcravings.api.settings.BusinessSettings;
import com.momcravings.api.settings.SettingsFixture;
import com.momcravings.api.subscription.SubscriptionRules.Meal;
import org.junit.jupiter.api.Test;

/** Same cases as the frontend's subscription rules (core/utils/subscription.ts). */
class SubscriptionRulesTest {

    private final BusinessSettings s = SettingsFixture.standard();
    /** A Wednesday. */
    private final LocalDate wed = LocalDate.of(2026, 12, 9);

    @Test
    void mealsFallOnWorkingDaysOnly() {
        List<Meal> meals = SubscriptionRules.schedule(s, PlanMealType.LUNCH, wed, null, 6, wed.atTime(9, 0));
        // Wed-Sat, then Monday and Tuesday: Sunday the 13th is skipped.
        assertThat(meals).extracting(Meal::date).containsExactly(wed, wed.plusDays(1), wed.plusDays(2), wed.plusDays(3),
                wed.plusDays(5), wed.plusDays(6));
        assertThat(meals).allMatch(m -> m.period() == MealPeriod.LUNCH && m.status() == SubscriptionRules.MealStatus.SCHEDULED);
    }

    @Test
    void mealsPastTheirCutOffAreLeftOut() {
        LocalDateTime afterLunchCutoff = wed.atTime(11, 0);
        List<Meal> both = SubscriptionRules.schedule(s, PlanMealType.LUNCH_DINNER, wed, null, 3, afterLunchCutoff);
        assertThat(both).extracting(Meal::date, Meal::period).containsExactly(
                org.assertj.core.groups.Tuple.tuple(wed, MealPeriod.DINNER),
                org.assertj.core.groups.Tuple.tuple(wed.plusDays(1), MealPeriod.LUNCH),
                org.assertj.core.groups.Tuple.tuple(wed.plusDays(1), MealPeriod.DINNER));
        // Continue after a given meal: only later meals.
        List<Meal> next = SubscriptionRules.schedule(s, PlanMealType.LUNCH_DINNER, wed.plusDays(1), MealPeriod.DINNER, 1, afterLunchCutoff);
        assertThat(next).extracting(Meal::date, Meal::period).containsExactly(org.assertj.core.groups.Tuple.tuple(wed.plusDays(2), MealPeriod.LUNCH));
    }

    @Test
    void startDateRules() {
        LocalDateTime morning = wed.atTime(9, 0);
        assertThat(SubscriptionRules.startClosedReason(s, PlanMealType.LUNCH, wed, morning)).isNull();
        assertThat(SubscriptionRules.startClosedReason(s, PlanMealType.LUNCH, wed, wed.atTime(11, 0)))
                .isEqualTo("Today's meals can no longer be booked. Please start from the next working day.");
        // Dinner is still open after the lunch cut-off.
        assertThat(SubscriptionRules.startClosedReason(s, PlanMealType.LUNCH_DINNER, wed, wed.atTime(11, 0))).isNull();
        assertThat(SubscriptionRules.startClosedReason(s, PlanMealType.LUNCH, LocalDate.of(2026, 12, 13), morning))
                .isEqualTo("Our kitchen is closed on Sundays.");
        assertThat(SubscriptionRules.startClosedReason(s, PlanMealType.LUNCH, wed.plusDays(13), morning)).isNull();
        assertThat(SubscriptionRules.startClosedReason(s, PlanMealType.LUNCH, wed.plusDays(14), morning))
                .isEqualTo("A subscription can start from today up to 13 days ahead.");
        assertThat(SubscriptionRules.startClosedReason(s, PlanMealType.LUNCH, wed.minusDays(1), morning)).isNotNull();
    }

    @Test
    void servedOnceTheMealWindowEnds() {
        assertThat(SubscriptionRules.isServed(s, wed, MealPeriod.LUNCH, wed.atTime(14, 29))).isFalse();
        assertThat(SubscriptionRules.isServed(s, wed, MealPeriod.LUNCH, wed.atTime(14, 30))).isTrue();
        assertThat(SubscriptionRules.isOpen(s, wed, MealPeriod.DINNER, wed.atTime(17, 29))).isTrue();
        assertThat(SubscriptionRules.isOpen(s, wed, MealPeriod.DINNER, wed.atTime(17, 30))).isFalse();
    }
}

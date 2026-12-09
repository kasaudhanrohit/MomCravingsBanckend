package com.momcravings.api.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.momcravings.api.order.OrderingRules.MealPeriod;
import com.momcravings.api.order.OrderingRules.Slot;
import com.momcravings.api.order.OrderDtos.FulfilmentType;
import com.momcravings.api.settings.BusinessSettings;
import com.momcravings.api.settings.SettingsFixture;
import org.junit.jupiter.api.Test;

/** Same cases as the frontend's ordering rules (core/utils/ordering.ts). */
class OrderingRulesTest {

    private final BusinessSettings s = SettingsFixture.standard();
    /** A Wednesday. */
    private final LocalDate wed = LocalDate.of(2026, 12, 9);

    @Test
    void mealWindowsAreSplitIntoHourSlots() {
        assertThat(OrderingRules.slots(s, MealPeriod.LUNCH)).extracting(Slot::id)
                .containsExactly("LUNCH-12:00", "LUNCH-13:00", "LUNCH-14:00");
        Slot last = OrderingRules.slots(s, MealPeriod.DINNER).get(2);
        assertThat(last).isEqualTo(new Slot("DINNER-21:30", MealPeriod.DINNER, "9:30 PM – 10:00 PM", "21:30", "22:00"));
        assertThat(OrderingRules.slot(s, "DINNER-20:30")).isPresent();
        assertThat(OrderingRules.slot(s, "DINNER-20:00")).isEmpty();
    }

    @Test
    void cutOffClosesTheMealForThatDay() {
        assertThat(OrderingRules.closedReason(s, wed, MealPeriod.LUNCH, wed.atTime(10, 29))).isNull();
        assertThat(OrderingRules.closedReason(s, wed, MealPeriod.LUNCH, wed.atTime(10, 30)))
                .isEqualTo("Orders for lunch on 2026-12-09 closed at 10:30 AM.");
        // Lunch is closed but dinner is still open until 17:30.
        assertThat(OrderingRules.closedReason(s, wed, MealPeriod.DINNER, wed.atTime(11, 0))).isNull();
        assertThat(OrderingRules.closedReason(s, wed, MealPeriod.DINNER, wed.atTime(17, 30))).isNotNull();
        // Tomorrow's lunch is open late tonight.
        assertThat(OrderingRules.closedReason(s, wed.plusDays(1), MealPeriod.LUNCH, wed.atTime(23, 0))).isNull();
    }

    @Test
    void onlyWorkingDaysInTheNextWeek() {
        LocalDateTime now = wed.atTime(9, 0);
        assertThat(OrderingRules.closedReason(s, LocalDate.of(2026, 12, 13), MealPeriod.LUNCH, now))
                .isEqualTo("Our kitchen is closed on Sundays.");
        assertThat(OrderingRules.closedReason(s, wed.minusDays(1), MealPeriod.LUNCH, now)).startsWith("Orders can be scheduled");
        assertThat(OrderingRules.closedReason(s, wed.plusDays(6), MealPeriod.LUNCH, now)).isNull();
        assertThat(OrderingRules.closedReason(s, wed.plusDays(7), MealPeriod.LUNCH, now)).startsWith("Orders can be scheduled");
    }

    @Test
    void deliveryChargeMatchesTheCart() {
        assertThat(OrderService.deliveryCharge(s, 298, FulfilmentType.DELIVERY)).isEqualTo(30);
        assertThat(OrderService.deliveryCharge(s, 299, FulfilmentType.DELIVERY)).isZero();
        assertThat(OrderService.deliveryCharge(s, 120, FulfilmentType.PICKUP)).isZero();
    }
}

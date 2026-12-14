package com.momcravings.api.order;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

import com.momcravings.api.settings.BusinessSettings;

/**
 * When an order can be scheduled. Port of the frontend's core/utils/ordering.ts: keep both in step.
 *
 * <ul>
 *   <li>Each meal window (lunchFrom-lunchTo, dinnerFrom-dinnerTo) is split into one-hour slots; the last
 *       one may be shorter. Slot ids are "LUNCH-12:00", "DINNER-19:30", ...</li>
 *   <li>A date can be ordered for if it is a working day, from today up to {@link #DAYS_AHEAD} days ahead.</li>
 *   <li>A meal on a date closes at its cut-off time (lunchCutoff / dinnerCutoff) on that date.</li>
 * </ul>
 */
public final class OrderingRules {

    public enum MealPeriod { LUNCH, DINNER }

    /** Frontend TimeSlot. Also stored with the order as a snapshot. */
    public record Slot(String id, MealPeriod period, String label, String start, String end) {}

    /** Today plus the next six days. */
    public static final int DAYS_AHEAD = 7;
    private static final int SLOT_MINUTES = 60;

    private OrderingRules() {}

    public static List<Slot> slots(BusinessSettings s, MealPeriod period) {
        String from = period == MealPeriod.LUNCH ? s.getLunchFrom() : s.getDinnerFrom();
        String to = period == MealPeriod.LUNCH ? s.getLunchTo() : s.getDinnerTo();
        int end = minutes(to);
        List<Slot> slots = new ArrayList<>();
        for (int start = minutes(from); start < end; start += SLOT_MINUTES) {
            int slotEnd = Math.min(start + SLOT_MINUTES, end);
            String a = hhmm(start);
            String b = hhmm(slotEnd);
            slots.add(new Slot(period.name() + "-" + a, period, formatTime(a) + " – " + formatTime(b), a, b));
        }
        return slots;
    }

    public static Optional<Slot> slot(BusinessSettings s, String slotId) {
        return Stream.of(MealPeriod.values()).flatMap(p -> slots(s, p).stream()).filter(x -> x.id().equals(slotId)).findFirst();
    }

    /** Why the meal can't be ordered for that date, or null when it can. */
    public static String closedReason(BusinessSettings s, LocalDate date, MealPeriod period, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        if (date.isBefore(today) || !date.isBefore(today.plusDays(DAYS_AHEAD))) {
            return "Orders can be scheduled from today up to " + (DAYS_AHEAD - 1) + " days ahead.";
        }
        if (!isWorkingDay(s, date)) {
            return "Our kitchen is closed on " + date.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + "s.";
        }
        String cutoff = cutoff(s, period);
        if (!now.isBefore(cutoffAt(s, date, period))) {
            return "Orders for " + period.name().toLowerCase(Locale.ROOT) + " on " + date + " closed at " + formatTime(cutoff) + ".";
        }
        return null;
    }

    public static boolean isWorkingDay(BusinessSettings s, LocalDate date) {
        String weekday = date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH).toUpperCase(Locale.ROOT);
        return s.getWorkingDays().contains(weekday);
    }

    public static String cutoff(BusinessSettings s, MealPeriod period) {
        return period == MealPeriod.LUNCH ? s.getLunchCutoff() : s.getDinnerCutoff();
    }

    /** When the meal on that date stops taking orders and changes: the kitchen starts cooking. */
    public static LocalDateTime cutoffAt(BusinessSettings s, LocalDate date, MealPeriod period) {
        return date.atTime(LocalTime.parse(cutoff(s, period)));
    }

    /** When the meal window on that date ends (lunchTo / dinnerTo). */
    public static LocalDateTime windowEndAt(BusinessSettings s, LocalDate date, MealPeriod period) {
        return date.atTime(LocalTime.parse(period == MealPeriod.LUNCH ? s.getLunchTo() : s.getDinnerTo()));
    }

    private static int minutes(String hhmm) {
        LocalTime t = LocalTime.parse(hhmm);
        return t.getHour() * 60 + t.getMinute();
    }

    private static String hhmm(int minutes) {
        return String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60);
    }

    /** "13:30" -> "1:30 PM", like the frontend's formatTime(). */
    public static String formatTime(String hhmm) {
        LocalTime t = LocalTime.parse(hhmm);
        int hour = t.getHour() % 12 == 0 ? 12 : t.getHour() % 12;
        return hour + ":" + String.format(Locale.ROOT, "%02d", t.getMinute()) + (t.getHour() >= 12 ? " PM" : " AM");
    }
}

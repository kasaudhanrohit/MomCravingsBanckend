package com.momcravings.api.menu;

import java.time.Clock;
import java.time.LocalDate;

import com.momcravings.api.common.ApiException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin clean-up of old daily menus. All menus live in one table (one row per date); a past day's menu is no
 * longer used by anything, since orders keep their own copy of the dishes and prices. Only days before today
 * can be removed here, so today's and upcoming menus are never touched.
 */
@RestController
@RequestMapping("/api/v1/admin/menus/past")
@Transactional
public class PastMenuController {

    /** How many past menus are stored, and the oldest date (null when there are none). */
    public record Summary(long count, LocalDate oldest) {}

    public record Deleted(int deleted) {}

    private final MenuRepository menus;
    private final Clock clock;

    public PastMenuController(MenuRepository menus, Clock clock) {
        this.menus = menus;
        this.clock = clock;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public Summary summary() {
        LocalDate today = LocalDate.now(clock);
        return new Summary(menus.countByDateBefore(today),
                menus.findFirstByDateBeforeOrderByDateAsc(today).map(DailyMenu::getDate).orElse(null));
    }

    /** Deletes menus dated before {@code before} (default: today). {@code before} may not be after today. */
    @DeleteMapping
    public Deleted delete(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate before) {
        LocalDate today = LocalDate.now(clock);
        LocalDate cutoff = before == null ? today : before;
        if (cutoff.isAfter(today)) {
            throw ApiException.badRequest("Invalid date", "Only past menus can be deleted: 'before' must be today or earlier.");
        }
        return new Deleted(menus.deleteByDateBefore(cutoff));
    }
}

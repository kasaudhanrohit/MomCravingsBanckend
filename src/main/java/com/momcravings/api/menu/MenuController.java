package com.momcravings.api.menu;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.momcravings.api.catalog.CatalogService;
import com.momcravings.api.common.ApiException;
import com.momcravings.api.common.Ids;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Daily menus. GET /menus/{date} answers 404 when no menu is set for the day; the frontend then
 * shows the standard menu (every dish for that meal).
 */
@RestController
@RequestMapping("/api/v1/menus")
@Transactional
public class MenuController {

    private static final int MAX_RANGE_DAYS = 120;

    private final MenuRepository menus;
    private final CatalogService catalog;

    public MenuController(MenuRepository menus, CatalogService catalog) {
        this.menus = menus;
        this.catalog = catalog;
    }

    @GetMapping("/{date}")
    @Transactional(readOnly = true)
    public DailyMenu.Dto byDate(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return menus.findByDate(date).map(DailyMenu::toDto)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Not found", "No menu is set for " + date + "."));
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<DailyMenu.Dto> list(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS) {
            throw ApiException.badRequest("Invalid range", "'to' must be on or after 'from' and at most " + MAX_RANGE_DAYS + " days later.");
        }
        return menus.findByDateBetweenOrderByDateAsc(from, to).stream().map(DailyMenu::toDto).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DailyMenu.Dto create(@Valid @RequestBody DailyMenu.Dto request) {
        validateFoods(request);
        if (menus.findByDate(request.date()).isPresent()) {
            throw duplicate(request.date());
        }
        DailyMenu menu = new DailyMenu(Ids.newId("m-"));
        menu.apply(request);
        return menus.save(menu).toDto();
    }

    /** Updates the menu with the body's id (its date may change) or, without an id, the menu on {date}. */
    @PutMapping("/{date}")
    public DailyMenu.Dto update(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                @Valid @RequestBody DailyMenu.Dto request) {
        if (!date.equals(request.date())) {
            throw ApiException.badRequest("Date mismatch", "The date in the URL and in the body must be the same.");
        }
        validateFoods(request);
        boolean hasId = request.id() != null && !request.id().isBlank();
        DailyMenu menu = (hasId ? menus.findById(request.id()) : menus.findByDate(date))
                .orElseThrow(() -> ApiException.notFound("Menu"));
        Optional<DailyMenu> sameDay = menus.findByDate(date);
        if (sameDay.isPresent() && !sameDay.get().getId().equals(menu.getId())) {
            throw duplicate(date);
        }
        menu.apply(request);
        return menu.toDto();
    }

    @DeleteMapping("/id/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        menus.delete(menus.findById(id).orElseThrow(() -> ApiException.notFound("Menu")));
    }

    private void validateFoods(DailyMenu.Dto menu) {
        for (DailyMenu.MealSlot slot : List.of(menu.lunch(), menu.dinner())) {
            List<String> ids = new ArrayList<>(slot.foodIds());
            if (!catalog.allFoodsExist(ids)) {
                throw ApiException.badRequest("Unknown dish", "The menu contains a dish that does not exist.");
            }
            if (!ids.containsAll(slot.specialFoodIds())) {
                throw ApiException.badRequest("Invalid specials", "Today's specials must be dishes on that meal's menu.");
            }
        }
    }

    private static ApiException duplicate(LocalDate date) {
        return new ApiException(HttpStatus.CONFLICT, "Duplicate menu", "A menu for " + date + " already exists.");
    }
}

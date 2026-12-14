package com.momcravings.api.menu;

import java.time.LocalDate;
import java.util.List;

import com.momcravings.api.common.Patterns;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "daily_menus")
public class DailyMenu {

    /** One meal of a day's menu (frontend MealSlotConfig); stored as jsonb. */
    public record MealSlot(
            boolean enabled,
            @NotNull @Size(max = 100) List<@NotBlank String> foodIds,
            @NotNull @Size(max = 20) List<@NotBlank String> specialFoodIds,
            @NotNull @Pattern(regexp = Patterns.TIME_OF_DAY, message = "must be HH:mm") String cutoffTime,
            @NotNull @Pattern(regexp = Patterns.TIME_OF_DAY, message = "must be HH:mm") String serveFrom,
            @NotNull @Pattern(regexp = Patterns.TIME_OF_DAY, message = "must be HH:mm") String serveTo) {}

    /** Frontend DailyMenu. {@code id} is empty or missing when creating. */
    public record Dto(String id, @NotNull LocalDate date, @NotNull @Valid MealSlot lunch, @NotNull @Valid MealSlot dinner,
                      @Size(max = 500) String note) {}

    @Id
    private String id;
    @Column(name = "menu_date")
    private LocalDate date;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private MealSlot lunch;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private MealSlot dinner;
    private String note;

    protected DailyMenu() {}

    public DailyMenu(String id) {
        this.id = id;
    }

    public String getId() { return id; }

    public LocalDate getDate() { return date; }

    public void apply(Dto d) {
        this.date = d.date();
        this.lunch = d.lunch();
        this.dinner = d.dinner();
        this.note = d.note() == null || d.note().isBlank() ? null : d.note().trim();
    }

    public Dto toDto() {
        return new Dto(id, date, lunch, dinner, note);
    }
}

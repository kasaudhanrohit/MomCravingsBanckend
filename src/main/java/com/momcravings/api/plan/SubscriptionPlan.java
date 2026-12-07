package com.momcravings.api.plan;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "subscription_plans")
public class SubscriptionPlan {

    public enum PlanMealType { LUNCH, DINNER, LUNCH_DINNER }

    public enum Duration { WEEKLY, MONTHLY }

    public record Dto(String id, String name, String description, PlanMealType mealType, Duration duration,
                      int validityDays, int totalMeals, int price, Integer mrp, List<String> benefits,
                      boolean popular, boolean active) {}

    /** SubscriptionPlanUpsertRequest = SubscriptionPlan without id. */
    public record Request(
            @NotBlank @Size(max = 120) String name,
            @NotNull @Size(max = 500) String description,
            @NotNull PlanMealType mealType,
            @NotNull Duration duration,
            @Positive @Max(366) int validityDays,
            @Positive @Max(1000) int totalMeals,
            @Positive @Max(1_000_000) int price,
            @Positive @Max(1_000_000) Integer mrp,
            @NotNull @Size(max = 20) List<@NotBlank @Size(max = 200) String> benefits,
            boolean popular,
            boolean active) {}

    @Id
    private String id;
    private String name;
    private String description;
    @Enumerated(EnumType.STRING)
    private PlanMealType mealType;
    @Enumerated(EnumType.STRING)
    private Duration duration;
    private int validityDays;
    private int totalMeals;
    private int price;
    private Integer mrp;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<String> benefits = new ArrayList<>();
    private boolean popular;
    private boolean active;

    protected SubscriptionPlan() {}

    public SubscriptionPlan(String id) {
        this.id = id;
    }

    public void apply(Request r) {
        name = r.name().trim();
        description = r.description().trim();
        mealType = r.mealType();
        duration = r.duration();
        validityDays = r.validityDays();
        totalMeals = r.totalMeals();
        price = r.price();
        mrp = r.mrp();
        benefits = new ArrayList<>(r.benefits());
        popular = r.popular();
        active = r.active();
    }

    public Dto toDto() {
        return new Dto(id, name, description, mealType, duration, validityDays, totalMeals, price, mrp, benefits, popular, active);
    }
}

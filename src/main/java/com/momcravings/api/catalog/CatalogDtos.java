package com.momcravings.api.catalog;

import java.time.Instant;
import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** JSON shapes of categories and foods (frontend food.model.ts). */
public final class CatalogDtos {

    private CatalogDtos() {}

    public enum MealType { LUNCH, DINNER, BOTH }

    public enum DietType { VEG, NON_VEG }

    public record CategoryDto(String id, String name, String slug, String description, String imageUrl, boolean active, int sortOrder) {}

    /** CategoryUpsertRequest = Category without id and slug. */
    public record CategoryRequest(
            @NotBlank @Size(max = 80) String name,
            @Size(max = 500) String description,
            @Size(max = 500) String imageUrl,
            boolean active,
            @Min(0) @Max(10_000) int sortOrder) {}

    public record FoodDto(
            String id, String name, String slug, String description, String categoryId,
            MealType mealType, DietType dietType, int price, Integer mrp, String imageUrl,
            List<String> gallery, List<String> ingredients, List<String> dietaryInfo,
            Integer calories, int spiceLevel, boolean available, boolean featured,
            int popularity, double rating, int ratingCount, Instant createdAt, Instant updatedAt) {}

    /** FoodUpsertRequest = FoodItem without id, slug, timestamps, popularity and ratings (those are server-owned). */
    public record FoodRequest(
            @NotBlank @Size(max = 120) String name,
            @NotNull @Size(max = 2000) String description,
            @NotBlank String categoryId,
            @NotNull MealType mealType,
            @NotNull DietType dietType,
            @Positive @Max(100_000) int price,
            @Positive @Max(100_000) Integer mrp,
            @NotNull @Size(max = 500) String imageUrl,
            @NotNull @Size(max = 10) List<@NotBlank @Size(max = 500) String> gallery,
            @NotNull @Size(max = 40) List<@NotBlank @Size(max = 100) String> ingredients,
            @NotNull @Size(max = 20) List<@NotBlank @Size(max = 100) String> dietaryInfo,
            @PositiveOrZero @Max(10_000) Integer calories,
            @Min(0) @Max(3) int spiceLevel,
            boolean available,
            boolean featured) {}

    public record AvailabilityRequest(@NotNull Boolean available) {}
}

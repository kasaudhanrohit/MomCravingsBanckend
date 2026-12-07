package com.momcravings.api.catalog;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.momcravings.api.catalog.CatalogDtos.DietType;
import com.momcravings.api.catalog.CatalogDtos.FoodDto;
import com.momcravings.api.catalog.CatalogDtos.FoodRequest;
import com.momcravings.api.catalog.CatalogDtos.MealType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "foods")
public class Food {

    @Id
    private String id;
    private String name;
    private String slug;
    private String description;
    private String categoryId;
    @Enumerated(EnumType.STRING)
    private MealType mealType;
    @Enumerated(EnumType.STRING)
    private DietType dietType;
    private int price;
    private Integer mrp;
    private String imageUrl;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<String> gallery = new ArrayList<>();
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<String> ingredients = new ArrayList<>();
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<String> dietaryInfo = new ArrayList<>();
    private Integer calories;
    private int spiceLevel;
    private boolean available;
    private boolean featured;
    private int popularity;
    private double rating;
    private int ratingCount;
    private Instant createdAt;
    private Instant updatedAt;

    protected Food() {}

    /** A new dish starts mid-table for popularity and without ratings, as in the mock backend. */
    public Food(String id, Instant now) {
        this.id = id;
        this.popularity = 50;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getSlug() { return slug; }
    public String getDescription() { return description; }
    public String getCategoryId() { return categoryId; }
    public MealType getMealType() { return mealType; }
    public DietType getDietType() { return dietType; }
    public int getPrice() { return price; }
    public List<String> getIngredients() { return ingredients; }
    public boolean isAvailable() { return available; }
    public int getPopularity() { return popularity; }

    public void apply(FoodRequest r, String slug, Instant now) {
        this.name = r.name().trim();
        this.slug = slug;
        this.description = r.description().trim();
        this.categoryId = r.categoryId();
        this.mealType = r.mealType();
        this.dietType = r.dietType();
        this.price = r.price();
        this.mrp = r.mrp();
        this.imageUrl = r.imageUrl().trim();
        this.gallery = new ArrayList<>(r.gallery());
        this.ingredients = new ArrayList<>(r.ingredients());
        this.dietaryInfo = new ArrayList<>(r.dietaryInfo());
        this.calories = r.calories();
        this.spiceLevel = r.spiceLevel();
        this.available = r.available();
        this.featured = r.featured();
        this.updatedAt = now;
    }

    public void setAvailable(boolean available, Instant now) {
        this.available = available;
        this.updatedAt = now;
    }

    public FoodDto toDto() {
        return new FoodDto(id, name, slug, description, categoryId, mealType, dietType, price, mrp, imageUrl,
                gallery, ingredients, dietaryInfo, calories, spiceLevel, available, featured,
                popularity, rating, ratingCount, createdAt, updatedAt);
    }
}

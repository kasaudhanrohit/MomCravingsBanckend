package com.momcravings.api.catalog;

import java.time.Clock;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

import com.momcravings.api.catalog.CatalogDtos.CategoryDto;
import com.momcravings.api.catalog.CatalogDtos.CategoryRequest;
import com.momcravings.api.catalog.CatalogDtos.DietType;
import com.momcravings.api.catalog.CatalogDtos.FoodDto;
import com.momcravings.api.catalog.CatalogDtos.FoodRequest;
import com.momcravings.api.catalog.CatalogDtos.MealType;
import com.momcravings.api.common.ApiException;
import com.momcravings.api.common.Ids;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CatalogService {

    /** Query parameters of GET /foods (frontend FoodQuery). */
    public record FoodQuery(String search, String categoryId, MealType mealType, DietType dietType,
                            Integer minPrice, Integer maxPrice, boolean availableOnly, String sort) {}

    private final CategoryRepository categories;
    private final FoodRepository foods;
    private final Clock clock;

    public CatalogService(CategoryRepository categories, FoodRepository foods, Clock clock) {
        this.categories = categories;
        this.foods = foods;
        this.clock = clock;
    }

    // ---- Categories -------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<CategoryDto> listCategories() {
        return categories.findAllByOrderBySortOrderAscNameAsc().stream().map(Category::toDto).toList();
    }

    public CategoryDto createCategory(CategoryRequest request) {
        return saveCategory(new Category(Ids.newId("c-")), request, null);
    }

    public CategoryDto updateCategory(String id, CategoryRequest request) {
        Category category = categories.findById(id).orElseThrow(() -> ApiException.notFound("Category"));
        return saveCategory(category, request, id);
    }

    public void deleteCategory(String id) {
        if (!categories.existsById(id)) {
            throw ApiException.notFound("Category");
        }
        long inUse = foods.countByCategoryId(id);
        if (inUse > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "Category in use",
                    "This category still has " + inUse + " food item(s). Move or delete them first.");
        }
        categories.deleteById(id);
    }

    private CategoryDto saveCategory(Category category, CategoryRequest request, String ignoreId) {
        if (categories.nameTaken(request.name().trim(), ignoreId)) {
            throw ApiException.conflict("Duplicate category", "A category with this name already exists.", "name", "Already exists");
        }
        String slug = Ids.uniqueSlug(request.name(), "category", s -> categories.slugTaken(s, ignoreId));
        category.apply(request, slug);
        return categories.save(category).toDto();
    }

    // ---- Foods ------------------------------------------------------------------------------

    /**
     * Same filtering and sorting as the frontend's applyFoodQuery(). Done in memory: a home kitchen's
     * catalogue is a few dozen dishes, and searching inside ingredient lists stays simple.
     */
    @Transactional(readOnly = true)
    public List<FoodDto> searchFoods(FoodQuery q) {
        String term = q.search() == null ? "" : q.search().trim().toLowerCase(Locale.ROOT);
        Predicate<Food> matches = f ->
                (term.isEmpty() || contains(f.getName(), term) || contains(f.getDescription(), term)
                        || f.getIngredients().stream().anyMatch(i -> contains(i, term)))
                && (q.categoryId() == null || q.categoryId().isBlank() || q.categoryId().equals(f.getCategoryId()))
                && (q.mealType() == null || q.mealType() == MealType.BOTH
                        || f.getMealType() == q.mealType() || f.getMealType() == MealType.BOTH)
                && (q.dietType() == null || f.getDietType() == q.dietType())
                && (q.minPrice() == null || f.getPrice() >= q.minPrice())
                && (q.maxPrice() == null || f.getPrice() <= q.maxPrice())
                && (!q.availableOnly() || f.isAvailable());
        return foods.findAll().stream().filter(matches).sorted(sorter(q.sort())).map(Food::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<FoodDto> foodsByIds(Collection<String> ids) {
        return foods.findAllById(ids).stream().map(Food::toDto).toList();
    }

    @Transactional(readOnly = true)
    public FoodDto foodBySlug(String slug) {
        return foods.findBySlug(slug).map(Food::toDto)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Not found", "We could not find that dish."));
    }

    @Transactional(readOnly = true)
    public boolean allFoodsExist(Collection<String> ids) {
        return ids.isEmpty() || foods.findAllById(ids).size() == ids.stream().distinct().count();
    }

    public FoodDto createFood(FoodRequest request) {
        requireCategory(request.categoryId());
        Food food = new Food(Ids.newId("f-"), clock.instant());
        food.apply(request, Ids.uniqueSlug(request.name(), "dish", s -> foods.slugTaken(s, null)), clock.instant());
        return foods.save(food).toDto();
    }

    public FoodDto updateFood(String id, FoodRequest request) {
        Food food = findFood(id);
        requireCategory(request.categoryId());
        // Keep the slug (and so the public URL) unless the dish is renamed.
        String slug = food.getName().equals(request.name().trim())
                ? food.getSlug()
                : Ids.uniqueSlug(request.name(), "dish", s -> foods.slugTaken(s, id));
        food.apply(request, slug, clock.instant());
        return food.toDto();
    }

    public FoodDto setAvailability(String id, boolean available) {
        Food food = findFood(id);
        food.setAvailable(available, clock.instant());
        return food.toDto();
    }

    public void deleteFood(String id) {
        foods.delete(findFood(id));
    }

    private Food findFood(String id) {
        return foods.findById(id).orElseThrow(() -> ApiException.notFound("Food"));
    }

    private void requireCategory(String categoryId) {
        if (!categories.existsById(categoryId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Validation failed", "Unknown category.",
                    java.util.Map.of("categoryId", "Unknown category"));
        }
    }

    private static boolean contains(String text, String term) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(term);
    }

    private static Comparator<Food> sorter(String sort) {
        return switch (sort == null ? "popularity" : sort) {
            case "price-asc" -> Comparator.comparingInt(Food::getPrice);
            case "price-desc" -> Comparator.comparingInt(Food::getPrice).reversed();
            case "name" -> Comparator.comparing(Food::getName, String.CASE_INSENSITIVE_ORDER);
            case "popularity" -> Comparator.comparingInt(Food::getPopularity).reversed();
            default -> throw ApiException.badRequest("Invalid sort", "sort must be popularity, price-asc, price-desc or name.");
        };
    }
}

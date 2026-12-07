package com.momcravings.api.catalog;

import java.util.List;

import com.momcravings.api.catalog.CatalogDtos.AvailabilityRequest;
import com.momcravings.api.catalog.CatalogDtos.CategoryDto;
import com.momcravings.api.catalog.CatalogDtos.CategoryRequest;
import com.momcravings.api.catalog.CatalogDtos.DietType;
import com.momcravings.api.catalog.CatalogDtos.FoodDto;
import com.momcravings.api.catalog.CatalogDtos.FoodRequest;
import com.momcravings.api.catalog.CatalogDtos.MealType;
import com.momcravings.api.catalog.CatalogService.FoodQuery;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CatalogController {

    private final CatalogService catalog;

    public CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/categories")
    public List<CategoryDto> categories() {
        return catalog.listCategories();
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryDto createCategory(@Valid @RequestBody CategoryRequest request) {
        return catalog.createCategory(request);
    }

    @PutMapping("/categories/{id}")
    public CategoryDto updateCategory(@PathVariable String id, @Valid @RequestBody CategoryRequest request) {
        return catalog.updateCategory(id, request);
    }

    @DeleteMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@PathVariable String id) {
        catalog.deleteCategory(id);
    }

    /** With ?ids=a&ids=b returns just those dishes; otherwise filters like the frontend FoodQuery. */
    @GetMapping("/foods")
    public List<FoodDto> foods(@RequestParam(required = false) List<String> ids,
                               @RequestParam(required = false) String search,
                               @RequestParam(required = false) String categoryId,
                               @RequestParam(required = false) MealType mealType,
                               @RequestParam(required = false) DietType dietType,
                               @RequestParam(required = false) Integer minPrice,
                               @RequestParam(required = false) Integer maxPrice,
                               @RequestParam(defaultValue = "false") boolean availableOnly,
                               @RequestParam(required = false) String sort) {
        if (ids != null) {
            return catalog.foodsByIds(ids);
        }
        return catalog.searchFoods(new FoodQuery(search, categoryId, mealType, dietType, minPrice, maxPrice, availableOnly, sort));
    }

    @GetMapping("/foods/slug/{slug}")
    public FoodDto foodBySlug(@PathVariable String slug) {
        return catalog.foodBySlug(slug);
    }

    @PostMapping("/foods")
    @ResponseStatus(HttpStatus.CREATED)
    public FoodDto createFood(@Valid @RequestBody FoodRequest request) {
        return catalog.createFood(request);
    }

    @PutMapping("/foods/{id}")
    public FoodDto updateFood(@PathVariable String id, @Valid @RequestBody FoodRequest request) {
        return catalog.updateFood(id, request);
    }

    @PatchMapping("/foods/{id}/availability")
    public FoodDto setAvailability(@PathVariable String id, @Valid @RequestBody AvailabilityRequest request) {
        return catalog.setAvailability(id, request.available());
    }

    @DeleteMapping("/foods/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteFood(@PathVariable String id) {
        catalog.deleteFood(id);
    }
}

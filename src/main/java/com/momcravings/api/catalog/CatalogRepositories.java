package com.momcravings.api.catalog;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface CategoryRepository extends JpaRepository<Category, String> {

    List<Category> findAllByOrderBySortOrderAscNameAsc();

    @Query("select count(c) > 0 from Category c where lower(c.name) = lower(?1) and (?2 is null or c.id <> ?2)")
    boolean nameTaken(String name, String ignoreId);

    @Query("select count(c) > 0 from Category c where c.slug = ?1 and (?2 is null or c.id <> ?2)")
    boolean slugTaken(String slug, String ignoreId);
}

interface FoodRepository extends JpaRepository<Food, String> {

    Optional<Food> findBySlug(String slug);

    long countByCategoryId(String categoryId);

    @Query("select count(f) > 0 from Food f where f.slug = ?1 and (?2 is null or f.id <> ?2)")
    boolean slugTaken(String slug, String ignoreId);
}

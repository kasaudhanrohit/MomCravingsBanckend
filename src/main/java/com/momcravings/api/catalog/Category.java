package com.momcravings.api.catalog;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "categories")
public class Category {

    @Id
    private String id;
    private String name;
    private String slug;
    private String description;
    private String imageUrl;
    private boolean active;
    private int sortOrder;

    protected Category() {}

    public Category(String id) {
        this.id = id;
    }

    public String getId() { return id; }

    public void apply(CatalogDtos.CategoryRequest r, String slug) {
        this.name = r.name().trim();
        this.slug = slug;
        this.description = r.description() == null ? "" : r.description().trim();
        this.imageUrl = r.imageUrl() == null ? "" : r.imageUrl().trim();
        this.active = r.active();
        this.sortOrder = r.sortOrder();
    }

    public CatalogDtos.CategoryDto toDto() {
        return new CatalogDtos.CategoryDto(id, name, slug, description, imageUrl, active, sortOrder);
    }
}

package com.personal.personalfinance.controller;

import com.personal.personalfinance.dto.CategoryDTO;
import com.personal.personalfinance.entity.SpendCategory;
import com.personal.personalfinance.service.CategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
public class CategoryController {
    
    
    private final CategoryService categoryService;
    
    /**
     * Get all active categories
     */
    @GetMapping
    public ResponseEntity<List<CategoryDTO>> getAllCategories() {
        try {
            List<CategoryDTO> categories = categoryService.getAllActiveCategories();
            System.out.println("Retrieved " + categories.size() + " active categories");
            return ResponseEntity.ok(categories);
        } catch (Exception e) {
            System.out.println("Error fetching categories: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get all categories including inactive ones
     */
    @GetMapping("/all")
    public ResponseEntity<List<CategoryDTO>> getAllCategoriesWithStatus() {
        try {
            List<CategoryDTO> categories = categoryService.getAllCategoriesWithStatus();
            System.out.println("Retrieved " + categories.size() + " categories (active and inactive)");
            return ResponseEntity.ok(categories);
        } catch (Exception e) {
            System.out.println("Error fetching all categories: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    /**
     * Get category by ID
     */
    @GetMapping("/{id}")
    public ResponseEntity<SpendCategory> getCategoryById(@PathVariable Long id) {
        try {
            return categoryService.getCategoryById(id)
                    .map(ResponseEntity::ok)
                    .orElse(ResponseEntity.notFound().build());
        } catch (Exception e) {
            System.out.println("Error fetching category with ID: " + id + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    /**
     * Create new category
     */
    @PostMapping
    public ResponseEntity<?> createCategory(@RequestBody CreateCategoryRequest request) {
        try {
            // Validate request
            if (request.getName() == null || request.getName().trim().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Category name is required"));
            }
            
            if (request.getIcon() == null || request.getIcon().trim().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Category icon is required"));
            }
            
            if (request.getColor() == null || !request.getColor().matches("^#[0-9A-Fa-f]{6}$")) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Valid hex color code is required (e.g., #FF6B6B)"));
            }
            
            SpendCategory category = categoryService.createCategory(
                    request.getName().trim(),
                    request.getIcon().trim(),
                    request.getColor().trim()
            );
            
            return ResponseEntity.status(HttpStatus.CREATED).body(category);
            
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid category creation request: " + e.getMessage());
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error creating category: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to create category"));
        }
    }
    
    /**
     * Update existing category
     */
    @PutMapping("/{id}")
    public ResponseEntity<?> updateCategory(@PathVariable Long id, @RequestBody UpdateCategoryRequest request) {
        try {
            // Validate request
            if (request.getName() == null || request.getName().trim().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Category name is required"));
            }
            
            if (request.getIcon() == null || request.getIcon().trim().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Category icon is required"));
            }
            
            if (request.getColor() == null || !request.getColor().matches("^#[0-9A-Fa-f]{6}$")) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Valid hex color code is required (e.g., #FF6B6B)"));
            }
            
            SpendCategory category = categoryService.updateCategory(
                    id,
                    request.getName().trim(),
                    request.getIcon().trim(),
                    request.getColor().trim()
            );
            
            return ResponseEntity.ok(category);
            
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid category update request for ID " + id + ": " + e.getMessage());
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error updating category with ID: " + id + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to update category"));
        }
    }
    
    /**
     * Delete category (soft delete)
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteCategory(@PathVariable Long id) {
        try {
            categoryService.deleteCategory(id);
            return ResponseEntity.ok(Map.of("message", "Category deleted successfully"));
            
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid category deletion request for ID " + id + ": " + e.getMessage());
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error deleting category with ID: " + id + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to delete category"));
        }
    }
    
    /**
     * Toggle category active status
     */
    @PutMapping("/{id}/toggle-status")
    public ResponseEntity<?> toggleCategoryStatus(@PathVariable Long id) {
        try {
            SpendCategory category = categoryService.toggleCategoryStatus(id);
            return ResponseEntity.ok(Map.of(
                    "message", "Category status updated successfully",
                    "category", category,
                    "isActive", category.getIsActive()
            ));
            
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid category toggle request for ID " + id + ": " + e.getMessage());
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error toggling category status for ID: " + id + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to update category status"));
        }
    }

    /**
     * Initialize default categories (for testing/admin purposes)
     */
    @PostMapping("/seed")
    public ResponseEntity<?> seedCategories() {
        try {
            categoryService.initializeDefaultCategories();
            List<CategoryDTO> categories = categoryService.getAllActiveCategories();
            return ResponseEntity.ok(Map.of(
                    "message", "Categories initialized successfully",
                    "count", categories.size(),
                    "categories", categories
            ));
        } catch (Exception e) {
            System.out.println("Error seeding categories: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to seed categories"));
        }
    }
    
    // Request DTOs
    public static class CreateCategoryRequest {
        private String name;
        private String icon;
        private String color;
        
        // Getters and Setters
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getIcon() { return icon; }
        public void setIcon(String icon) { this.icon = icon; }
        public String getColor() { return color; }
        public void setColor(String color) { this.color = color; }
    }
    
    public static class UpdateCategoryRequest {
        private String name;
        private String icon;
        private String color;
        
        // Getters and Setters
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getIcon() { return icon; }
        public void setIcon(String icon) { this.icon = icon; }
        public String getColor() { return color; }
        public void setColor(String color) { this.color = color; }
    }
}
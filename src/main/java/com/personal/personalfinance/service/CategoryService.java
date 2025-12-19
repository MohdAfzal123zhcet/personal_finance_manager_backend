package com.personal.personalfinance.service;

import com.personal.personalfinance.dto.CategoryDTO;
import com.personal.personalfinance.entity.SpendCategory;
import com.personal.personalfinance.entity.User;
import com.personal.personalfinance.repository.CategoryRepository;
import com.personal.personalfinance.service.UserService;
import com.personal.personalfinance.util.AuthUtils;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class CategoryService {
    
    
    private final CategoryRepository categoryRepository;
    
    @Autowired
    private AuthUtils authUtils;
    
    @Autowired
    @Lazy
    private UserService userService;
    
    /**
     * Initialize default categories if none exist
     * DISABLED: Categories are now user-specific and created when users register
     */
    // @PostConstruct
    // @Transactional
    public void initializeDefaultCategories() {
        if (categoryRepository.countByIsActiveTrue() == 0) {
            System.out.println("No categories found. Initializing default spend categories...");
            // createDefaultCategories(); // Disabled - categories need user_id
        }
    }
    
    /**
     * Get all active categories for current user
     */
    public List<CategoryDTO> getAllActiveCategories() {
        Long userId = authUtils.getCurrentUserId();
        List<SpendCategory> categories;
        if (userId != null) {
            categories = categoryRepository.findByUserIdAndIsActiveTrueOrderByDisplayOrderAsc(userId);
        } else {
            categories = categoryRepository.findByIsActiveTrueOrderByDisplayOrderAsc();
        }
        
        // Convert to DTOs to avoid circular reference issues
        return categories.stream()
                .map(this::convertToDTO)
                .toList();
    }
    
    /**
     * Get all categories (both active and inactive) for current user
     */
    public List<CategoryDTO> getAllCategoriesWithStatus() {
        Long userId = authUtils.getCurrentUserId();
        List<SpendCategory> categories;
        if (userId != null) {
            categories = categoryRepository.findByUserIdOrderByDisplayOrderAsc(userId);
        } else {
            categories = categoryRepository.findAllByOrderByDisplayOrderAsc();
        }
        
        // Convert to DTOs to avoid circular reference issues
        return categories.stream()
                .map(this::convertToDTO)
                .toList();
    }
    
    /**
     * Convert SpendCategory entity to CategoryDTO
     */
    private CategoryDTO convertToDTO(SpendCategory category) {
        return new CategoryDTO(
                category.getId(),
                category.getName(),
                category.getIcon(),
                category.getColor(),
                category.getIsActive(),
                category.getDisplayOrder(),
                category.getCreatedAt(),
                category.getUpdatedAt()
        );
    }
    
    /**
     * Get category by ID for current user
     */
    public Optional<SpendCategory> getCategoryById(Long id) {
        Long userId = authUtils.getCurrentUserId();
        Optional<SpendCategory> category = categoryRepository.findById(id).filter(SpendCategory::getIsActive);
        
        // Ensure user can only access their own categories
        if (userId != null && category.isPresent()) {
            if (!category.get().getUser().getId().equals(userId)) {
                return Optional.empty();
            }
        }
        
        return category;
    }
    
    /**
     * Create new category for current user
     */
    @Transactional
    public SpendCategory createCategory(String name, String icon, String color) {
        // Validate input
        validateCategoryData(name, icon, color);
        
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            throw new IllegalArgumentException("User must be authenticated to create a category");
        }
        
        User user = userService.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        
        // Check for duplicate name for this user
        if (categoryRepository.existsByUserIdAndNameIgnoreCase(userId, name)) {
            throw new IllegalArgumentException("Category with name '" + name + "' already exists for this user");
        }
        
        // Get next display order for this user
        Integer maxOrder = categoryRepository.findMaxDisplayOrderByUserId(userId);
        int nextOrder = (maxOrder != null) ? maxOrder + 1 : 1;
        
        SpendCategory category = new SpendCategory(name, icon, color, nextOrder);
        category.setUser(user);
        
        System.out.println("Creating new spend category: " + name + " for user: " + user.getEmail());
        return categoryRepository.save(category);
    }
    
    /**
     * Update existing category for current user
     */
    @Transactional
    public SpendCategory updateCategory(Long id, String name, String icon, String color) {
        // Validate input
        validateCategoryData(name, icon, color);
        
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            throw new IllegalArgumentException("User must be authenticated to update a category");
        }
        
        SpendCategory category = categoryRepository.findById(id)
                .filter(SpendCategory::getIsActive)
                .orElseThrow(() -> new IllegalArgumentException("Category not found with id: " + id));
        
        // Ensure user can only update their own categories
        if (!category.getUser().getId().equals(userId)) {
            throw new IllegalArgumentException("You can only update your own categories");
        }
        
        // Check for duplicate name (excluding current category) for this user
        if (categoryRepository.existsByUserIdAndNameIgnoreCaseAndIdNot(userId, name, id)) {
            throw new IllegalArgumentException("Category with name '" + name + "' already exists for this user");
        }
        
        category.setName(name);
        category.setIcon(icon);
        category.setColor(color);
        
        System.out.println("Updating spend category: " + name + " (ID: " + id + ") for user: " + userId);
        return categoryRepository.save(category);
    }
    
    /**
     * Toggle category active status
     */
    @Transactional
    public SpendCategory toggleCategoryStatus(Long id) {
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            throw new IllegalArgumentException("User must be authenticated to toggle category status");
        }
        
        SpendCategory category = categoryRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Category not found with id: " + id));
        
        // Ensure user can only toggle their own categories
        if (!category.getUser().getId().equals(userId)) {
            throw new IllegalArgumentException("You can only toggle status of your own categories");
        }
        
        // Toggle the status
        boolean newStatus = !category.getIsActive();
        category.setIsActive(newStatus);
        
        SpendCategory savedCategory = categoryRepository.save(category);
        
        String action = newStatus ? "activated" : "deactivated";
        System.out.println((action.substring(0, 1).toUpperCase() + action.substring(1)) + " spend category: " + category.getName() + " (ID: " + id + ") for user: " + userId);
        
        return savedCategory;
    }

    /**
     * Soft delete category
     */
    @Transactional
    public void deleteCategory(Long id) {
        SpendCategory category = categoryRepository.findById(id)
                .filter(SpendCategory::getIsActive)
                .orElseThrow(() -> new IllegalArgumentException("Category not found with id: " + id));
        
        category.setIsActive(false);
        categoryRepository.save(category);
        
        System.out.println("Soft deleted spend category: " + category.getName() + " (ID: " + id + ")");
    }
    
    /**
     * Find category by name for transaction mapping
     */
    public Optional<SpendCategory> findCategoryByName(String name) {
        return categoryRepository.findByNameIgnoreCase(name);
    }
    
    /**
     * Create default categories for a specific user
     */
    @Transactional
    public void createDefaultCategoriesForUser(User user) {
        List<SpendCategory> defaultCategories = List.of(
                createUserCategory(user, "UPI", "💳", "#FF6B6B", 1),
                createUserCategory(user, "ATM", "💰", "#4ECDC4", 2),
                createUserCategory(user, "Transfer", "↔️", "#45B7D1", 3),
                createUserCategory(user, "Online", "🛒", "#FFA07A", 4),
                createUserCategory(user, "EMI", "🏠", "#98D8C8", 5),
                createUserCategory(user, "Charges", "📄", "#F7DC6F", 6),
                createUserCategory(user, "Grocery", "🛍️", "#9B5596", 7)
        );
        
        categoryRepository.saveAll(defaultCategories);
        System.out.println("Created " + defaultCategories.size() + " default spend categories for user: " + user.getEmail());
    }
    
    /**
     * Helper method to create a category for a specific user
     */
    private SpendCategory createUserCategory(User user, String name, String icon, String color, int displayOrder) {
        SpendCategory category = new SpendCategory(name, icon, color, displayOrder);
        category.setUser(user);
        return category;
    }
    
    /**
     * Create default categories based on the image requirements (LEGACY - NOT USED)
     */
    private void createDefaultCategories() {
        List<SpendCategory> defaultCategories = List.of(
                new SpendCategory("UPI", "💳", "#FF6B6B", 1),
                new SpendCategory("ATM", "💰", "#4ECDC4", 2),
                new SpendCategory("Transfer", "↔️", "#45B7D1", 3),
                new SpendCategory("Online", "🛒", "#FFA07A", 4),
                new SpendCategory("EMI", "🏠", "#98D8C8", 5),
                new SpendCategory("Charges", "📄", "#F7DC6F", 6),
                new SpendCategory("Grocery", "🛍️", "#9B5596", 7)
        );
        
        categoryRepository.saveAll(defaultCategories);
        System.out.println("Created " + defaultCategories.size() + " default spend categories");
    }
    
    /**
     * Validate category data
     */
    private void validateCategoryData(String name, String icon, String color) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Category name cannot be empty");
        }
        
        if (name.trim().length() > 50) {
            throw new IllegalArgumentException("Category name cannot exceed 50 characters");
        }
        
        if (icon == null || icon.trim().isEmpty()) {
            throw new IllegalArgumentException("Category icon cannot be empty");
        }
        
        if (icon.trim().length() > 10) {
            throw new IllegalArgumentException("Category icon cannot exceed 10 characters");
        }
        
        if (color == null || !color.matches("^#[0-9A-Fa-f]{6}$")) {
            throw new IllegalArgumentException("Category color must be a valid hex code (e.g., #FF6B6B)");
        }
    }
}
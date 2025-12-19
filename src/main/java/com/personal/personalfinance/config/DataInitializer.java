package com.personal.personalfinance.config;

import com.personal.personalfinance.entity.SpendCategory;
import com.personal.personalfinance.entity.User;
import com.personal.personalfinance.repository.CategoryRepository;
import com.personal.personalfinance.service.UserService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
@RequiredArgsConstructor
public class DataInitializer {
    
    
    private final UserService userService;
    private final CategoryRepository categoryRepository;
    
    @PostConstruct
    @Transactional
    public void initializeData() {
       // createDefaultUser();
       // createDefaultCategoriesForDefaultUser();
    }
    
    private void createDefaultUser() {
        String defaultEmail = "mohd.qadri@spicejet.com";
        
        if (!userService.existsByEmail(defaultEmail)) {
            System.out.println("Creating default user: " + defaultEmail);
            User defaultUser = userService.createUser(
                    defaultEmail,
                    "System123#",
                    "Mohd",
                    "Qadri"
            );
            System.out.println("Default user created successfully with ID: " + defaultUser.getId());
        } else {
            System.out.println("Default user already exists: " + defaultEmail);
        }
    }
    
    private void createDefaultCategoriesForDefaultUser() {
        String defaultEmail = "mohd.qadri@spicejet.com";
        User defaultUser = userService.findByEmail(defaultEmail).orElse(null);
        
        if (defaultUser != null && categoryRepository.countByUserIdAndIsActiveTrue(defaultUser.getId()) == 0) {
            System.out.println("Creating default categories for user: " + defaultEmail);
            
            List<SpendCategory> defaultCategories = List.of(
                    createCategoryForUser("UPI", "💳", "#FF6B6B", 1, defaultUser),
                    createCategoryForUser("ATM", "💰", "#4ECDC4", 2, defaultUser),
                    createCategoryForUser("Transfer", "↔️", "#45B7D1", 3, defaultUser),
                    createCategoryForUser("Online", "🛒", "#FFA07A", 4, defaultUser),
                    createCategoryForUser("EMI", "🏠", "#98D8C8", 5, defaultUser),
                    createCategoryForUser("Charges", "📄", "#F7DC6F", 6, defaultUser),
                    createCategoryForUser("Grocery", "🛍️", "#9B5596", 7, defaultUser)
            );
            
            categoryRepository.saveAll(defaultCategories);
            System.out.println("Created " + defaultCategories.size() + " default categories for user: " + defaultEmail);
        }
    }
    
    private SpendCategory createCategoryForUser(String name, String icon, String color, Integer displayOrder, User user) {
        SpendCategory category = new SpendCategory();
        category.setName(name);
        category.setIcon(icon);
        category.setColor(color);
        category.setDisplayOrder(displayOrder);
        category.setIsActive(true);
        category.setUser(user);
        return category;
    }
}
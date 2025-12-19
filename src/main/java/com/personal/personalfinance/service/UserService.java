package com.personal.personalfinance.service;

import com.personal.personalfinance.entity.User;
import com.personal.personalfinance.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class UserService {


    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountService accountService;
    
    
    @Transactional
    public User createUser(String email, String password, String firstName, String lastName) {
        System.out.println("Creating new user with email: " + email);

        if (userRepository.existsByEmail(email)) {
            System.out.println("User registration failed - email already exists: " + email);
            throw new RuntimeException("Email already exists");
        }

        User user = new User(email, password, firstName, lastName);
        User savedUser = userRepository.save(user);
        System.out.println("User created successfully with ID: " + savedUser.getId() + " and email: " + email);

        // Automatically create system cash account for the new user
        try {
            accountService.createSystemCashAccount(savedUser);
            System.out.println("System cash account created for new user: " + email);
        } catch (Exception e) {
            System.err.println("Failed to create system cash account for user: " + email + " - " + e.getMessage());
            // Don't fail user creation if cash account creation fails
        }

        return savedUser;
    }
    
    public Optional<User> findByEmail(String email) {
        System.out.println("==> findByEmail(email=" + email + ") - starting");
        Optional<User> user = userRepository.findByEmailAndIsActiveTrue(email);
        System.out.println("<== findByEmail() - completed, user found: " + user.isPresent());
        return user;
    }
    
    public Optional<User> findById(Long id) {
        System.out.println("==> findById(id=" + id + ") - starting");
        Optional<User> user = userRepository.findById(id);
        System.out.println("<== findById() - completed, user found: " + user.isPresent());
        return user;
    }
    
    public User authenticateUser(String email, String password) {
        System.out.println("==> authenticateUser(email=" + email + ") - starting");
        
        Optional<User> userOpt = findByEmail(email);
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            // Plain text password comparison
            if (password.equals(user.getPassword())) {
                System.out.println("<== authenticateUser() - completed successfully for: " + email);
                return user;
            } else {
                System.out.println("<== authenticateUser() - failed - invalid password for user: " + email);
            }
        } else {
            System.out.println("<== authenticateUser() - failed - user not found: " + email);
        }
        
        throw new RuntimeException("Invalid credentials");
    }
    
    public User saveUser(User user) {
        System.out.println("==> saveUser(userId=" + user.getId() + ") - starting");
        User savedUser = userRepository.save(user);
        System.out.println("<== saveUser() - completed successfully for user ID: " + savedUser.getId());
        return savedUser;
    }
    
    public boolean existsByEmail(String email) {
        System.out.println("==> existsByEmail(email=" + email + ") - starting");
        boolean exists = userRepository.existsByEmail(email);
        System.out.println("<== existsByEmail() - completed, exists: " + exists);
        return exists;
    }
    
    @Transactional
    public void changePassword(Long userId, String currentPassword, String newPassword) {
        System.out.println("==> changePassword(userId=" + userId + ") - starting");
        Optional<User> userOpt = findById(userId);
        if (!userOpt.isPresent()) {
            throw new RuntimeException("User not found");
        }
        
        User user = userOpt.get();
        
        // Verify current password
        if (!currentPassword.equals(user.getPassword())) {
            throw new RuntimeException("Current password is incorrect");
        }
        
        // Validate new password
        if (newPassword == null || newPassword.trim().length() < 6) {
            throw new RuntimeException("New password must be at least 6 characters long");
        }
        
        // Update password
        user.setPassword(newPassword);
        userRepository.save(user);
        System.out.println("<== changePassword() - completed successfully for user ID: " + userId);
    }
}
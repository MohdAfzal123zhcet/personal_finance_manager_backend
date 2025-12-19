package com.personal.personalfinance.controller;

import com.personal.personalfinance.dto.LoginRequest;
import com.personal.personalfinance.dto.LoginResponse;
import com.personal.personalfinance.dto.RegisterRequest;
import com.personal.personalfinance.dto.ChangePasswordRequest;
import com.personal.personalfinance.entity.User;
import com.personal.personalfinance.service.UserService;
import com.personal.personalfinance.util.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    
    
    @Autowired
    private UserService userService;
    
    @Autowired
    private JwtUtil jwtUtil;
    
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest loginRequest) {
        System.out.println("==> login(email=" + loginRequest.getEmail() + ") - starting");
        
        try {
            User user = userService.authenticateUser(loginRequest.getEmail(), loginRequest.getPassword());
            String token = jwtUtil.generateToken(user.getEmail(), user.getId());
            
            LoginResponse response = new LoginResponse(
                token,
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getId()
            );
            
            System.out.println("<== login() - completed successfully for user: " + loginRequest.getEmail() + " (ID: " + user.getId() + ")");
            return ResponseEntity.ok(response);
        } catch (RuntimeException e) {
            System.out.println("<== login() - failed for email: " + loginRequest.getEmail() + " - " + e.getMessage());
            return ResponseEntity.badRequest().body("Invalid credentials");
        }
    }
    
    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody RegisterRequest registerRequest) {
        System.out.println("==> register(email=" + registerRequest.getEmail() + ") - starting");
        try {
            User user = userService.createUser(
                registerRequest.getEmail(),
                registerRequest.getPassword(),
                registerRequest.getFirstName(),
                registerRequest.getLastName()
            );
            
            String token = jwtUtil.generateToken(user.getEmail(), user.getId());
            
            LoginResponse response = new LoginResponse(
                token,
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getId()
            );
            
            System.out.println("<== register() - completed successfully for user: " + user.getEmail());
            return ResponseEntity.ok(response);
        } catch (RuntimeException e) {
            System.out.println("<== register() - failed for email: " + registerRequest.getEmail() + " - " + e.getMessage());
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
    
    @GetMapping("/me")
    public ResponseEntity<?> getCurrentUser(@RequestHeader("Authorization") String token) {
        System.out.println("==> getCurrentUser() - starting");
        try {
            String jwtToken = token.substring(7); // Remove "Bearer " prefix
            String email = jwtUtil.getUsernameFromToken(jwtToken);
            Long userId = jwtUtil.getUserIdFromToken(jwtToken);
            
            User user = userService.findById(userId).orElse(null);
            if (user == null) {
                System.out.println("<== getCurrentUser() - user not found for ID: " + userId);
                return ResponseEntity.badRequest().body("User not found");
            }
            
            LoginResponse response = new LoginResponse(
                null, // Don't send token back
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getId()
            );
            
            System.out.println("<== getCurrentUser() - completed successfully for user: " + user.getEmail());
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            System.out.println("<== getCurrentUser() - failed with invalid token: " + e.getMessage());
            return ResponseEntity.badRequest().body("Invalid token");
        }
    }
    
    @PutMapping("/change-password")
    public ResponseEntity<?> changePassword(@RequestHeader("Authorization") String token, 
                                          @RequestBody ChangePasswordRequest request) {
        System.out.println("==> changePassword() - starting");
        try {
            String jwtToken = token.substring(7); // Remove "Bearer " prefix
            Long userId = jwtUtil.getUserIdFromToken(jwtToken);
            
            userService.changePassword(userId, request.getCurrentPassword(), request.getNewPassword());
            
            System.out.println("<== changePassword() - completed successfully for user ID: " + userId);
            return ResponseEntity.ok().body("Password changed successfully");
        } catch (RuntimeException e) {
            System.out.println("<== changePassword() - failed: " + e.getMessage());
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            System.out.println("<== changePassword() - failed with invalid token: " + e.getMessage());
            return ResponseEntity.badRequest().body("Invalid token");
        }
    }
}
package com.personal.personalfinance.controller;

import com.personal.personalfinance.dto.AccountDTO;
import com.personal.personalfinance.entity.Account;
import com.personal.personalfinance.entity.AccountType;
import com.personal.personalfinance.service.AccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.annotation.RequestMethod;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/accounts")
@RequiredArgsConstructor
public class AccountController {
    
    
    private final AccountService accountService;
    
    @GetMapping
    public ResponseEntity<List<AccountDTO>> getAllAccounts() {
        try {
            List<AccountDTO> accounts = accountService.getAllActiveAccounts();
            return ResponseEntity.ok(accounts);
        } catch (Exception e) {
            System.out.println("Error fetching accounts: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    @GetMapping("/{id}")
    public ResponseEntity<AccountDTO> getAccountById(@PathVariable Long id) {
        try {
            return accountService.getAccountDTOById(id)
                    .map(account -> ResponseEntity.ok(account))
                    .orElse(ResponseEntity.notFound().build());
        } catch (Exception e) {
            System.out.println("Error fetching account with id: " + id + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    @GetMapping("/type/{type}")
    public ResponseEntity<List<AccountDTO>> getAccountsByType(@PathVariable AccountType type) {
        try {
            List<AccountDTO> accounts = accountService.getAccountsDTOByType(type);
            return ResponseEntity.ok(accounts);
        } catch (Exception e) {
            System.out.println("Error fetching accounts by type: " + type + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    @PostMapping
    public ResponseEntity<?> createAccount(@RequestBody Account account) {
        try {
            AccountDTO createdAccount = accountService.createAccountDTO(account);
            return ResponseEntity.status(HttpStatus.CREATED).body(createdAccount);
        } catch (IllegalArgumentException e) {
            System.out.println("Validation error creating account: " + e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error creating account: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to create account"));
        }
    }
    
    @PutMapping("/{id}")
    public ResponseEntity<?> updateAccount(@PathVariable Long id, @RequestBody Account accountDetails) {
        try {
            AccountDTO updatedAccount = accountService.updateAccountDTO(id, accountDetails);
            return ResponseEntity.ok(updatedAccount);
        } catch (IllegalArgumentException e) {
            System.out.println("Validation error updating account " + id + ": " + e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.out.println("Error updating account with id: " + id + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to update account"));
        }
    }
    
    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteAccount(@PathVariable Long id) {
        try {
            accountService.deleteAccount(id);
            return ResponseEntity.ok(Map.of("message", "Account deleted successfully"));
        } catch (IllegalArgumentException e) {
            System.out.println("Account not found for deletion: " + id);
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            System.out.println("Error deleting account with id: " + id + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to delete account"));
        }
    }
    
    @GetMapping("/{id}/balance")
    public ResponseEntity<Map<String, Object>> getAccountBalance(@PathVariable Long id) {
        try {
            BigDecimal balance = accountService.getAccountBalance(id);
            Map<String, Object> response = new HashMap<>();
            response.put("accountId", id);
            response.put("balance", balance);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            System.out.println("Error fetching balance for account: " + id + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getAccountStats() {
        try {
            Map<String, Object> stats = new HashMap<>();
            stats.put("totalAccounts", accountService.getActiveAccountCount());
            
            // Get counts by type
            for (AccountType type : AccountType.values()) {
                List<Account> accountsByType = accountService.getAccountsByType(type);
                stats.put(type.name().toLowerCase() + "Count", accountsByType.size());
            }
            
            return ResponseEntity.ok(stats);
        } catch (Exception e) {
            System.out.println("Error fetching account statistics: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    @GetMapping("/search")
    public ResponseEntity<Account> findByAccountNumber(@RequestParam String accountNumber) {
        try {
            return accountService.findByAccountNumber(accountNumber)
                    .map(account -> ResponseEntity.ok(account))
                    .orElse(ResponseEntity.notFound().build());
        } catch (Exception e) {
            System.out.println("Error searching for account by number: " + accountNumber + ": " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
}
package com.personal.personalfinance.service;

import com.personal.personalfinance.dto.AccountDTO;
import com.personal.personalfinance.entity.Account;
import com.personal.personalfinance.entity.AccountType;
import com.personal.personalfinance.entity.User;
import com.personal.personalfinance.repository.AccountRepository;
import com.personal.personalfinance.repository.TransactionRepository;
import com.personal.personalfinance.repository.UserRepository;
import com.personal.personalfinance.util.AuthUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional
public class AccountService {
    
    
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final UserRepository userRepository;
    private final AuthUtils authUtils;
    
    public List<AccountDTO> getAllActiveAccounts() {
        Long userId = authUtils.getCurrentUserId();
        System.out.println("🔍 [AccountService] Fetching accounts for user ID: " + userId);
        
        List<Account> accounts;
        if (userId != null) {
            accounts = accountRepository.findByUserIdAndIsActiveTrueOrderByCreatedAtDesc(userId);
        } else {
            accounts = accountRepository.findActiveAccountsOrderByCreatedDateDesc();
        }
        
        System.out.println("🔍 [AccountService] Found " + accounts.size() + " accounts from database");
        
        // Log account details for debugging
        for (int i = 0; i < accounts.size(); i++) {
            Account account = accounts.get(i);
            System.out.println("🔍 [AccountService] Account[" + i + "]: ID=" + account.getId() + ", Name='" + account.getName() + "', Bank='" + account.getBankName() + "', Number='" + account.getAccountNumber() + "'");
        }
        
        // Convert to DTOs to avoid circular reference issues
        List<AccountDTO> dtos = accounts.stream()
                .map(this::convertToDTO)
                .toList();
                
        System.out.println("🔍 [AccountService] Converted to " + dtos.size() + " DTOs");
        
        // Log DTO details for debugging
        for (int i = 0; i < dtos.size(); i++) {
            AccountDTO dto = dtos.get(i);
            System.out.println("🔍 [AccountService] DTO[" + i + "]: ID=" + dto.getId() + ", Name='" + dto.getName() + "', Bank='" + dto.getBankName() + "', Number='" + dto.getAccountNumber() + "'");
        }
        
        return dtos;
    }
    
    /**
     * Convert Account entity to AccountDTO
     */
    private AccountDTO convertToDTO(Account account) {
        // Use the account's own lastTransactionDate field which is updated during Excel uploads
        var latestTransactionDate = account.getLastTransactionDate();

        return new AccountDTO(
                account.getId(),
                account.getName(),
                account.getType(),
                account.getAccountNumber(),
                account.getBankName(),
                account.getInitialBalance(),
                account.getCurrency(),
                account.getIsActive(),
                account.getIsSystemAccount(),
                account.getDescription(),
                account.getCreatedAt(),
                account.getUpdatedAt(),
                latestTransactionDate,
                account.getInitialBalance() // Using initial balance instead of calculated balance to avoid circular reference
        );
    }
    
    public Optional<AccountDTO> getAccountDTOById(Long id) {
        Long userId = authUtils.getCurrentUserId();
        Optional<Account> account = accountRepository.findById(id).filter(Account::getIsActive);
        
        // Ensure user can only access their own accounts
        if (userId != null && account.isPresent()) {
            if (!account.get().getUser().getId().equals(userId)) {
                return Optional.empty();
            }
        }
        
        return account.map(this::convertToDTO);
    }
    
    public Optional<Account> getAccountById(Long id) {
        Long userId = authUtils.getCurrentUserId();
        System.out.println("🔍 [ACCOUNT SERVICE] Looking up account ID: " + id + " for user: " + userId);
        
        Optional<Account> account = accountRepository.findById(id);
        
        if (account.isEmpty()) {
            System.out.println("❌ [ACCOUNT SERVICE] Account with ID " + id + " does not exist in database");
            return Optional.empty();
        }
        
        Account foundAccount = account.get();
        System.out.println("🔍 [ACCOUNT SERVICE] Found account: ID=" + foundAccount.getId() + 
            ", Name=" + foundAccount.getName() + 
            ", Owner=" + foundAccount.getUser().getId() + 
            ", IsActive=" + foundAccount.getIsActive());
        
        // Check if account is active
        if (!foundAccount.getIsActive()) {
            System.out.println("❌ [ACCOUNT SERVICE] Account ID " + id + " exists but is inactive");
            return Optional.empty();
        }
        
        // Ensure user can only access their own accounts
        if (userId != null && !foundAccount.getUser().getId().equals(userId)) {
            System.out.println("❌ [ACCOUNT SERVICE] Account ID " + id + " belongs to user " + 
                foundAccount.getUser().getId() + " but current user is " + userId);
            return Optional.empty();
        }
        
        System.out.println("✅ [ACCOUNT SERVICE] Account validation successful for ID: " + id);
        return account;
    }
    
    public List<AccountDTO> getAccountsDTOByType(AccountType type) {
        Long userId = authUtils.getCurrentUserId();
        List<Account> accounts;
        if (userId != null) {
            accounts = accountRepository.findByUserIdAndTypeAndIsActiveTrue(userId, type);
        } else {
            accounts = accountRepository.findByTypeAndIsActiveTrue(type);
        }
        return accounts.stream()
                .map(this::convertToDTO)
                .toList();
    }
    
    public List<Account> getAccountsByType(AccountType type) {
        Long userId = authUtils.getCurrentUserId();
        if (userId != null) {
            return accountRepository.findByUserIdAndTypeAndIsActiveTrue(userId, type);
        }
        return accountRepository.findByTypeAndIsActiveTrue(type);
    }
    
    public Account createAccount(Account account) {
        // Validate account data
        validateAccount(account);
        
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            throw new IllegalArgumentException("User must be authenticated to create an account");
        }
        
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        
        // Check for duplicate account number for this user
        if (account.getAccountNumber() != null && 
            accountRepository.findByUserIdAndAccountNumberAndIsActiveTrue(userId, account.getAccountNumber()).isPresent()) {
            throw new IllegalArgumentException("Account with this account number already exists for this user");
        }
        
        // Set user
        account.setUser(user);
        
        // Set default values
        if (account.getIsActive() == null) {
            account.setIsActive(true);
        }
        if (account.getCurrency() == null) {
            account.setCurrency("INR");
        }
        if (account.getInitialBalance() == null) {
            account.setInitialBalance(BigDecimal.ZERO);
        }
        
        System.out.println("Creating new account: " + account.getName() + " of type " + account.getType() + " for user: " + user.getEmail());
        Account savedAccount = accountRepository.save(account);
        return savedAccount;
    }
    
    public AccountDTO createAccountDTO(Account account) {
        Account savedAccount = createAccount(account);
        return convertToDTO(savedAccount);
    }
    
    public Account updateAccount(Long id, Account accountDetails) {
        return accountRepository.findById(id)
                .filter(Account::getIsActive)
                .map(existingAccount -> {
                    // Update fields
                    existingAccount.setName(accountDetails.getName());
                    existingAccount.setType(accountDetails.getType());
                    existingAccount.setAccountNumber(accountDetails.getAccountNumber());
                    existingAccount.setBankName(accountDetails.getBankName());
                    existingAccount.setInitialBalance(accountDetails.getInitialBalance());
                    existingAccount.setCurrency(accountDetails.getCurrency());
                    existingAccount.setDescription(accountDetails.getDescription());
                    existingAccount.setUpdatedAt(LocalDateTime.now());
                    
                    System.out.println("Updating account: " + existingAccount.getName());
                    return accountRepository.save(existingAccount);
                })
                .orElseThrow(() -> new IllegalArgumentException("Account not found with id: " + id));
    }
    
    public AccountDTO updateAccountDTO(Long id, Account accountDetails) {
        Account updatedAccount = updateAccount(id, accountDetails);
        return convertToDTO(updatedAccount);
    }
    
    public void deleteAccount(Long id) {
        accountRepository.findById(id)
                .filter(Account::getIsActive)
                .map(account -> {
                    // Check if this is a system account
                    if (Boolean.TRUE.equals(account.getIsSystemAccount())) {
                        throw new IllegalArgumentException("Cannot delete system account: " + account.getName());
                    }

                    // Soft delete
                    account.setIsActive(false);
                    account.setUpdatedAt(LocalDateTime.now());

                    System.out.println("Soft deleting account: " + account.getName());
                    return accountRepository.save(account);
                })
                .orElseThrow(() -> new IllegalArgumentException("Account not found with id: " + id));
    }
    
    public long getActiveAccountCount() {
        return accountRepository.countActiveAccounts();
    }
    
    public Optional<Account> findByAccountNumber(String accountNumber) {
        return accountRepository.findByAccountNumberAndIsActiveTrue(accountNumber);
    }
    
    public BigDecimal getAccountBalance(Long accountId) {
        return accountRepository.findById(accountId)
                .filter(Account::getIsActive)
                .map(Account::getCurrentBalance)
                .orElse(BigDecimal.ZERO);
    }

    /**
     * Creates a system cash account for the given user during registration.
     * This is called automatically when a user registers.
     * This method doesn't depend on UserService to avoid circular dependency.
     */
    public Account createSystemCashAccount(User user) {
        System.out.println("Creating system cash account for user: " + user.getEmail());

        Account cashAccount = new Account();
        cashAccount.setName("CASH");
        cashAccount.setType(AccountType.CASH);
        cashAccount.setAccountNumber("CASH");
        cashAccount.setBankName("CASH");
        cashAccount.setInitialBalance(BigDecimal.ZERO);
        cashAccount.setCurrency("INR");
        cashAccount.setIsActive(true);
        cashAccount.setIsSystemAccount(true);  // Mark as system account
        cashAccount.setDescription("System cash account for manual transactions");
        cashAccount.setUser(user);

        Account savedAccount = accountRepository.save(cashAccount);
        System.out.println("System cash account created with ID: " + savedAccount.getId() + " for user: " + user.getEmail());
        return savedAccount;
    }

    /**
     * Gets the user's cash account. Since every user now has a cash account created during registration,
     * this method should always find an existing cash account.
     */
    public Account getCashAccount() {
        Long userId = authUtils.getCurrentUserId();
        if (userId == null) {
            throw new IllegalArgumentException("User must be authenticated to access cash account");
        }

        // Look for existing cash account with CASH account number for this user
        Optional<Account> existingCashAccount = accountRepository.findByUserIdAndAccountNumberAndIsActiveTrue(userId, "CASH");
        if (existingCashAccount.isPresent()) {
            return existingCashAccount.get();
        }

        // Fallback: check for legacy "Cash" named accounts
        Optional<Account> legacyCashAccount = accountRepository.findByUserIdAndNameAndIsActiveTrue(userId, "Cash");
        if (legacyCashAccount.isPresent()) {
            Account account = legacyCashAccount.get();
            account.setName("CASH");
            account.setAccountNumber("CASH");
            account.setBankName("CASH");
            account.setIsSystemAccount(true); // Mark as system account
            System.out.println("Updated legacy cash account to system account for user: " + userId);
            return accountRepository.save(account);
        }

        // If no cash account exists (shouldn't happen for new users), create one as fallback
        System.out.println("No cash account found for user: " + userId + ", creating fallback account");
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return createSystemCashAccount(user);
    }
    
    
    private void validateAccount(Account account) {
        if (account.getName() == null || account.getName().trim().isEmpty()) {
            throw new IllegalArgumentException("Account name is required");
        }
        if (account.getType() == null) {
            throw new IllegalArgumentException("Account type is required");
        }
        if (account.getName().length() > 100) {
            throw new IllegalArgumentException("Account name must be less than 100 characters");
        }
    }
}
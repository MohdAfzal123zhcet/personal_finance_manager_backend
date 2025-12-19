package com.personal.personalfinance.repository;

import com.personal.personalfinance.entity.Account;
import com.personal.personalfinance.entity.AccountType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AccountRepository extends JpaRepository<Account, Long> {
    
    List<Account> findByIsActiveTrue();
    
    List<Account> findByTypeAndIsActiveTrue(AccountType type);
    
    Optional<Account> findByAccountNumberAndIsActiveTrue(String accountNumber);
    
    // User-filtered methods
    List<Account> findByUserIdAndIsActiveTrueOrderByCreatedAtDesc(Long userId);
    
    List<Account> findByUserIdAndTypeAndIsActiveTrue(Long userId, AccountType type);
    
    Optional<Account> findByUserIdAndAccountNumberAndIsActiveTrue(Long userId, String accountNumber);
    
    @Query("SELECT COUNT(a) FROM Account a WHERE a.user.id = :userId AND a.isActive = true")
    long countActiveAccountsByUserId(Long userId);
    
    Optional<Account> findByUserIdAndNameAndIsActiveTrue(Long userId, String name);
    
    // Legacy methods
    @Query("SELECT a FROM Account a WHERE a.isActive = true ORDER BY a.createdAt DESC")
    List<Account> findActiveAccountsOrderByCreatedDateDesc();
    
    @Query("SELECT COUNT(a) FROM Account a WHERE a.isActive = true")
    long countActiveAccounts();
    
    boolean existsByAccountNumberAndIsActiveTrue(String accountNumber);
    
    Optional<Account> findByNameAndIsActiveTrue(String name);
}
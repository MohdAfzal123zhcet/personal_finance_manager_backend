package com.personal.personalfinance.dto;

import com.personal.personalfinance.entity.AccountType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AccountDTO {
    private Long id;
    private String name;
    private AccountType type;
    private String accountNumber;
    private String bankName;
    private BigDecimal initialBalance;
    private String currency;
    private Boolean isActive;
    private Boolean isSystemAccount;
    private String description;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDate lastTransactionDate;
    private BigDecimal currentBalance;


}
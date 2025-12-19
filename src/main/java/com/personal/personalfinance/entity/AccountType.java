package com.personal.personalfinance.entity;

public enum AccountType {
    BANK_ACCOUNT("Bank Account"),
    CREDIT_CARD("Credit Card"),
    CASH("Cash"),
    INVESTMENT("Investment Account"),
    SAVINGS("Savings Account"),
    CURRENT("Current Account");
    
    private final String displayName;
    
    AccountType(String displayName) {
        this.displayName = displayName;
    }
    
    public String getDisplayName() {
        return displayName;
    }
}
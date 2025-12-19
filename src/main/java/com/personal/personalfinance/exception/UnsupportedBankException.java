package com.personal.personalfinance.exception;

public class UnsupportedBankException extends RuntimeException {
    
    public UnsupportedBankException(String message) {
        super(message);
    }
    
    public UnsupportedBankException(String message, Throwable cause) {
        super(message, cause);
    }
}
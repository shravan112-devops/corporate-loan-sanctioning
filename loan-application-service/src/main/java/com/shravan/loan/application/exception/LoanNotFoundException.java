package com.shravan.loan.application.exception;

public class LoanNotFoundException extends RuntimeException {

    public LoanNotFoundException(String loanId) {
        super("Loan application not found for ID: " + loanId);
    }
}

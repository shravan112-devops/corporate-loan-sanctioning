package com.shravan.loan.application.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LoanApplyResponse {

    private String loanId;
    private String companyName;
    private String status;
    private String message;
}
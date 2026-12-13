package com.shravan.loan.application.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LoanAppliedEvent {

    private String loanId;
    private String companyName;
    private Double annualRevenue;
    private Integer creditScore;
    private Double requestedAmount;
    private Integer tenureMonths;
}
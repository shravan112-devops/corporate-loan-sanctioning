package com.shravan.loan.application.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LoanApplyRequest {

    private String companyName;
    private String registrationNumber;
    private Double annualRevenue;
    private Integer creditScore;
    private Double requestedAmount;
    private Integer tenureMonths;
}
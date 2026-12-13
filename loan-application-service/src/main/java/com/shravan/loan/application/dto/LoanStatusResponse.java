package com.shravan.loan.application.dto;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LoanStatusResponse {

    private String loanId;
    private String companyName;
    private Double requestedAmount;
    private Double sanctionedAmount;
    private Double interestRate;
    private Integer tenureMonths;
    private Double monthlyEmi;
    private String status;
    private String remarks;

    @With
    private String dataSource;
}
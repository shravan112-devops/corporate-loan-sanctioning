package com.shravan.loan.sanction.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LoanSanctionedEvent {

    private String loanId;
    private String companyName;
    private String decision;
    private Double sanctionedAmount;
    private Double interestRate;
    private Double monthlyEmi;
    private String message;
}

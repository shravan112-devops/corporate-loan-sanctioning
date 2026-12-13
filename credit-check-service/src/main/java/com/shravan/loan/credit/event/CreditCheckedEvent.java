package com.shravan.loan.credit.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreditCheckedEvent {

    private String loanId;
    private String companyName;
    private Integer creditScore;
    private Double requestedAmount;
    private Integer tenureMonths;
    private boolean approved;
    private String reason;
}



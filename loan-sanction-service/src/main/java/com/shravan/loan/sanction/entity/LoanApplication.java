package com.shravan.loan.sanction.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "loan_applications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LoanApplication {

    @Id
    @Column(name = "loan_id", length = 32)
    private String loanId;

    @Column(name = "company_name", nullable = false, length = 150)
    private String companyName;

    @Column(name = "sanctioned_amount")
    private Double sanctionedAmount;

    @Column(name = "interest_rate")
    private Double interestRate;

    @Column(name = "monthly_emi")
    private Double monthlyEmi;

    @Column(name = "status", nullable = false, length = 30)
    private String status;

    @Column(name = "remarks", length = 500)
    private String remarks;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Builder.Default
    @Column(name = "fencing_token", nullable = false)
    private Long fencingToken = 0L;

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}

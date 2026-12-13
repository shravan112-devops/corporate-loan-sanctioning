package com.shravan.loan.application.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "loan_applications")
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class LoanApplication {
    @Id
    @Column(name = "loan_id", length = 32)
    private String loanId;

    @Column(name = "company_name", nullable = false, length = 150)
    private String companyName;

    @Column(name = "registration_number", nullable = false, length = 100)
    private String registrationNumber;

    @Column(name = "annual_revenue", nullable = false)
    private Double annualRevenue;

    @Column(name = "credit_score", nullable = false)
    private Integer creditScore;

    @Column(name = "requested_amount", nullable = false)
    private Double requestedAmount;

    @Column(name = "tenure_months", nullable = false)
    private Integer tenureMonths;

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

    @Column(name = "applied_by", length = 100)
    private String appliedBy;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Builder.Default
    @Column(name = "fencing_token", nullable = false)
    private Long fencingToken = 0L;

    @PrePersist
    public void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}

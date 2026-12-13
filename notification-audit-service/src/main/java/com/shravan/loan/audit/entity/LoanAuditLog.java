package com.shravan.loan.audit.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "loan_audit_logs",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_loan_decision",
                columnNames = {"loan_id", "decision"}
        )
)
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class LoanAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "loan_id", nullable = false, length = 32)
    private String loanId;

    @Column(name = "company_name", nullable = false, length = 150)
    private String companyName;

    @Column(name = "decision", nullable = false, length = 30)
    private String decision;

    @Column(name = "message", nullable = false, length = 500)
    private String message;

    @Column(name = "logged_at")
    private LocalDateTime loggedAt;

    @PrePersist
    public void onCreate() {
        this.loggedAt = LocalDateTime.now();
    }
}

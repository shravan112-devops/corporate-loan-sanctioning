package com.shravan.loan.audit.repository;

import com.shravan.loan.audit.entity.LoanAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoanAuditLogRepository extends JpaRepository<LoanAuditLog, Long> {
    boolean existsByLoanIdAndDecision(String loanId, String decision);
}

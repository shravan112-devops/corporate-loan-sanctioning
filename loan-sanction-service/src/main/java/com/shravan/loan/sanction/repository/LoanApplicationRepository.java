package com.shravan.loan.sanction.repository;

import com.shravan.loan.sanction.entity.LoanApplication;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LoanApplicationRepository extends JpaRepository<LoanApplication, String> {

    @Modifying
    @Query("""
            UPDATE LoanApplication l
               SET l.status = :status,
                   l.sanctionedAmount = :sanctionedAmount,
                   l.interestRate = :interestRate,
                   l.monthlyEmi = :monthlyEmi,
                   l.remarks = :remarks,
                   l.fencingToken = :token,
                   l.updatedAt = CURRENT_TIMESTAMP
             WHERE l.loanId = :loanId
               AND (l.fencingToken IS NULL OR l.fencingToken < :token)
            """)
    int updateWithFencingToken(
            @Param("loanId") String loanId,
            @Param("status") String status,
            @Param("sanctionedAmount") Double sanctionedAmount,
            @Param("interestRate") Double interestRate,
            @Param("monthlyEmi") Double monthlyEmi,
            @Param("remarks") String remarks,
            @Param("token") Long token
    );
}
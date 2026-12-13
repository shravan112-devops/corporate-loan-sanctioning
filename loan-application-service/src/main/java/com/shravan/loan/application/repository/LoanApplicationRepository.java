package com.shravan.loan.application.repository;

import com.shravan.loan.application.entity.LoanApplication;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface LoanApplicationRepository extends JpaRepository<LoanApplication, String> {
    boolean existsByRegistrationNumberAndStatus(String registrationNumber, String status);

    @Query("SELECT l.loanId FROM LoanApplication l")
    List<String> findAllLoanIds();
}
package com.shravan.loan.sanction.service;

import com.shravan.loan.sanction.entity.LoanApplication;
import com.shravan.loan.sanction.event.CreditCheckedEvent;
import com.shravan.loan.sanction.event.LoanSanctionedEvent;
import com.shravan.loan.sanction.repository.LoanApplicationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class SanctionPersistenceService {

    private final LoanApplicationRepository repository;

    @Transactional
    public LoanSanctionedEvent sanctionWithFencingToken(CreditCheckedEvent event, Long fencingToken) {
        String loanId = event.getLoanId();
        LoanApplication loan = repository.findById(loanId).orElse(null);
        if (loan == null) {
            log.warn("Loan {} not found in MySQL; skipping sanction step", loanId);
            return null;
        }

        String status;
        double sanctionedAmount;
        double interestRate;
        double monthlyEmi;

        if (event.isApproved()) {
            status = "SANCTIONED";
            sanctionedAmount = event.getRequestedAmount();
            interestRate = determineInterestRate(event.getCreditScore());
            monthlyEmi = calculateMonthlyEmi(sanctionedAmount, interestRate, event.getTenureMonths());
        } else {
            status = "REJECTED";
            sanctionedAmount = 0.0;
            interestRate = 0.0;
            monthlyEmi = 0.0;
        }

        int updatedRows = repository.updateWithFencingToken(
                loanId,
                status,
                sanctionedAmount,
                interestRate,
                monthlyEmi,
                event.getReason(),
                fencingToken
        );

        if (updatedRows == 0) {
            log.warn("Stale write rejected by MySQL for loanId={}, fencingToken={}", loanId, fencingToken);
            throw new IllegalStateException("Stale fencing token rejected for loanId: " + loanId);
        }

        log.info("MySQL updated loanId={} -> status={} (fencingToken={})", loanId, status, fencingToken);

        return LoanSanctionedEvent.builder()
                .loanId(loanId)
                .companyName(loan.getCompanyName())
                .decision(status)
                .sanctionedAmount(sanctionedAmount)
                .interestRate(interestRate)
                .monthlyEmi(monthlyEmi)
                .message(event.getReason())
                .build();
    }

    private double determineInterestRate(int creditScore) {
        if (creditScore >= 800) return 9.5;
        if (creditScore >= 750) return 10.5;
        return 11.5;
    }

    private double calculateMonthlyEmi(double principal, double annualRatePercent, int months) {
        double monthlyRate = annualRatePercent / 12.0 / 100.0;
        double factor = Math.pow(1 + monthlyRate, months);
        double emi = (principal * monthlyRate * factor) / (factor - 1);
        return Math.round(emi * 100.0) / 100.0;
    }
}
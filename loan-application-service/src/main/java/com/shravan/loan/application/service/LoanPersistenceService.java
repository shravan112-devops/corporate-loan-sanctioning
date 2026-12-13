package com.shravan.loan.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shravan.loan.application.dto.LoanApplyRequest;
import com.shravan.loan.application.entity.LoanApplication;
import com.shravan.loan.application.entity.OutboxEvent;
import com.shravan.loan.application.event.LoanAppliedEvent;
import com.shravan.loan.application.repository.LoanApplicationRepository;
import com.shravan.loan.application.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class LoanPersistenceService {

    private final LoanApplicationRepository repository;
    private final OutboxEventRepository outboxRepository;
    private final ObjectMapper objectMapper;

    @Value("${app.kafka.topics.loan-applied}")
    private String loanAppliedTopic;

    @Transactional
    public LoanApplication createPendingLoan(LoanApplyRequest request, String appliedBy) {
        if (repository.existsByRegistrationNumberAndStatus(request.getRegistrationNumber(), "PENDING")) {
            throw new IllegalStateException("A PENDING loan already exists for " + request.getRegistrationNumber());
        }

        String loanId = "LN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        LoanApplication entity = LoanApplication.builder()
                .loanId(loanId)
                .companyName(request.getCompanyName())
                .registrationNumber(request.getRegistrationNumber())
                .annualRevenue(request.getAnnualRevenue())
                .creditScore(request.getCreditScore())
                .requestedAmount(request.getRequestedAmount())
                .tenureMonths(request.getTenureMonths())
                .status("PENDING")
                .remarks("Application received. Waiting for credit verification.")
                .appliedBy(appliedBy)
                .build();

        LoanApplication saved = repository.save(entity);

        LoanAppliedEvent event = LoanAppliedEvent.builder()
                .loanId(saved.getLoanId())
                .companyName(saved.getCompanyName())
                .annualRevenue(saved.getAnnualRevenue())
                .creditScore(saved.getCreditScore())
                .requestedAmount(saved.getRequestedAmount())
                .tenureMonths(saved.getTenureMonths())
                .build();

        try {
            OutboxEvent outbox = OutboxEvent.builder()
                    .aggregateId(saved.getLoanId())
                    .topic(loanAppliedTopic)
                    .payload(objectMapper.writeValueAsString(event))
                    .status("NEW")
                    .build();
            outboxRepository.save(outbox);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize OutboxEvent for " + loanId, ex);
        }

        log.info("Atomically saved loan {} and OutboxEvent (NEW) in MySQL", loanId);
        return saved;
    }
}
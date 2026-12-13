package com.shravan.loan.credit.service;

import com.shravan.loan.credit.event.CreditCheckedEvent;
import com.shravan.loan.credit.event.LoanAppliedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.BackOff;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class CreditEvaluationService {

    private static final int MIN_CREDIT_SCORE = 700;
    private static final double MAX_REVENUE_RATIO = 0.50;

    private final KafkaTemplate<String, CreditCheckedEvent> kafkaTemplate;
    private final String creditCheckedTopic;

    public CreditEvaluationService(
            KafkaTemplate<String, CreditCheckedEvent> kafkaTemplate,
            @Value("${app.kafka.topics.credit-checked}") String creditCheckedTopic) {
        this.kafkaTemplate = kafkaTemplate;
        this.creditCheckedTopic = creditCheckedTopic;
    }

    @RetryableTopic(
            attempts = "3",
            backOff = @BackOff(delay = 2000, multiplier = 2.0),
            exclude = {IllegalArgumentException.class, NullPointerException.class},
            numPartitions = "3",
            replicationFactor = "1",
            concurrency = "3"
    )
    @KafkaListener(topics = "${app.kafka.topics.loan-applied}", groupId = "${spring.kafka.consumer.group-id}")
    public void evaluateCredit(
            LoanAppliedEvent event,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition) {

        if (event.getAnnualRevenue() == null || event.getCreditScore() == null || event.getRequestedAmount() == null) {
            throw new IllegalArgumentException("Invalid LoanAppliedEvent payload for loanId=" + event.getLoanId());
        }

        log.info("Partition [{}] | Evaluating loan {} (company={}, score={}, requested={})",
                partition, event.getLoanId(), event.getCompanyName(), event.getCreditScore(), event.getRequestedAmount());

        double maxEligibleAmount = event.getAnnualRevenue() * MAX_REVENUE_RATIO;
        boolean approved;
        String reason;

        if (event.getCreditScore() < MIN_CREDIT_SCORE) {
            approved = false;
            reason = "Rejected: Credit score " + event.getCreditScore() + " is below minimum " + MIN_CREDIT_SCORE;
        } else if (event.getRequestedAmount() > maxEligibleAmount) {
            approved = false;
            reason = "Rejected: Requested amount exceeds 50% of annual revenue (max eligible: " + maxEligibleAmount + ")";
        } else {
            approved = true;
            reason = "Approved based on credit score " + event.getCreditScore() + " and revenue eligibility";
        }

        CreditCheckedEvent resultEvent = new CreditCheckedEvent(
                event.getLoanId(),
                event.getCompanyName(),
                event.getCreditScore(),
                event.getRequestedAmount(),
                event.getTenureMonths(),
                approved,
                reason
        );

        kafkaTemplate.send(creditCheckedTopic, event.getLoanId(), resultEvent);
        log.info("Published CreditCheckedEvent for {} -> approved={}", event.getLoanId(), approved);
    }

    @DltHandler
    public void handleDlt(
            @Payload(required = false) LoanAppliedEvent event,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String dltTopic,
            @Header(name = "kafka_dlt-exception-message", required = false) String errorMsg) {

        if (event == null) {
            log.error("=== DLT CORRUPT JSON ALERT === Unparseable Poison Pill landed in [{}] | error={}",
                    dltTopic, errorMsg);
            return;
        }
        log.error("=== CREDIT CHECK DLT ALERT === Loan {} landed in [{}] | error={}",
                event.getLoanId(), dltTopic, errorMsg);
    }
}
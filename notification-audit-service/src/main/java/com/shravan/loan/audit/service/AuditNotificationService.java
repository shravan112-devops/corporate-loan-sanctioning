package com.shravan.loan.audit.service;

import com.shravan.loan.audit.entity.LoanAuditLog;
import com.shravan.loan.audit.event.LoanSanctionedEvent;
import com.shravan.loan.audit.repository.LoanAuditLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditNotificationService {

    private final LoanAuditLogRepository auditRepository;

    @KafkaListener(
            topics = "${app.kafka.topics.loan-sanctioned}",
            groupId = "${spring.kafka.consumer.group-id}",
            concurrency = "3"
    )
    public void handleSanctionNotification(
            LoanSanctionedEvent event,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset,
            Acknowledgment ack) {

        String loanId = event.getLoanId();
        String decision = event.getDecision();

        // 1. Idempotency Check: agar yeh loan+decision pehle se audited hai toh skip karo
        if (auditRepository.existsByLoanIdAndDecision(loanId, decision)) {
            log.warn("Duplicate event skipped (Idempotent): loanId={}, decision={}, partition={}, offset={}",
                    loanId, decision, partition, offset);
            ack.acknowledge();
            return;
        }

        try {
            LoanAuditLog audit = LoanAuditLog.builder()
                    .loanId(loanId)
                    .companyName(event.getCompanyName())
                    .decision(decision)
                    .message(event.getMessage())
                    .build();

            auditRepository.save(audit);

            log.info("=== CORPORATE LOAN NOTIFICATION (P{} / Offset {}) ===", partition, offset);
            log.info("Loan ID: {} | Company: {} | Decision: {} | Sanctioned: {} | Rate: {}% | EMI: {} | Remarks: {}",
                    loanId, event.getCompanyName(), decision,
                    event.getSanctionedAmount(), event.getInterestRate(),
                    event.getMonthlyEmi(), event.getMessage());

        } catch (DataIntegrityViolationException ex) {
            // Race fallback: agar 2 threads ek saath aayein toh DB unique constraint catch karega
            log.warn("Concurrent duplicate audit ignored by DB constraint for loanId={}, decision={}", loanId, decision);
        }

        // 2. MySQL save 100% hone ke BAAD hi Kafka offset commit karo!
        ack.acknowledge();
    }
}
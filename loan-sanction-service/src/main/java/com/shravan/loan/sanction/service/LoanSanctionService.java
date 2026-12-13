package com.shravan.loan.sanction.service;

import com.shravan.loan.sanction.event.CreditCheckedEvent;
import com.shravan.loan.sanction.event.LoanSanctionedEvent;
import com.shravan.loan.sanction.repository.LoanApplicationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.annotation.BackOff;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;

@Slf4j
@Service
@RequiredArgsConstructor
public class LoanSanctionService {

    private static final String LOCK_PREFIX = "lock:sanction:loan:";
    private static final String COUNTER_PREFIX = "seq:sanction:loan:";

    private final RedisFencingLockService lockService;
    private final SanctionPersistenceService persistenceService;
    private final LoanApplicationRepository repository;
    private final StringRedisTemplate redisTemplate;
    private final KafkaTemplate<String, LoanSanctionedEvent> kafkaTemplate;

    @Value("${app.redis.sanction-lock-ttl:15s}")
    private Duration lockTtl;

    @Value("${app.redis.loan-status-prefix:loan:status:}")
    private String cacheKeyPrefix;

    @Value("${app.kafka.topics.loan-sanctioned}")
    private String loanSanctionedTopic;

    @RetryableTopic(
            attempts = "3",
            backOff = @BackOff(delay = 2000, multiplier = 2.0),
            exclude = {IllegalArgumentException.class, NullPointerException.class},
            numPartitions = "3",
            replicationFactor = "1",
            concurrency = "3"
    )
    @KafkaListener(topics = "${app.kafka.topics.credit-checked}", groupId = "${spring.kafka.consumer.group-id}")
    public void processSanction(
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            CreditCheckedEvent event) {

        if (event == null || event.getLoanId() == null || event.getLoanId().isBlank()) {
            throw new IllegalArgumentException("Invalid CreditCheckedEvent: missing loanId");
        }

        String loanId = event.getLoanId();
        log.info("Partition [{}] | Received CreditCheckedEvent for {} -> approved={}",
                partition, loanId, event.isApproved());

        String lockKey = LOCK_PREFIX + loanId;
        String counterKey = COUNTER_PREFIX + loanId;

        RedisFencingLockService.LockLease lease =
                lockService.acquireLockWithFencingToken(lockKey, counterKey, lockTtl);

        if (lease == null) {
            throw new IllegalStateException("Sanction already in progress for loanId: " + loanId);
        }

        try {
            // 1. MySQL transaction pehle commit hoga (SanctionPersistenceService ke through)
            LoanSanctionedEvent sanctionEvent =
                    persistenceService.sanctionWithFencingToken(event, lease.fencingToken());

            if (sanctionEvent != null) {
                // 2. DB commit hone ke baad Redis cache evict aur Kafka publish karein
                redisTemplate.delete(cacheKeyPrefix + loanId);
                kafkaTemplate.send(loanSanctionedTopic, loanId, sanctionEvent);
                log.info("Sanctioned {} (token={}) -> decision={}",
                        loanId, lease.fencingToken(), sanctionEvent.getDecision());
            }
        } finally {
            // 3. Sabse last me safe Lua script se lock release karein
            lockService.releaseLock(lockKey, lease.ownerToken());
        }
    }

    @DltHandler
    @Transactional
    public void handleDlt(
            @Payload(required = false) CreditCheckedEvent event,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String dltTopic,
            @Header(name = "kafka_dlt-exception-message", required = false) String errorMsg) {

        if (event == null || event.getLoanId() == null) {
            log.error("=== DLT CORRUPT JSON ALERT === Unparseable Poison Pill landed in [{}] | error={}",
                    dltTopic, errorMsg);
            return;
        }

        log.error("=== SANCTION DLT ALERT === Loan {} landed in [{}] | error={}",
                event.getLoanId(), dltTopic, errorMsg);

        repository.findById(event.getLoanId()).ifPresent(loan -> {
            loan.setStatus("FAILED_REVIEW");
            loan.setRemarks("Moved to Dead Letter Topic (" + dltTopic + ") for manual review");
            repository.save(loan);
            redisTemplate.delete(cacheKeyPrefix + loan.getLoanId());
        });
    }
}
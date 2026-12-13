package com.shravan.loan.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shravan.loan.application.entity.OutboxEvent;
import com.shravan.loan.application.event.LoanAppliedEvent;
import com.shravan.loan.application.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxRelayScheduler {

    private final OutboxEventRepository outboxRepository;
    private final KafkaTemplate<String, LoanAppliedEvent> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Scheduled(fixedDelay = 2000)
    public void publishPendingOutboxEvents() {
        List<OutboxEvent> pending = outboxRepository.findTop50ByStatusOrderByCreatedAtAsc("NEW");
        for (OutboxEvent outbox : pending) {
            try {
                LoanAppliedEvent event = objectMapper.readValue(outbox.getPayload(), LoanAppliedEvent.class);

                // .get(5, TimeUnit.SECONDS) -> Kafka Broker ACK milne par hi PUBLISHED mark karo!
                kafkaTemplate.send(outbox.getTopic(), outbox.getAggregateId(), event)
                        .get(5, TimeUnit.SECONDS);

                outbox.setStatus("PUBLISHED");
                outbox.setPublishedAt(LocalDateTime.now());
                outboxRepository.save(outbox);

                log.info("OutboxRelay published {} to [{}]", outbox.getAggregateId(), outbox.getTopic());
            } catch (Exception ex) {
                // Kafka down hone par status NEW hi rahega -> agle 2 sec me auto-retry!
                log.warn("OutboxRelay failed for {} (will retry): {}", outbox.getAggregateId(), ex.getMessage());
            }
        }
    }
}
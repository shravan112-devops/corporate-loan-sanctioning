package com.shravan.loan.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shravan.loan.application.dto.LoanApplyRequest;
import com.shravan.loan.application.dto.LoanApplyResponse;
import com.shravan.loan.application.dto.LoanStatusResponse;
import com.shravan.loan.application.entity.LoanApplication;
import com.shravan.loan.application.exception.LoanNotFoundException;
import com.shravan.loan.application.repository.LoanApplicationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
@RequiredArgsConstructor
public class LoanApplicationService {

    private static final String NOT_FOUND_MARKER = "NOT_FOUND";
    private static final Duration NEGATIVE_CACHE_TTL = Duration.ofSeconds(60);

    private final LoanApplicationRepository repository;
    private final LoanPersistenceService persistenceService;
    private final RedisLockService redisLockService;
    private final LoanIdBloomFilter bloomFilter;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${app.redis.loan-status-prefix}")
    private String redisKeyPrefix;

    @Value("${app.redis.cache-ttl}")
    private Duration cacheTtl;

    public LoanApplyResponse applyLoan(LoanApplyRequest request, String appliedBy) {
        String lockKey = "lock:apply:" + request.getRegistrationNumber();
        String lockToken = redisLockService.acquireLock(lockKey, Duration.ofSeconds(10));

        if (lockToken == null) {
            throw new IllegalStateException(
                    "Concurrent request blocked by Redis Lock for " + request.getRegistrationNumber());
        }

        try {
            // 1. Atomic MySQL save (loan_applications + outbox_events ek hi transaction me)
            LoanApplication saved = persistenceService.createPendingLoan(request, appliedBy);

            // 2. Naya loanId Bloom Filter me register karo taaki status API isko allow kare
            bloomFilter.add(saved.getLoanId());

            log.info("Loan {} queued via Transactional Outbox (status={})", saved.getLoanId(), saved.getStatus());

            return LoanApplyResponse.builder()
                    .loanId(saved.getLoanId())
                    .companyName(saved.getCompanyName())
                    .status(saved.getStatus())
                    .message("Loan application submitted. Credit verification is in progress.")
                    .build();
        } finally {
            redisLockService.releaseLock(lockKey, lockToken);
        }
    }

    public LoanStatusResponse getLoanStatus(String loanId) {
        // 1. CACHE PENETRATION GUARD (Bloom Filter)
        if (!bloomFilter.mightContain(loanId)) {
            log.warn("BloomFilter BLOCKED fake loanId {} (0 Redis / 0 MySQL hits)", loanId);
            throw new LoanNotFoundException(loanId);
        }

        // 2. Fast Redis Check
        LoanStatusResponse cached = readFromRedis(loanId);
        if (cached != null) {
            return cached;
        }

        // 3. CACHE STAMPEDE GUARD (Mutex Rebuild Lock / Singleflight)
        String cacheLockKey = "lock:cache:loan:" + loanId;
        String lockToken = redisLockService.acquireLock(cacheLockKey, Duration.ofSeconds(5));

        if (lockToken != null) {
            try {
                // Double-check Redis after acquiring lock
                LoanStatusResponse doubleChecked = readFromRedis(loanId);
                if (doubleChecked != null) {
                    return doubleChecked;
                }
                return fetchFromDbAndPopulateRedis(loanId);
            } finally {
                redisLockService.releaseLock(cacheLockKey, lockToken);
            }
        }

        // Loser threads: 50ms wait karke Redis se padho (MySQL par mat jaao!)
        for (int attempt = 0; attempt < 12; attempt++) {
            sleepQuietly(50);
            LoanStatusResponse populated = readFromRedis(loanId);
            if (populated != null) {
                log.info("Stampede prevented! Thread got {} from Redis while winner rebuilt cache", loanId);
                return populated;
            }
        }

        // Fallback agar winner kisi wajah se fail/slow ho gaya
        return fetchFromDbAndPopulateRedis(loanId);
    }

    private LoanStatusResponse readFromRedis(String loanId) {
        String redisKey = redisKeyPrefix + loanId;
        String cachedJson = redisTemplate.opsForValue().get(redisKey);

        if (NOT_FOUND_MARKER.equals(cachedJson)) {
            log.info("Negative Cache HIT for {}", loanId);
            throw new LoanNotFoundException(loanId);
        }
        if (cachedJson != null) {
            try {
                LoanStatusResponse cached = objectMapper.readValue(cachedJson, LoanStatusResponse.class);
                log.info("Redis CACHE HIT for {}", loanId);
                cached.setDataSource("REDIS_CACHE");
                return cached;
            } catch (JsonProcessingException ex) {
                log.warn("Failed to parse cached JSON for {}", loanId, ex);
            }
        }
        return null;
    }

    private LoanStatusResponse fetchFromDbAndPopulateRedis(String loanId) {
        String redisKey = redisKeyPrefix + loanId;
        log.info("Redis CACHE MISS for {}, querying MySQL (SINGLE THREAD ONLY)", loanId);

        // Stampede test ke liye 400ms DB latency (baad me hata sakte ho)
        sleepQuietly(400);

        Optional<LoanApplication> loanOpt = repository.findById(loanId);
        if (loanOpt.isEmpty()) {
            // 2nd line defense: Negative Caching (60s)
            redisTemplate.opsForValue().set(redisKey, NOT_FOUND_MARKER, NEGATIVE_CACHE_TTL);
            throw new LoanNotFoundException(loanId);
        }

        LoanApplication loan = loanOpt.get();
        LoanStatusResponse response = LoanStatusResponse.builder()
                .loanId(loan.getLoanId())
                .companyName(loan.getCompanyName())
                .requestedAmount(loan.getRequestedAmount())
                .sanctionedAmount(loan.getSanctionedAmount())
                .interestRate(loan.getInterestRate())
                .tenureMonths(loan.getTenureMonths())
                .monthlyEmi(loan.getMonthlyEmi())
                .status(loan.getStatus())
                .remarks(loan.getRemarks())
                .dataSource("MYSQL_DB")
                .build();

        try {
            String json = objectMapper.writeValueAsString(response);
            // TTL Jitter: base TTL + random 0..60 seconds taaki sab keys ek saath expire na hon
            long jitterSeconds = ThreadLocalRandom.current().nextInt(61);
            Duration finalTtl = cacheTtl.plusSeconds(jitterSeconds);
            redisTemplate.opsForValue().set(redisKey, json, finalTtl);
            log.info("Stored loan {} in Redis with TTL={}s (jitter=+{}s)", loanId, finalTtl.toSeconds(), jitterSeconds);
        } catch (JsonProcessingException ex) {
            log.warn("Failed to cache loan {} in Redis", loanId, ex);
        }

        return response;
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }
}
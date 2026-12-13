package com.shravan.loan.sanction.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Collections;
import java.util.UUID;

@Service
public class RedisFencingLockService {

    public record LockLease(String ownerToken, Long fencingToken) {
    }

    private static final String UNLOCK_LUA =
            "if redis.call('get', KEYS[1]) == ARGV[1] then " +
                    "    return redis.call('del', KEYS[1]) " +
                    "else " +
                    "    return 0 " +
                    "end";

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<Long> unlockScript;

    public RedisFencingLockService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
        this.unlockScript = new DefaultRedisScript<>();
        this.unlockScript.setScriptText(UNLOCK_LUA);
        this.unlockScript.setResultType(Long.class);
    }

    public LockLease acquireLockWithFencingToken(String lockKey, String counterKey, Duration ttl) {
        String ownerToken = UUID.randomUUID().toString();
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(lockKey, ownerToken, ttl);
        if (Boolean.FALSE.equals(acquired)) {
            return null;
        }
        // Monotonically increasing fencing token (1, 2, 3...)
        Long fencingToken = redisTemplate.opsForValue().increment(counterKey);
        return new LockLease(ownerToken, fencingToken);
    }

    public void releaseLock(String lockKey, String ownerToken) {
        if (ownerToken != null) {
            redisTemplate.execute(unlockScript, Collections.singletonList(lockKey), ownerToken);
        }
    }
}
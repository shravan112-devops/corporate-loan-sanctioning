package com.shravan.loan.auth.security;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class TokenBlacklistService {

    private static final String BLACKLIST_PREFIX = "blacklist:access:";

    private final StringRedisTemplate redisTemplate;

    public void blacklistToken(String tokenId, Instant expiry) {
        if (tokenId == null || expiry == null) {
            return;
        }
        Duration remainingTtl = Duration.between(Instant.now(), expiry);
        if (!remainingTtl.isNegative() && !remainingTtl.isZero()) {
            redisTemplate.opsForValue().set(BLACKLIST_PREFIX + tokenId, "REVOKED", remainingTtl);
        }
    }

    public boolean isBlacklisted(String tokenId) {
        if (tokenId == null) {
            return false;
        }
        return Boolean.TRUE.equals(redisTemplate.hasKey(BLACKLIST_PREFIX + tokenId));
    }
}
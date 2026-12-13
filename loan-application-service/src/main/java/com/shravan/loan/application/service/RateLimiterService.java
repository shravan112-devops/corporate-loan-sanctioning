package com.shravan.loan.application.service;

import com.shravan.loan.application.exception.RateLimitExceededException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.Collections;

@Service
public class RateLimiterService {

    // Atomic Lua Script: counter +1 karo, aur sirf 1st request par TTL lagao
    private static final String RATE_LIMIT_LUA =
            "local current = redis.call('incr', KEYS[1]) " +
                    "if current == 1 then " +
                    "    redis.call('expire', KEYS[1], tonumber(ARGV[1])) " +
                    "end " +
                    "return current";

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<Long> rateLimitScript;

    @Value("${app.rate-limit.max-requests:3}")
    private int maxRequests;

    @Value("${app.rate-limit.window-seconds:60}")
    private int windowSeconds;

    public RateLimiterService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
        this.rateLimitScript = new DefaultRedisScript<>();
        this.rateLimitScript.setScriptText(RATE_LIMIT_LUA);
        this.rateLimitScript.setResultType(Long.class);
    }

    public void checkRateLimit(String scopeKey, int maxRequests, int windowSeconds) {
        String redisKey = "rate:limit:" + scopeKey;

        Long requestCount = redisTemplate.execute(
                rateLimitScript,
                Collections.singletonList(redisKey),
                String.valueOf(windowSeconds)
        );

        if (requestCount > maxRequests) {
            Long retryAfterSeconds = redisTemplate.getExpire(redisKey);
            throw new RateLimitExceededException(
                    "Rate limit exceeded for [" + scopeKey + "] (max " + maxRequests
                            + " requests in " + windowSeconds + "s). Retry in " + retryAfterSeconds + "s.");
        }
    }
}

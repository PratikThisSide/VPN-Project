package com.openmesh.vpn.infrastructure.redis;

import com.openmesh.vpn.application.ports.RateLimiterPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Component
public class SlidingWindowRateLimiter implements RateLimiterPort {

    private static final String PREFIX = "rate-limit:";
    private static final long WINDOW_SECONDS = 60;

    private final StringRedisTemplate redis;

    public SlidingWindowRateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public boolean allow(String bucketKey, int maxPerMinute) {
        String key = PREFIX + bucketKey;
        long now = Instant.now().getEpochSecond();
        long windowStart = now - WINDOW_SECONDS;
        redis.opsForZSet().removeRangeByScore(key, 0, windowStart);
        redis.opsForZSet().add(key, UUID.randomUUID().toString(), now);
        redis.expire(key, Duration.ofSeconds(WINDOW_SECONDS));
        Long count = redis.opsForZSet().zCard(key);
        return count == null || count <= maxPerMinute;
    }
}
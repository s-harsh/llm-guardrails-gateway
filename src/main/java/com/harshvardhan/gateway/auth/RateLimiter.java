package com.harshvardhan.gateway.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Redis-backed token bucket, one bucket per API key.
 * <p>
 * The check-and-decrement has to be atomic across concurrent requests for the
 * same key, so the whole operation runs as a single Lua script inside Redis
 * rather than as separate GET/SET calls from the JVM (which would race).
 */
@Component
public class RateLimiter {

    private static final String BUCKET_SCRIPT = """
        local key = KEYS[1]
        local capacity = tonumber(ARGV[1])
        local refill_per_sec = tonumber(ARGV[2])
        local now = tonumber(ARGV[3])

        local bucket = redis.call('HMGET', key, 'tokens', 'ts')
        local tokens = tonumber(bucket[1])
        local ts = tonumber(bucket[2])

        if tokens == nil then
          tokens = capacity
          ts = now
        end

        local elapsed = math.max(0, now - ts)
        tokens = math.min(capacity, tokens + elapsed * refill_per_sec)

        local allowed = 0
        if tokens >= 1 then
          allowed = 1
          tokens = tokens - 1
        end

        redis.call('HMSET', key, 'tokens', tokens, 'ts', now)
        redis.call('EXPIRE', key, 3600)

        return allowed
        """;

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<Long> script;

    @Value("${gateway.rate-limit.default-capacity:20}")
    private int defaultCapacity;

    @Value("${gateway.rate-limit.default-refill-per-second:5}")
    private double defaultRefillPerSecond;

    public RateLimiter(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
        this.script = new DefaultRedisScript<>(BUCKET_SCRIPT, Long.class);
    }

    public boolean tryConsume(String apiKeyId) {
        String redisKey = "ratelimit:%s".formatted(apiKeyId);
        double nowSeconds = System.currentTimeMillis() / 1000.0;
        Long allowed = redisTemplate.execute(
                script,
                List.of(redisKey),
                String.valueOf(defaultCapacity),
                String.valueOf(defaultRefillPerSecond),
                String.valueOf(nowSeconds)
        );
        return allowed != null && allowed == 1L;
    }
}

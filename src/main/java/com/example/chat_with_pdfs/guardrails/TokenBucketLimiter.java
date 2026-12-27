package com.example.chat_with_pdfs.guardrails;

import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

/**
 * One token bucket per key (here: per conversationId).
 * Holds up to CAPACITY tokens and gets REFILL_PER_MINUTE tokens back every minute.
 * Each request takes 1 token. Empty bucket -> request refused.
 */
@Component
public class TokenBucketLimiter
{
    private static final int CAPACITY = 10;               // burst size
    private static final double REFILL_PER_MINUTE = 10;   // average rate
    private static final double REFILL_PER_SECOND = REFILL_PER_MINUTE / 60.0;

    private static class Bucket
    {
        double tokens = CAPACITY;
        long lastNanos = System.nanoTime();
    }

    public record Result(boolean allowed, long retryAfterSeconds) {}

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    public Result tryAcquire(String key)
    {
        Bucket b = buckets.computeIfAbsent(key, k -> new Bucket());
        synchronized (b)
        {
            long now = System.nanoTime();
            b.tokens = Math.min(CAPACITY, b.tokens + (now - b.lastNanos) / 1_000_000_000.0 * REFILL_PER_SECOND);
            b.lastNanos = now;

            if (b.tokens >= 1)
            {
                b.tokens -= 1;
                return new Result(true, 0);
            }
            long wait = (long) Math.ceil((1 - b.tokens) / REFILL_PER_SECOND);
            return new Result(false, wait);
        }
    }
}

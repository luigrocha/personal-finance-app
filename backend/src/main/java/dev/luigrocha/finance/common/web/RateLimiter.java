package dev.luigrocha.finance.common.web;

import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * In-memory token buckets, one per key (client IP). Each bucket holds up to {@code capacity} tokens and refills
 * continuously at {@code capacity} tokens per {@code period}; a request takes one token or is refused with the time
 * until the next token. Implemented as GCRA (one "theoretical arrival time" per key, integer nanoseconds).
 *
 * <p>Memory-safe: at most {@code maxKeys} buckets, the least recently used one is dropped first (a dropped bucket
 * simply starts full again, which only errs on the side of letting a request through). Single instance only: with
 * several backend replicas each one counts on its own (ADR 0012).
 */
public class RateLimiter {

    /** Outcome of {@link #tryAcquire}: allowed, or refused with how long to wait. */
    public record Decision(boolean allowed, Duration retryAfter) {

        static final Decision ALLOWED = new Decision(true, Duration.ZERO);
    }

    private final long interval;
    private final long burst;
    private final Clock clock;
    private final Map<String, long[]> arrivals;

    public RateLimiter(int capacity, Duration period, int maxKeys, Clock clock) {
        if (capacity < 1 || period.isZero() || period.isNegative() || maxKeys < 1) {
            throw new IllegalArgumentException("capacity, period and maxKeys must be positive");
        }
        this.interval = period.toNanos() / capacity;
        this.burst = interval * capacity;
        this.clock = clock;
        this.arrivals = new LinkedHashMap<>(256, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, long[]> eldest) {
                return size() > maxKeys;
            }
        };
    }

    public synchronized Decision tryAcquire(String key) {
        long now = nanos();
        long[] tat = arrivals.computeIfAbsent(key, k -> new long[] {now});
        long start = Math.max(tat[0], now);
        long debt = start - now + interval;
        if (debt > burst) {
            return new Decision(false, Duration.ofNanos(debt - burst));
        }
        tat[0] = start + interval;
        return Decision.ALLOWED;
    }

    synchronized int trackedKeys() {
        return arrivals.size();
    }

    private long nanos() {
        var instant = clock.instant();
        return instant.getEpochSecond() * 1_000_000_000L + instant.getNano();
    }
}

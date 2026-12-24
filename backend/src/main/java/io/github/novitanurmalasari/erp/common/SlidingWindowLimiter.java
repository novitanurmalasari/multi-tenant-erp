package io.github.novitanurmalasari.erp.common;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Allows at most {@code max} attempts per key within a sliding {@code window}.
 * {@link #tryAcquire} checks and counts in one atomic step (inside
 * {@link ConcurrentHashMap#compute}), so many parallel requests cannot all slip
 * through between the check and the count.
 *
 * <p>Kept in memory, so it limits per application instance. With several instances,
 * {@link RedisSlidingWindowLimiter} shares the count between them.
 */
public class SlidingWindowLimiter implements RateLimiter {

    private final int max;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Deque<Instant>> attempts = new ConcurrentHashMap<>();

    public SlidingWindowLimiter(int max, Duration window, Clock clock) {
        if (max < 1) {
            throw new IllegalArgumentException("max must be at least 1");
        }
        this.max = max;
        this.window = window;
        this.clock = clock;
    }

    @Override
    public boolean tryAcquire(String key) {
        Instant now = clock.instant();
        boolean[] allowed = { false };
        attempts.compute(key, (k, times) -> {
            Deque<Instant> recent = times == null ? new ArrayDeque<>() : prune(times, now);
            if (recent.size() < max) {
                recent.addLast(now);
                allowed[0] = true;
            }
            return recent.isEmpty() ? null : recent;
        });
        return allowed[0];
    }

    @Override
    public void release(String key) {
        attempts.computeIfPresent(key, (k, times) -> {
            times.pollLast();
            return times.isEmpty() ? null : times;
        });
    }

    @Override
    public void reset(String key) {
        attempts.remove(key);
    }

    public Duration window() {
        return window;
    }

    private Deque<Instant> prune(Deque<Instant> times, Instant now) {
        Instant oldestAllowed = now.minus(window);
        while (!times.isEmpty() && !times.peekFirst().isAfter(oldestAllowed)) {
            times.removeFirst();
        }
        return times;
    }
}

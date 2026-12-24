package io.github.novitanurmalasari.erp.common;

import java.time.Duration;

/** Creates rate limiters in the configured store: in memory (one instance) or Redis (shared). */
@FunctionalInterface
public interface RateLimiters {

    /** @param name distinguishes limiters that share a store, e.g. "login-email" */
    RateLimiter create(String name, int max, Duration window);
}

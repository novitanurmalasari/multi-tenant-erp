package io.github.novitanurmalasari.erp.common;

/**
 * At most a fixed number of attempts per key within a sliding window. Checking and counting
 * are one atomic step in every implementation, so parallel requests cannot slip through
 * between the two.
 */
public interface RateLimiter {

    /** Counts an attempt, or returns false (counting nothing) if the key is over its limit. */
    boolean tryAcquire(String key);

    /** Takes back the latest counted attempt, for an attempt that turned out not to count. */
    void release(String key);

    /** Forgets every attempt of the key. */
    void reset(String key);
}

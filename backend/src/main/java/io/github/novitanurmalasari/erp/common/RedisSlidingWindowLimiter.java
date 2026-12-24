package io.github.novitanurmalasari.erp.common;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

/**
 * The same sliding window as {@link SlidingWindowLimiter}, kept in Redis so that every
 * instance of the backend shares one count. Each key is a sorted set of attempt times;
 * the check and the count run as one Lua script, which Redis executes atomically, so
 * parallel requests on different instances cannot slip through either.
 */
public class RedisSlidingWindowLimiter implements RateLimiter {

    /** KEYS[1] = set; ARGV = now (ms), window (ms), max, unique member. Returns 1 if counted. */
    private static final RedisScript<Long> ACQUIRE = RedisScript.of("""
            redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', tonumber(ARGV[1]) - tonumber(ARGV[2]))
            if redis.call('ZCARD', KEYS[1]) < tonumber(ARGV[3]) then
              redis.call('ZADD', KEYS[1], ARGV[1], ARGV[4])
              redis.call('PEXPIRE', KEYS[1], ARGV[2])
              return 1
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;
    private final String prefix;
    private final int max;
    private final Duration window;
    private final Clock clock;

    public RedisSlidingWindowLimiter(StringRedisTemplate redis, String name, int max, Duration window, Clock clock) {
        if (max < 1) {
            throw new IllegalArgumentException("max must be at least 1");
        }
        this.redis = redis;
        this.prefix = "erp:rate-limit:" + name + ":";
        this.max = max;
        this.window = window;
        this.clock = clock;
    }

    @Override
    public boolean tryAcquire(String key) {
        // instant(), not millis(): the app clock ticks in microseconds, and the JDK's TickClock.millis()
        // divides by its tick in whole milliseconds, which is zero for a sub-millisecond tick.
        long now = clock.instant().toEpochMilli();
        Long counted = redis.execute(ACQUIRE, List.of(prefix + key), Long.toString(now),
                Long.toString(window.toMillis()), Integer.toString(max), now + ":" + UUID.randomUUID());
        return counted != null && counted == 1L;
    }

    @Override
    public void release(String key) {
        redis.opsForZSet().popMax(prefix + key);
    }

    @Override
    public void reset(String key) {
        redis.delete(prefix + key);
    }
}

package io.github.novitanurmalasari.erp.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** The shared (Redis) limiter behaves like the in-memory one, against a real Redis. */
@Testcontainers
class RedisSlidingWindowLimiterTests {

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    private static LettuceConnectionFactory connections;
    private static StringRedisTemplate redis;

    private final MutableClock clock = new MutableClock(Instant.parse("2026-01-01T08:00:00Z"));

    @BeforeAll
    static void connect() {
        connections = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration(REDIS.getHost(), REDIS.getMappedPort(6379)));
        connections.afterPropertiesSet();
        connections.start();
        redis = new StringRedisTemplate(connections);
    }

    @AfterAll
    static void disconnect() {
        connections.destroy();
    }

    private RedisSlidingWindowLimiter limiter(String name, int max) {
        return new RedisSlidingWindowLimiter(redis, name + "-" + System.nanoTime(), max, Duration.ofMinutes(15), clock);
    }

    @Test
    void allowsUpToTheLimitWithinTheWindowThenSlides() {
        RedisSlidingWindowLimiter limiter = limiter("slide", 3);
        assertThat(limiter.tryAcquire("ana")).isTrue();
        clock.advance(Duration.ofMinutes(5));
        assertThat(limiter.tryAcquire("ana")).isTrue();
        assertThat(limiter.tryAcquire("ana")).isTrue();
        assertThat(limiter.tryAcquire("ana")).isFalse();
        assertThat(limiter.tryAcquire("budi")).isTrue();

        clock.advance(Duration.ofMinutes(10)); // the first attempt leaves the window
        assertThat(limiter.tryAcquire("ana")).isTrue();
        assertThat(limiter.tryAcquire("ana")).isFalse();
    }

    @Test
    void worksWithTheApplicationClockThatTicksInMicroseconds() {
        // Regression: TickClock.millis() divides by zero for a sub-millisecond tick, which
        // turned every sign-in into a 500 once the Redis store was switched on.
        Clock appClock = Clock.tick(Clock.systemUTC(), Duration.ofNanos(1_000));
        RedisSlidingWindowLimiter limiter =
                new RedisSlidingWindowLimiter(redis, "app-clock-" + System.nanoTime(), 1, Duration.ofMinutes(1), appClock);
        assertThat(limiter.tryAcquire("ana")).isTrue();
        assertThat(limiter.tryAcquire("ana")).isFalse();
    }

    @Test
    void releaseGivesBackOneAttemptAndResetForgetsAll() {
        RedisSlidingWindowLimiter limiter = limiter("release", 2);
        limiter.tryAcquire("ana");
        limiter.tryAcquire("ana");
        limiter.release("ana");
        assertThat(limiter.tryAcquire("ana")).isTrue();
        assertThat(limiter.tryAcquire("ana")).isFalse();
        limiter.reset("ana");
        assertThat(limiter.tryAcquire("ana")).isTrue();
    }

    @Test
    void limitersWithDifferentNamesDoNotShareCounts() {
        RedisSlidingWindowLimiter logins = limiter("logins", 1);
        RedisSlidingWindowLimiter signups = limiter("signups", 1);
        assertThat(logins.tryAcquire("10.0.0.1")).isTrue();
        assertThat(signups.tryAcquire("10.0.0.1")).isTrue();
    }

    /** As if many backend instances checked at once: the Lua script lets exactly the limit through. */
    @Test
    void parallelAttemptsCannotExceedTheLimit() throws Exception {
        RedisSlidingWindowLimiter limiter = limiter("parallel", 7);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(32)) {
            for (int i = 0; i < 200; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return limiter.tryAcquire("target");
                }));
            }
            start.countDown();
            int allowed = 0;
            for (Future<Boolean> result : results) {
                allowed += result.get() ? 1 : 0;
            }
            assertThat(allowed).isEqualTo(7);
        }
    }

    @Test
    void keysExpireWithTheWindowSoRedisDoesNotFillUp() {
        RedisSlidingWindowLimiter limiter = new RedisSlidingWindowLimiter(redis, "expiry", 3, Duration.ofMinutes(15),
                clock);
        limiter.tryAcquire("temporary");
        Long ttl = redis.getExpire("erp:rate-limit:expiry:temporary");
        assertThat(ttl).isBetween(1L, 15 * 60L);
    }
}

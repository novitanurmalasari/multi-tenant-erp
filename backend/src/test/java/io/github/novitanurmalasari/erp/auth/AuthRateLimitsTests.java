package io.github.novitanurmalasari.erp.auth;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;

import io.github.novitanurmalasari.erp.common.BusinessException;
import io.github.novitanurmalasari.erp.common.MutableClock;
import io.github.novitanurmalasari.erp.common.SlidingWindowLimiter;
import org.junit.jupiter.api.Test;

class AuthRateLimitsTests {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-01-01T08:00:00Z"));
    private final AuthRateLimits limits = new AuthRateLimits(
            new RateLimitProperties(3, 5, 2, 2, RateLimitProperties.Store.MEMORY),
            (name, max, window) -> new SlidingWindowLimiter(max, window, clock));

    @Test
    void wrongPasswordsLockTheEmailUntilTheWindowPasses() {
        for (int i = 0; i < 3; i++) {
            limits.startLogin("Ana@Example.com", "10.0.0.1");
        }
        assertTooMany(() -> limits.startLogin("ana@example.com", "10.0.0.2"));
        clock.advance(Duration.ofMinutes(15));
        assertThatCode(() -> limits.startLogin("ana@example.com", "10.0.0.1")).doesNotThrowAnyException();
    }

    @Test
    void aCorrectPasswordClearsTheEmailButOnlyItsOwnAttemptAtTheAddress() {
        limits.startLogin("ana@example.com", "10.0.0.9");
        limits.startLogin("ana@example.com", "10.0.0.9");
        limits.startLogin("ana@example.com", "10.0.0.9");
        limits.loginSucceeded("ana@example.com", "10.0.0.9");
        assertThatCode(() -> limits.startLogin("ana@example.com", "10.0.0.9")).doesNotThrowAnyException();
    }

    @Test
    void oneAddressTryingManyEmailsIsStopped() {
        for (int i = 0; i < 5; i++) {
            limits.startLogin("user" + i + "@example.com", "10.0.0.3");
        }
        assertTooMany(() -> limits.startLogin("other@example.com", "10.0.0.3"));
        // The refused attempt is not counted against the e-mail.
        assertThatCode(() -> limits.startLogin("other@example.com", "10.0.0.4")).doesNotThrowAnyException();
    }

    @Test
    void signUpsArePerAddressPerHour() {
        limits.startSignup("10.0.0.5");
        limits.startSignup("10.0.0.5");
        assertTooMany(() -> limits.startSignup("10.0.0.5"));
        assertThatCode(() -> limits.startSignup("10.0.0.6")).doesNotThrowAnyException();
        clock.advance(Duration.ofHours(1));
        assertThatCode(() -> limits.startSignup("10.0.0.5")).doesNotThrowAnyException();
    }

    @Test
    void resetLinksAreLimitedPerEmailAndPerAddress() {
        limits.startPasswordReset("ana@example.com", "10.0.0.7");
        limits.startPasswordReset("ANA@example.com", "10.0.0.8");
        assertTooMany(() -> limits.startPasswordReset("ana@example.com", "10.0.0.9"));
        // The refused request did not use up the address.
        limits.startPasswordReset("budi@example.com", "10.0.0.9");
        limits.startPasswordReset("cici@example.com", "10.0.0.9");
        assertTooMany(() -> limits.startPasswordReset("dodi@example.com", "10.0.0.9"));
    }

    private static void assertTooMany(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class,
                e -> org.assertj.core.api.Assertions.assertThat(e.status().value()).isEqualTo(429));
    }
}

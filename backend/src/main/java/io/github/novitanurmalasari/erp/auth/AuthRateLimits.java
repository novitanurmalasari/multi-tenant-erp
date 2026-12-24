package io.github.novitanurmalasari.erp.auth;

import java.time.Duration;

import io.github.novitanurmalasari.erp.common.BusinessException;
import io.github.novitanurmalasari.erp.common.RateLimiter;
import io.github.novitanurmalasari.erp.common.RateLimiters;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Brakes on password guessing, sign-up flooding and mail-bombing. Every sign-in attempt counts
 * as a failure from the moment it starts (atomically), and only a correct password takes it
 * back, so parallel guesses cannot get past the limit.
 */
@Component
class AuthRateLimits {

    private final RateLimiter perEmail;
    private final RateLimiter perIp;
    private final RateLimiter signups;
    private final RateLimiter passwordResets;

    AuthRateLimits(RateLimitProperties properties, RateLimiters limiters) {
        this.perEmail = limiters.create("login-email", properties.loginFailuresPerEmail(), Duration.ofMinutes(15));
        this.perIp = limiters.create("login-ip", properties.loginFailuresPerIp(), Duration.ofMinutes(15));
        this.signups = limiters.create("signup-ip", properties.signupsPerIp(), Duration.ofHours(1));
        this.passwordResets = limiters.create("password-reset", properties.passwordResetsPerHour(), Duration.ofHours(1));
    }

    /** Counts the attempt for the e-mail and the address, or refuses it if either is over its limit. */
    void startLogin(String email, String ip) {
        String emailKey = normalise(email);
        if (!perEmail.tryAcquire(emailKey)) {
            throw tooMany("Too many failed sign-ins for this e-mail. Try again in 15 minutes.");
        }
        if (!perIp.tryAcquire(ip)) {
            perEmail.release(emailKey);
            throw tooMany("Too many failed sign-ins from your network. Try again in 15 minutes.");
        }
    }

    /** The password was right: the attempt does not count against the e-mail or the address. */
    void loginSucceeded(String email, String ip) {
        perEmail.reset(normalise(email));
        perIp.release(ip);
    }

    void startSignup(String ip) {
        if (!signups.tryAcquire(ip)) {
            throw tooMany("Too many new companies from your network. Try again in an hour.");
        }
    }

    /** Limits reset links per address and per e-mail, so nobody's inbox can be flooded. */
    void startPasswordReset(String email, String ip) {
        if (!passwordResets.tryAcquire("ip:" + ip)) {
            throw tooMany("Too many reset requests from your network. Try again in an hour.");
        }
        if (!passwordResets.tryAcquire("email:" + normalise(email))) {
            passwordResets.release("ip:" + ip);
            throw tooMany("Too many reset requests for this e-mail. Try again in an hour.");
        }
    }

    private static String normalise(String email) {
        return email.strip().toLowerCase();
    }

    private static BusinessException tooMany(String message) {
        return new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS", message);
    }
}

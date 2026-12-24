package io.github.novitanurmalasari.erp.auth;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import io.github.novitanurmalasari.erp.common.SecureTokens;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * One-time links for setting a password: invitations and password resets. A link works once,
 * until it expires, and only the newest link of a user works.
 */
@Component
class AccountTokens {

    enum Purpose {
        INVITATION(Duration.ofHours(72)), PASSWORD_RESET(Duration.ofHours(1));

        private final Duration validity;

        Purpose(Duration validity) {
            this.validity = validity;
        }

        Duration validity() {
            return validity;
        }
    }

    record Pending(UUID userId, Purpose purpose) {
    }

    private final JdbcTemplate jdbc;
    private final Clock clock;

    AccountTokens(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Creates a link token for the user and makes their earlier links stop working. */
    String issue(UUID userId, Purpose purpose) {
        Instant now = clock.instant();
        invalidateAll(userId);
        String token = SecureTokens.generate();
        jdbc.update("""
                INSERT INTO public.account_tokens (id, user_id, purpose, token_hash, created_at, expires_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), userId, purpose.name(), SecureTokens.hash(token), Timestamp.from(now),
                Timestamp.from(now.plus(purpose.validity())));
        return token;
    }

    /** The unused, unexpired link with this token, without using it up. */
    Optional<Pending> find(String token) {
        List<Pending> found = jdbc.query("""
                SELECT user_id, purpose FROM public.account_tokens
                WHERE token_hash = ? AND used_at IS NULL AND expires_at > ?
                """, (rs, row) -> new Pending(rs.getObject(1, UUID.class), Purpose.valueOf(rs.getString(2))),
                SecureTokens.hash(token), Timestamp.from(clock.instant()));
        return found.stream().findFirst();
    }

    /**
     * Uses the link up, in the caller's transaction. One UPDATE checks and marks it, so of two
     * requests with the same link only one succeeds: the other finds it used and gets false.
     */
    boolean consume(String token) {
        Timestamp now = Timestamp.from(clock.instant());
        return jdbc.update("""
                UPDATE public.account_tokens SET used_at = ?
                WHERE token_hash = ? AND used_at IS NULL AND expires_at > ?
                """, now, SecureTokens.hash(token), now) == 1;
    }

    void invalidateAll(UUID userId) {
        jdbc.update("UPDATE public.account_tokens SET used_at = ? WHERE user_id = ? AND used_at IS NULL",
                Timestamp.from(clock.instant()), userId);
    }
}

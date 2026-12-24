package io.github.novitanurmalasari.erp.auth;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.github.novitanurmalasari.erp.common.SecureTokens;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Refresh tokens with rotation: every refresh uses the token up and hands out a new one of the
 * same family. If a used token comes back, someone has a copy (a stolen cookie), so the whole
 * family is revoked and both the thief and the user must sign in again.
 *
 * <p>Two tabs that refresh at the same moment send the same token; the second one is not
 * theft. A token used within the last {@link #GRACE} is therefore only refused, without
 * revoking: by then the browser already holds the new cookie, and the tab simply retries.
 */
@Component
class RefreshTokens {

    static final Duration GRACE = Duration.ofSeconds(30);

    sealed interface Result {
    }

    record Rotated(UUID userId, UUID familyId, int sessionVersion) implements Result {
    }

    /** Used a moment ago by a parallel request: retry with the newer cookie. */
    record Superseded() implements Result {
    }

    /** Unknown, expired, revoked, or reused (the family has now been revoked). */
    record Rejected(boolean reuseDetected) implements Result {
    }

    private record Found(UUID familyId, Timestamp usedAt, Timestamp revokedAt, Timestamp expiresAt) {
    }

    private final JdbcTemplate jdbc;
    private final JwtProperties properties;
    private final Clock clock;

    RefreshTokens(JdbcTemplate jdbc, JwtProperties properties, Clock clock) {
        this.jdbc = jdbc;
        this.properties = properties;
        this.clock = clock;
    }

    /** @param familyId null for a new sign-in, else the family of the token being rotated */
    String issue(AppUser user, UUID familyId) {
        Instant now = clock.instant();
        String token = SecureTokens.generate();
        jdbc.update("""
                INSERT INTO public.refresh_tokens
                    (id, user_id, family_id, token_hash, session_version, created_at, expires_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), user.getId(), familyId == null ? UUID.randomUUID() : familyId,
                SecureTokens.hash(token), user.getSessionVersion(), Timestamp.from(now),
                Timestamp.from(now.plus(properties.refreshTtl())));
        return token;
    }

    /** Uses the token up (one atomic UPDATE, so it works only once) or says why it cannot be used. */
    Result rotate(String token) {
        Timestamp now = Timestamp.from(clock.instant());
        String hash = SecureTokens.hash(token);
        List<Rotated> rotated = jdbc.query("""
                UPDATE public.refresh_tokens SET used_at = ?
                WHERE token_hash = ? AND used_at IS NULL AND revoked_at IS NULL AND expires_at > ?
                RETURNING user_id, family_id, session_version
                """, (rs, row) -> new Rotated(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getInt(3)),
                now, hash, now);
        if (!rotated.isEmpty()) {
            return rotated.getFirst();
        }
        List<Found> found = jdbc.query("""
                SELECT family_id, used_at, revoked_at, expires_at FROM public.refresh_tokens WHERE token_hash = ?
                """, (rs, row) -> new Found(rs.getObject(1, UUID.class), rs.getTimestamp(2), rs.getTimestamp(3),
                rs.getTimestamp(4)), hash);
        if (found.isEmpty()) {
            return new Rejected(false);
        }
        Found existing = found.getFirst();
        if (existing.revokedAt() != null || !existing.expiresAt().after(now)) {
            return new Rejected(false);
        }
        // Used before, and not revoked: a parallel refresh a moment ago, or a stolen copy.
        if (existing.usedAt().toInstant().isAfter(now.toInstant().minus(GRACE))) {
            return new Superseded();
        }
        revokeFamily(existing.familyId());
        return new Rejected(true);
    }

    void revokeFamily(UUID familyId) {
        jdbc.update("UPDATE public.refresh_tokens SET revoked_at = ? WHERE family_id = ? AND revoked_at IS NULL",
                Timestamp.from(clock.instant()), familyId);
    }

    /** Sign-out: revokes the family of the given token, if it is one. */
    void revoke(String token) {
        jdbc.query("SELECT family_id FROM public.refresh_tokens WHERE token_hash = ?",
                (rs, row) -> rs.getObject(1, UUID.class), SecureTokens.hash(token)).forEach(this::revokeFamily);
    }

    /** Ends every browser session of the user, e.g. after a password change. */
    void revokeAll(UUID userId) {
        jdbc.update("UPDATE public.refresh_tokens SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL",
                Timestamp.from(clock.instant()), userId);
    }
}

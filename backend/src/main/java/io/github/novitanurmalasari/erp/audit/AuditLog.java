package io.github.novitanurmalasari.erp.audit;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.UUID;

import io.github.novitanurmalasari.erp.common.ClientIp;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Writes audit events to public.audit_events (schema named explicitly, since the
 * connection may point at a company schema).
 */
@Component
public class AuditLog {

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final TransactionTemplate separate;

    AuditLog(JdbcTemplate jdbc, Clock clock, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.separate = new TransactionTemplate(transactionManager);
        this.separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * Records an action of the signed-in user inside the current transaction: if the action
     * rolls back, so does its event, and the log never claims something that did not happen.
     */
    public void record(AuditAction action, UUID tenantId, String target) {
        insert(action, tenantId, actorId(), actorName(), target);
    }

    /** Like {@link #record}, for an actor who is not signed in, such as a user opening an invitation link. */
    public void recordAs(AuditAction action, UUID tenantId, UUID actorId, String actorName, String target) {
        insert(action, tenantId, actorId, actorName, target);
    }

    /**
     * Records an event that must stay even though the request fails afterwards, such as a
     * failed sign-in, in a transaction of its own. The actor is given, as nobody is signed in.
     */
    public void recordSeparately(AuditAction action, UUID tenantId, UUID actorId, String actorName, String target) {
        separate.executeWithoutResult(status -> insert(action, tenantId, actorId, actorName, target));
    }

    private void insert(AuditAction action, UUID tenantId, UUID actorId, String actorName, String target) {
        jdbc.update("""
                INSERT INTO public.audit_events (id, occurred_at, tenant_id, actor_id, actor_name, action, target, ip)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), Timestamp.from(clock.instant()), tenantId, actorId, truncate(actorName, 254),
                action.name(), truncate(target, 300), truncate(ClientIp.current(), 45));
    }

    private static UUID actorId() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt) {
            try {
                return UUID.fromString(jwt.getToken().getSubject());
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
        return null;
    }

    private static String actorName() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt) {
            return jwt.getToken().getClaimAsString("name");
        }
        return "system";
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}

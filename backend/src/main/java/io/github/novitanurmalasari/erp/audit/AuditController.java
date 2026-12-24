package io.github.novitanurmalasari.erp.audit;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.github.novitanurmalasari.erp.tenant.CurrentTenant;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Read-only views of the audit log. Who may call which is set in SecurityConfig. */
@RestController
@Tag(name = "Audit log")
class AuditController {

    private static final int MAX_LIMIT = 200;

    private final JdbcTemplate jdbc;

    AuditController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    record AuditEvent(Instant occurredAt, UUID tenantId, String companyName, String actorName, String action,
            String target, String ip) {
    }

    @GetMapping("/api/audit")
    @Operation(summary = "Newest events of the signed-in admin's company")
    List<AuditEvent> companyEvents(@RequestParam(defaultValue = "100") int limit) {
        return query("WHERE e.tenant_id = ?", CurrentTenant.require(), limit);
    }

    @GetMapping("/api/platform/audit")
    @Operation(summary = "Newest events of the whole platform, optionally of one company")
    List<AuditEvent> platformEvents(@RequestParam(required = false) UUID tenantId,
            @RequestParam(defaultValue = "100") int limit) {
        return tenantId == null ? query("", null, limit) : query("WHERE e.tenant_id = ?", tenantId, limit);
    }

    private List<AuditEvent> query(String where, UUID tenantId, int limit) {
        int rows = Math.clamp(limit, 1, MAX_LIMIT);
        String sql = """
                SELECT e.occurred_at, e.tenant_id, t.name, e.actor_name, e.action, e.target, e.ip
                FROM public.audit_events e LEFT JOIN public.tenants t ON t.id = e.tenant_id
                %s ORDER BY e.occurred_at DESC LIMIT %d
                """.formatted(where, rows);
        Object[] args = tenantId == null ? new Object[0] : new Object[] { tenantId };
        return jdbc.query(sql, (rs, row) -> new AuditEvent(rs.getTimestamp(1).toInstant(),
                rs.getObject(2, UUID.class), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6),
                rs.getString(7)), args);
    }
}

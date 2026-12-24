package io.github.novitanurmalasari.erp.tenant;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Read access to the company record for the business modules, which must not depend on the
 * auth module where companies are managed.
 */
@Component
public class Companies {

    private final JdbcTemplate jdbc;

    Companies(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public String name(UUID tenantId) {
        return jdbc.queryForObject("SELECT name FROM public.tenants WHERE id = ?", String.class, tenantId);
    }
}

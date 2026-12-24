package io.github.novitanurmalasari.erp.tenant;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Every company keeps its business data in its own PostgreSQL schema, named after its
 * id: tenant_0f8fad5bd9cb469fa16570867728950e. The name is derived, never taken from
 * user input, and checked against a strict pattern before it reaches SQL.
 */
public final class TenantSchema {

    /** Shared schema with the tenants and users tables. Holds no business data. */
    public static final String CONTROL = "public";

    private static final Pattern NAME = Pattern.compile("tenant_[0-9a-f]{32}");

    private TenantSchema() {
    }

    public static String nameFor(UUID tenantId) {
        return requireValid("tenant_" + tenantId.toString().replace("-", ""));
    }

    static String requireValid(String schema) {
        if (!CONTROL.equals(schema) && !NAME.matcher(schema).matches()) {
            throw new IllegalArgumentException("Not a tenant schema: " + schema);
        }
        return schema;
    }
}

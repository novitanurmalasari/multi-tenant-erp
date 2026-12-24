package io.github.novitanurmalasari.erp.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TenantSchemaNameTests {

    @Test
    void isDerivedFromTheCompanyId() {
        UUID id = UUID.fromString("9b0466a4-1c2d-4e5f-8a9b-0c1d2e3f4a5b");
        assertThat(TenantSchema.nameFor(id)).isEqualTo("tenant_9b0466a41c2d4e5f8a9b0c1d2e3f4a5b");
        assertThat(TenantSchema.requireValid("public")).isEqualTo("public");
    }

    /** Anything that is not exactly tenant_ + 32 hex digits never reaches SQL. */
    @ParameterizedTest
    @ValueSource(strings = { "tenant_x\"; DROP SCHEMA public CASCADE; --", "tenant_9B0466A41C2D4E5F8A9B0C1D2E3F4A5B",
            "tenant_123", "pg_catalog", "information_schema", "tenant_9b0466a41c2d4e5f8a9b0c1d2e3f4a5b ", "" })
    void anythingElseIsRefused(String schema) {
        assertThatThrownBy(() -> TenantSchema.requireValid(schema)).isInstanceOf(IllegalArgumentException.class);
    }
}

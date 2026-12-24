package io.github.novitanurmalasari.erp.tenant;

import java.util.List;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationInfoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Creates and migrates the per-company schemas. The control schema is migrated by
 * Spring Boot's own Flyway (db/control); every tenant schema gets the files in
 * db/tenant, with its own flyway_schema_history table.
 */
@Component
public class TenantSchemas implements SmartInitializingSingleton {

    static final String LOCATION = "classpath:db/tenant";
    private static final Logger log = LoggerFactory.getLogger(TenantSchemas.class);

    private final DataSource dataSource;
    private final JdbcTemplate jdbc;

    TenantSchemas(DataSource dataSource, JdbcTemplate jdbc) {
        this.dataSource = dataSource;
        this.jdbc = jdbc;
    }

    /** Creates the schema of a new company and builds its tables. */
    public String create(UUID tenantId) {
        String schema = TenantSchema.nameFor(tenantId);
        migrate(schema);
        return schema;
    }

    /** Removes a schema again, e.g. when the sign-up that created it failed. */
    public void drop(UUID tenantId) {
        jdbc.execute("DROP SCHEMA IF EXISTS \"" + TenantSchema.nameFor(tenantId) + "\" CASCADE");
    }

    /** Migration state of one company schema, for the platform admin. */
    public record MigrationState(String version, int pending) {
    }

    public MigrationState migrationState(String schema) {
        MigrationInfoService info = flyway(schema).info();
        MigrationInfo current = info.current();
        return new MigrationState(current == null || current.getVersion() == null ? null
                : current.getVersion().getVersion(), info.pending().length);
    }

    /**
     * At startup, brings every existing company schema up to the latest version, so a
     * new migration file reaches all tenants. Runs before the app takes requests.
     */
    @Override
    public void afterSingletonsInstantiated() {
        List<String> schemas = jdbc.queryForList("SELECT schema_name FROM public.tenants ORDER BY created_at",
                String.class);
        schemas.forEach(this::migrate);
        log.info("Tenant schemas up to date: {}", schemas.size());
    }

    private void migrate(String schema) {
        flyway(schema).migrate();
    }

    private Flyway flyway(String schema) {
        return Flyway.configure()
                .dataSource(dataSource)
                .locations(LOCATION)
                .schemas(TenantSchema.requireValid(schema))
                .createSchemas(true)
                .load();
    }
}

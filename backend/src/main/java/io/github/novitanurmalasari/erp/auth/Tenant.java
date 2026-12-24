package io.github.novitanurmalasari.erp.auth;

import java.time.Instant;
import java.util.UUID;

import io.github.novitanurmalasari.erp.tenant.TenantSchema;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "tenants", schema = TenantSchema.CONTROL)
public class Tenant {

    @Id
    private UUID id;

    @Column(nullable = false, length = 150)
    private String name;

    /** The PostgreSQL schema that holds this company's data. */
    @Column(name = "schema_name", nullable = false, updatable = false, length = 63)
    private String schemaName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TenantStatus status;

    @Column(name = "status_changed_at")
    private Instant statusChangedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Tenant() {
        // for JPA
    }

    public Tenant(String name, Instant now) {
        this.id = UUID.randomUUID();
        this.name = name;
        this.schemaName = TenantSchema.nameFor(id);
        this.status = TenantStatus.ACTIVE;
        this.createdAt = now;
    }

    public void changeStatus(TenantStatus newStatus, Instant now) {
        if (status != newStatus) {
            status = newStatus;
            statusChangedAt = now;
        }
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getSchemaName() {
        return schemaName;
    }

    public TenantStatus getStatus() {
        return status;
    }

    public Instant getStatusChangedAt() {
        return statusChangedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

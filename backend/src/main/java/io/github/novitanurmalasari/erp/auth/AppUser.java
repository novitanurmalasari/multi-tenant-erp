package io.github.novitanurmalasari.erp.auth;

import java.time.Instant;
import java.util.UUID;

import io.github.novitanurmalasari.erp.tenant.TenantSchema;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "users", schema = TenantSchema.CONTROL)
public class AppUser {

    @Id
    private UUID id;

    /** The user's company; null only for a SUPER_ADMIN, who belongs to none. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id")
    private Tenant tenant;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Column(nullable = false, length = 254)
    private String email;

    /** Null while the user has not accepted their invitation yet. */
    @Column(name = "password_hash", length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(nullable = false)
    private boolean active;

    /** Copied into every token; raising it makes all tokens issued before invalid. */
    @Column(name = "session_version", nullable = false)
    private int sessionVersion;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AppUser() {
        // for JPA
    }

    /**
     * A user of a company. Without a password hash the user is invited: they choose their
     * password through the link in their invitation e-mail and cannot sign in before.
     */
    public AppUser(Tenant tenant, String fullName, String email, String passwordHash, Role role, Instant now) {
        if (tenant == null || !role.isCompanyRole()) {
            throw new IllegalArgumentException("A company user needs a company and a company role");
        }
        this.id = UUID.randomUUID();
        this.tenant = tenant;
        this.fullName = fullName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.active = true;
        this.createdAt = now;
    }

    private AppUser(String fullName, String email, String passwordHash, Instant now) {
        this.id = UUID.randomUUID();
        this.fullName = fullName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = Role.SUPER_ADMIN;
        this.active = true;
        this.createdAt = now;
    }

    public static AppUser platformAdmin(String fullName, String email, String passwordHash, Instant now) {
        return new AppUser(fullName, email, passwordHash, now);
    }

    /** Sets a new password (also the first one of an invited user) and ends every session. */
    public void changePassword(String newHash, Instant now) {
        if (newHash == null) {
            throw new IllegalArgumentException("A password hash is required");
        }
        passwordHash = newHash;
        endSessions(now);
    }

    /** A new role only takes effect with a new token, so current sessions end. */
    public void changeRole(Role newRole, Instant now) {
        if (!newRole.isCompanyRole() || !role.isCompanyRole()) {
            throw new IllegalArgumentException("Only company roles can be changed");
        }
        if (role != newRole) {
            role = newRole;
            endSessions(now);
        }
    }

    public void changeActive(boolean newActive, Instant now) {
        if (active != newActive) {
            active = newActive;
            endSessions(now);
        }
    }

    private void endSessions(Instant now) {
        sessionVersion++;
    }

    public UUID getId() {
        return id;
    }

    public Tenant getTenant() {
        return tenant;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public boolean isActive() {
        return active;
    }

    /** Invited but has not chosen a password yet. */
    public boolean isInvited() {
        return passwordHash == null;
    }

    public int getSessionVersion() {
        return sessionVersion;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

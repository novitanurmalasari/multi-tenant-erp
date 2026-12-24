package io.github.novitanurmalasari.erp.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class AppUserTests {

    private static final Instant NOW = Instant.parse("2026-01-01T08:00:00Z");
    private final Tenant company = new Tenant("Acme", NOW);

    @Test
    void everyChangeThatMustEndSessionsRaisesTheSessionVersion() {
        AppUser user = new AppUser(company, "Ana", "ana@example.com", "hash", Role.STAFF, NOW);
        assertThat(user.getSessionVersion()).isZero();

        user.changePassword("hash2", NOW);
        assertThat(user.getSessionVersion()).isEqualTo(1);

        user.changeRole(Role.ADMIN, NOW);
        user.changeActive(false, NOW);
        assertThat(user.getSessionVersion()).isEqualTo(3);
    }

    @Test
    void anInvitedUserHasNoPasswordUntilTheyChooseOne() {
        AppUser user = new AppUser(company, "Ana", "ana@example.com", null, Role.STAFF, NOW);
        assertThat(user.isInvited()).isTrue();
        assertThatThrownBy(() -> user.changePassword(null, NOW)).isInstanceOf(IllegalArgumentException.class);
        user.changePassword("chosen", NOW);
        assertThat(user.isInvited()).isFalse();
        assertThat(user.getPasswordHash()).isEqualTo("chosen");
    }

    @Test
    void changesToTheSameValueKeepSessions() {
        AppUser user = new AppUser(company, "Ana", "ana@example.com", "hash", Role.STAFF, NOW);
        user.changeRole(Role.STAFF, NOW);
        user.changeActive(true, NOW);
        assertThat(user.getSessionVersion()).isZero();
    }

    @Test
    void companyUsersNeedACompanyAndACompanyRole() {
        assertThatThrownBy(() -> new AppUser(null, "Ana", "a@example.com", "h", Role.ADMIN, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AppUser(company, "Ana", "a@example.com", "h", Role.SUPER_ADMIN, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        AppUser user = new AppUser(company, "Ana", "a@example.com", "h", Role.ADMIN, NOW);
        assertThatThrownBy(() -> user.changeRole(Role.SUPER_ADMIN, NOW)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aPlatformAdminBelongsToNoCompanyAndKeepsItsRole() {
        AppUser admin = AppUser.platformAdmin("Root", "root@example.com", "h", NOW);
        assertThat(admin.getTenant()).isNull();
        assertThat(admin.getRole()).isEqualTo(Role.SUPER_ADMIN);
        assertThatThrownBy(() -> admin.changeRole(Role.ADMIN, NOW)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aCompanyStatusChangeIsTimestampedOnlyWhenItChanges() {
        Tenant tenant = new Tenant("Shop", NOW);
        tenant.changeStatus(TenantStatus.ACTIVE, NOW.plusSeconds(5));
        assertThat(tenant.getStatusChangedAt()).isNull();
        tenant.changeStatus(TenantStatus.SUSPENDED, NOW.plusSeconds(10));
        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.SUSPENDED);
        assertThat(tenant.getStatusChangedAt()).isEqualTo(NOW.plusSeconds(10));
        assertThat(tenant.getSchemaName()).isEqualTo("tenant_" + tenant.getId().toString().replace("-", ""));
    }
}

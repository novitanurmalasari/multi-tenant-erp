package io.github.novitanurmalasari.erp.auth;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Users live in the shared control schema, not in a company schema, so the schema does not
 * separate companies here: every query for company users filters by tenant explicitly.
 */
public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    @EntityGraph(attributePaths = "tenant")
    Optional<AppUser> findByEmailIgnoreCase(String email);

    @EntityGraph(attributePaths = "tenant")
    Optional<AppUser> findWithTenantById(UUID id);

    boolean existsByEmailIgnoreCase(String email);

    @Query("select u from AppUser u where u.tenant.id = :tenantId order by u.fullName")
    List<AppUser> findCompanyUsers(@Param("tenantId") UUID tenantId);

    @Query("select u from AppUser u where u.id = :id and u.tenant.id = :tenantId")
    Optional<AppUser> findCompanyUser(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    @Query("""
            select count(u) from AppUser u
            where u.tenant.id = :tenantId and u.active = true
              and u.role = io.github.novitanurmalasari.erp.auth.Role.ADMIN and u.id <> :except
            """)
    long countOtherActiveAdmins(@Param("tenantId") UUID tenantId, @Param("except") UUID except);

    @Query("select u.tenant.id as tenantId, count(u) as users from AppUser u where u.tenant is not null group by u.tenant.id")
    List<UserCount> countByTenant();

    void deleteByTenantId(UUID tenantId);

    interface UserCount {
        UUID getTenantId();

        long getUsers();
    }
}

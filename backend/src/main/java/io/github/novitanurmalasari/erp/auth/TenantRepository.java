package io.github.novitanurmalasari.erp.auth;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TenantRepository extends JpaRepository<Tenant, UUID> {

    List<Tenant> findAllByOrderByCreatedAtDesc();

    /**
     * Locks the company row. Used as a mutex for changes that must see each other, such as
     * two admins demoting each other at the same moment, or a status change.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Tenant t where t.id = :id")
    Optional<Tenant> lockById(@Param("id") UUID id);
}

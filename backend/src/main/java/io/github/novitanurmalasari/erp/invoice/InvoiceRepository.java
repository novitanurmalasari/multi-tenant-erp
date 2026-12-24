package io.github.novitanurmalasari.erp.invoice;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {

    // Products are deliberately not fetched here: issuing and voiding must read them
    // through ProductRepository.lockAll, and an already loaded copy would be stale.
    @EntityGraph(attributePaths = {"customer", "lines"})
    Optional<Invoice> findWithLinesById(UUID id);

    /**
     * Locks the invoice row. Every status change (issue, pay, void, delete) takes this lock
     * first, so two clicks on "Issue", or "Issue" and "Void" at the same moment, run one
     * after the other: the second sees the first one's result and is refused cleanly.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id")
    Optional<Invoice> lockById(@Param("id") UUID id);

    @Query(value = """
            select i from Invoice i join fetch i.customer c
            where (:status is null or i.status = :status)
              and (lower(coalesce(i.number, '')) like lower(concat('%', :search, '%'))
                   or lower(c.name) like lower(concat('%', :search, '%')))
            """, countQuery = """
            select count(i) from Invoice i join i.customer c
            where (:status is null or i.status = :status)
              and (lower(coalesce(i.number, '')) like lower(concat('%', :search, '%'))
                   or lower(c.name) like lower(concat('%', :search, '%')))
            """)
    Page<Invoice> search(@Param("status") InvoiceStatus status, @Param("search") String search, Pageable pageable);

    @Query("select i.status as status, count(i) as count, coalesce(sum(i.total), 0) as amount from Invoice i group by i.status")
    List<StatusTotal> totalsByStatus();

    @Query("select count(i) from Invoice i where i.status = io.github.novitanurmalasari.erp.invoice.InvoiceStatus.ISSUED and i.dueDate < :today")
    long countOverdue(@Param("today") LocalDate today);

    @Query("select coalesce(sum(i.total), 0) from Invoice i where i.status = io.github.novitanurmalasari.erp.invoice.InvoiceStatus.PAID and i.paidAt >= :since")
    java.math.BigDecimal paidSince(@Param("since") Instant since);

    interface StatusTotal {
        InvoiceStatus getStatus();

        long getCount();

        java.math.BigDecimal getAmount();
    }
}

package io.github.novitanurmalasari.erp.product;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Every query here runs in the signed-in company's schema (see SchemaPerTenantConnectionProvider). */
public interface ProductRepository extends JpaRepository<Product, UUID> {

    @Query("""
            select p from Product p
            where lower(p.name) like lower(concat('%', :search, '%'))
               or lower(p.sku) like lower(concat('%', :search, '%'))
            """)
    Page<Product> search(@Param("search") String search, Pageable pageable);

    boolean existsBySkuIgnoreCase(String sku);

    /** Locks the rows in id order, so two invoices with the same products cannot deadlock. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id in :ids order by p.id")
    List<Product> lockAll(@Param("ids") Collection<UUID> ids);

    @Query("select p from Product p where p.stockQuantity <= :threshold order by p.stockQuantity, p.name")
    List<Product> lowStock(@Param("threshold") int threshold, Pageable pageable);
}

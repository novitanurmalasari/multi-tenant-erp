package io.github.novitanurmalasari.erp.customer;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {

    @Query("""
            select c from Customer c
            where lower(c.name) like lower(concat('%', :search, '%'))
               or lower(coalesce(c.email, '')) like lower(concat('%', :search, '%'))
            """)
    Page<Customer> search(@Param("search") String search, Pageable pageable);
}

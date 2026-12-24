package io.github.novitanurmalasari.erp.invoice;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

/**
 * Gap-free invoice numbers per year, kept in each company's own schema. The upsert
 * increments the counter atomically and holds the row lock until the transaction
 * ends, so two invoices issued at the same moment can never get the same number,
 * and a rolled-back issue gives its number back.
 */
@Component
class InvoiceNumberGenerator {

    @PersistenceContext
    private EntityManager entityManager;

    /** Runs on the current transaction's connection, so in the signed-in company's schema. */
    String next(int year) {
        Number number = (Number) entityManager.createNativeQuery("""
                INSERT INTO invoice_counters (year, last_number) VALUES (?1, 1)
                ON CONFLICT (year) DO UPDATE SET last_number = invoice_counters.last_number + 1
                RETURNING last_number
                """).setParameter(1, year).getSingleResult();
        return "INV-%d-%04d".formatted(year, number.intValue());
    }
}

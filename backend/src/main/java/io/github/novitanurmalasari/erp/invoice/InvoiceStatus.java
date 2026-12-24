package io.github.novitanurmalasari.erp.invoice;

/**
 * DRAFT can be deleted; issuing takes the goods out of stock and gives the invoice
 * its number; an issued invoice is then either PAID or VOID (goods back in stock).
 */
public enum InvoiceStatus {
    DRAFT,
    ISSUED,
    PAID,
    VOID
}

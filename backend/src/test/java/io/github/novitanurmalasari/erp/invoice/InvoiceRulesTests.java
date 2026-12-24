package io.github.novitanurmalasari.erp.invoice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import io.github.novitanurmalasari.erp.common.BusinessException;
import io.github.novitanurmalasari.erp.customer.Customer;
import io.github.novitanurmalasari.erp.product.Product;
import org.junit.jupiter.api.Test;

/** The invoice's own rules, without Spring or a database. */
class InvoiceRulesTests {

    private static final Instant NOW = Instant.parse("2026-03-10T08:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-03-10");

    private final Customer customer = new Customer("PT Sinar", null, null, null, NOW);
    private final Product keyboard = new Product("KB-1", "Keyboard", new BigDecimal("649000.00"), 10, NOW);

    @Test
    void totalsAreCalculatedWithVatRoundedHalfUp() {
        Invoice invoice = draft(new BigDecimal("11"));
        invoice.addLine(keyboard, 3, new BigDecimal("649000.00"));
        invoice.addLine(keyboard, 1, new BigDecimal("0.05"));

        assertThat(invoice.getSubtotal()).isEqualByComparingTo("1947000.05");
        // 1,947,000.05 x 11 % = 214,170.0055 -> 214,170.01
        assertThat(invoice.getTaxAmount()).isEqualByComparingTo("214170.01");
        assertThat(invoice.getTotal()).isEqualByComparingTo("2161170.06");
        assertThat(invoice.getLines()).extracting(InvoiceLine::getLineNo).containsExactly(1, 2);
    }

    @Test
    void anEmptyDraftTotalsZero() {
        Invoice invoice = draft(new BigDecimal("11"));
        assertThat(invoice.getTotal()).isEqualByComparingTo("0");
    }

    @Test
    void followsTheLifecycle() {
        Invoice invoice = draft(BigDecimal.ZERO);
        invoice.issue("INV-2026-0001", TODAY, NOW);
        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.ISSUED);
        assertThat(invoice.getNumber()).isEqualTo("INV-2026-0001");
        invoice.markPaid(NOW);
        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PAID);
    }

    @Test
    void refusesChangesThatTheStatusDoesNotAllow() {
        Invoice draft = draft(BigDecimal.ZERO);
        assertInvalid(() -> draft.markPaid(NOW));
        assertInvalid(() -> draft.markVoid(NOW));

        Invoice issued = draft(BigDecimal.ZERO);
        issued.issue("INV-2026-0002", TODAY, NOW);
        assertInvalid(() -> issued.issue("INV-2026-0003", TODAY, NOW));
        assertInvalid(() -> issued.requireDraft("deleted"));

        issued.markVoid(NOW);
        assertInvalid(() -> issued.markPaid(NOW));
        assertInvalid(() -> issued.markVoid(NOW));
    }

    @Test
    void isOverdueOnlyWhenIssuedAndPastTheDueDate() {
        Invoice invoice = new Invoice(customer, TODAY.minusDays(1), BigDecimal.ZERO, null, NOW);
        assertThat(invoice.isOverdue(TODAY)).as("a draft is never overdue").isFalse();
        invoice.issue("INV-2026-0004", TODAY.minusDays(5), NOW);
        assertThat(invoice.isOverdue(TODAY)).isTrue();
        assertThat(invoice.isOverdue(TODAY.minusDays(1))).as("due today is not overdue").isFalse();
        invoice.markPaid(NOW);
        assertThat(invoice.isOverdue(TODAY)).isFalse();
    }

    private Invoice draft(BigDecimal taxRate) {
        return new Invoice(customer, TODAY.plusDays(14), taxRate, null, NOW);
    }

    private static void assertInvalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.code()).isEqualTo("INVALID_INVOICE_STATUS"));
    }
}

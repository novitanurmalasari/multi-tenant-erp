package io.github.novitanurmalasari.erp.invoice;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import io.github.novitanurmalasari.erp.invoice.InvoiceDtos.CustomerRef;
import io.github.novitanurmalasari.erp.invoice.InvoiceDtos.InvoiceResponse;
import io.github.novitanurmalasari.erp.invoice.InvoiceDtos.LineResponse;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

class InvoicePdfTests {

    private final InvoicePdf pdf = new InvoicePdf();

    @Test
    void amountsUseIndonesianNotation() {
        assertThat(InvoicePdf.money(new BigDecimal("1440780"))).isEqualTo("Rp 1.440.780,00");
        assertThat(InvoicePdf.money(new BigDecimal("142780.5"))).isEqualTo("Rp 142.780,50");
        assertThat(InvoicePdf.money(BigDecimal.ZERO)).isEqualTo("Rp 0,00");
    }

    @Test
    void aVoidedInvoiceIsMarkedVoidAndShowsItsNotes() throws IOException {
        String text = text(pdf.render(invoice(InvoiceStatus.VOID, "INV-2026-0007", "Wrong customer"), "Acme"));
        assertThat(text).contains("Acme", "Invoice INV-2026-0007", "VOID", "Notes: Wrong customer", "Tax 11 %");
    }

    @Test
    void aPaidInvoiceCarriesNoMark() throws IOException {
        String text = text(pdf.render(invoice(InvoiceStatus.PAID, "INV-2026-0008", null), "Acme"));
        assertThat(text).contains("PAID").doesNotContain("VOID", "DRAFT", "Notes:");
    }

    @Test
    void longInvoicesContinueOnMorePages() throws IOException {
        List<LineResponse> lines = java.util.stream.IntStream.rangeClosed(1, 50)
                .mapToObj(i -> new LineResponse(i, UUID.randomUUID(), "Item " + i, 1, BigDecimal.TEN, BigDecimal.TEN))
                .toList();
        InvoiceResponse invoice = new InvoiceResponse(UUID.randomUUID(), null, InvoiceStatus.DRAFT,
                new CustomerRef(UUID.randomUUID(), "Bulk Buyer"), null, LocalDate.of(2026, 3, 1), new BigDecimal("11"),
                new BigDecimal("500"), new BigDecimal("55"), new BigDecimal("555"), null, false, null, Instant.now(),
                lines);
        try (PdfReader reader = new PdfReader(pdf.render(invoice, "Acme"))) {
            assertThat(reader.getNumberOfPages()).isGreaterThan(1);
            // The table header is repeated, and the draft mark is on every page.
            assertThat(new PdfTextExtractor(reader).getTextFromPage(2)).contains("Description", "DRAFT");
        }
    }

    private static InvoiceResponse invoice(InvoiceStatus status, String number, String notes) {
        return new InvoiceResponse(UUID.randomUUID(), number, status, new CustomerRef(UUID.randomUUID(), "Budi"),
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 15), new BigDecimal("11.00"), new BigDecimal("1000.00"),
                new BigDecimal("110.00"), new BigDecimal("1110.00"), notes, false, null, Instant.now(),
                List.of(new LineResponse(1, UUID.randomUUID(), "Keyboard", 1, new BigDecimal("1000.00"),
                        new BigDecimal("1000.00"))));
    }

    private static String text(byte[] document) throws IOException {
        try (PdfReader reader = new PdfReader(document)) {
            return new PdfTextExtractor(reader).getTextFromPage(1);
        }
    }
}

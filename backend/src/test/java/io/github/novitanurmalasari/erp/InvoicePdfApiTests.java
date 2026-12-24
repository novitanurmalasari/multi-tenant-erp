package io.github.novitanurmalasari.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;

class InvoicePdfApiTests extends IntegrationTest {

    @Test
    void anIssuedInvoiceDownloadsAsAPdfWithItsNumberAndTotals() throws Exception {
        String admin = registerCompany("Toko Cetak");
        String product = createProduct(admin, "PDF-1", "649000", 10);
        String invoice = createInvoice(admin, createCustomer(admin, "PT Pelanggan Setia"), product, 2);
        String number = call(admin, postJson("/api/invoices/" + invoice + "/issue", ""), 200).get("number").asText();

        MvcResult result = download(admin, invoice);
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(result.getResponse().getContentType()).isEqualTo("application/pdf");
        assertThat(result.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION))
                .isEqualTo("attachment; filename=\"" + number + ".pdf\"");
        assertThat(result.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");

        String text = text(result.getResponse().getContentAsByteArray());
        assertThat(text).contains("Toko Cetak", "Invoice " + number, "PT Pelanggan Setia", "Product PDF-1",
                "Rp 1.298.000,00", "Rp 142.780,00", "Rp 1.440.780,00").doesNotContain("DRAFT");
    }

    @Test
    void aDraftIsMarkedAndAnotherCompanyCannotDownloadIt() throws Exception {
        String admin = registerCompany("Draft Printer");
        String product = createProduct(admin, "PDF-2", "1000", 10);
        String invoice = createInvoice(admin, createCustomer(admin, "Someone"), product, 1);

        MvcResult result = download(admin, invoice);
        assertThat(result.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION))
                .startsWith("attachment; filename=\"draft-");
        assertThat(text(result.getResponse().getContentAsByteArray())).contains("Draft invoice", "DRAFT");

        assertThat(download(registerCompany("Nosy Printer"), invoice).getResponse().getStatus()).isEqualTo(404);
    }

    private MvcResult download(String token, String invoice) throws Exception {
        return mvc.perform(get("/api/invoices/" + invoice + "/pdf").header(HttpHeaders.AUTHORIZATION,
                "Bearer " + token)).andReturn();
    }

    private static String text(byte[] pdf) throws IOException {
        try (PdfReader reader = new PdfReader(pdf)) {
            assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
            return new PdfTextExtractor(reader).getTextFromPage(1);
        }
    }
}

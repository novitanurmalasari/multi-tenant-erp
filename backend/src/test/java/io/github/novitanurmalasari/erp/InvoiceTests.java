package io.github.novitanurmalasari.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.time.LocalDate;
import java.time.ZoneOffset;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InvoiceTests extends IntegrationTest {

    private String token;
    private String customer;
    private String keyboard;
    private String mouse;

    @BeforeEach
    void company() throws Exception {
        token = registerCompany("Invoicing Co");
        customer = createCustomer(token, "PT Pelanggan");
        keyboard = createProduct(token, "KB-01", "450000", 10);
        mouse = createProduct(token, "MS-01", "125000.50", 4);
    }

    @Test
    void draftCalculatesLineTotalsTaxAndTotalWithoutTouchingStock() throws Exception {
        JsonNode invoice = call(token, postJson("/api/invoices", """
                {"customerId":"%s","dueDate":"2099-01-31","taxRate":11,"notes":"Thank you",
                 "lines":[{"productId":"%s","quantity":2},
                          {"productId":"%s","quantity":3,"unitPrice":120000}]}""".formatted(customer, keyboard, mouse)),
                201);

        assertThat(invoice.get("status").asText()).isEqualTo("DRAFT");
        assertThat(invoice.get("number").isNull()).isTrue();
        assertThat(invoice.get("lines").get(0).get("lineTotal").decimalValue()).isEqualByComparingTo("900000");
        assertThat(invoice.get("lines").get(1).get("lineTotal").decimalValue()).isEqualByComparingTo("360000");
        assertThat(invoice.get("subtotal").decimalValue()).isEqualByComparingTo("1260000");
        assertThat(invoice.get("taxAmount").decimalValue()).isEqualByComparingTo("138600");
        assertThat(invoice.get("total").decimalValue()).isEqualByComparingTo("1398600");
        assertThat(stockOf(token, keyboard)).isEqualTo(10);
    }

    @Test
    void taxIsRoundedHalfUpToTheCent() throws Exception {
        JsonNode invoice = call(token, postJson("/api/invoices", """
                {"customerId":"%s","dueDate":"2099-01-31","taxRate":11,"lines":[{"productId":"%s","quantity":1}]}"""
                .formatted(customer, mouse)), 201);
        // 125000.50 * 11% = 13750.055 -> 13750.06
        assertThat(invoice.get("taxAmount").decimalValue()).isEqualByComparingTo("13750.06");
        assertThat(invoice.get("total").decimalValue()).isEqualByComparingTo("138750.56");
    }

    @Test
    void issuingTakesStockAndAssignsSequentialNumbers() throws Exception {
        int year = LocalDate.now(ZoneOffset.UTC).getYear();
        JsonNode first = call(token, postJson("/api/invoices/" + createInvoice(token, customer, keyboard, 3) + "/issue",
                ""), 200);
        JsonNode second = call(token, postJson("/api/invoices/" + createInvoice(token, customer, keyboard, 2) + "/issue",
                ""), 200);

        assertThat(first.get("status").asText()).isEqualTo("ISSUED");
        assertThat(first.get("issueDate").asText()).isNotEmpty();
        assertThat(first.get("number").asText()).isEqualTo("INV-%d-0001".formatted(year));
        assertThat(second.get("number").asText()).isEqualTo("INV-%d-0002".formatted(year));
        assertThat(stockOf(token, keyboard)).isEqualTo(5);
    }

    @Test
    void issueIsAllOrNothingWhenStockIsShort() throws Exception {
        String invoice = call(token, postJson("/api/invoices", """
                {"customerId":"%s","dueDate":"2099-01-31","taxRate":0,
                 "lines":[{"productId":"%s","quantity":2},{"productId":"%s","quantity":5}]}"""
                .formatted(customer, keyboard, mouse)), 201).get("id").asText();

        JsonNode problem = call(token, postJson("/api/invoices/" + invoice + "/issue", ""), 422);

        assertThat(problem.get("code").asText()).isEqualTo("INSUFFICIENT_STOCK");
        assertThat(stockOf(token, keyboard)).isEqualTo(10);
        assertThat(stockOf(token, mouse)).isEqualTo(4);
        assertThat(call(token, get("/api/invoices/" + invoice), 200).get("status").asText()).isEqualTo("DRAFT");

        // The failed attempt did not use up an invoice number.
        String ok = createInvoice(token, customer, keyboard, 1);
        assertThat(call(token, postJson("/api/invoices/" + ok + "/issue", ""), 200).get("number").asText())
                .endsWith("-0001");
    }

    @Test
    void voidingPutsStockBackAndPaidInvoicesCannotBeVoided() throws Exception {
        String voided = createInvoice(token, customer, keyboard, 4);
        call(token, postJson("/api/invoices/" + voided + "/issue", ""), 200);
        assertThat(stockOf(token, keyboard)).isEqualTo(6);
        assertThat(call(token, postJson("/api/invoices/" + voided + "/void", ""), 200).get("status").asText())
                .isEqualTo("VOID");
        assertThat(stockOf(token, keyboard)).isEqualTo(10);

        String paid = createInvoice(token, customer, keyboard, 1);
        call(token, postJson("/api/invoices/" + paid + "/issue", ""), 200);
        JsonNode paidInvoice = call(token, postJson("/api/invoices/" + paid + "/pay", ""), 200);
        assertThat(paidInvoice.get("status").asText()).isEqualTo("PAID");
        assertThat(paidInvoice.get("paidAt").asText()).isNotEmpty();
        assertThat(call(token, postJson("/api/invoices/" + paid + "/void", ""), 422).get("code").asText())
                .isEqualTo("INVALID_INVOICE_STATUS");
        assertThat(stockOf(token, keyboard)).isEqualTo(9);
    }

    @Test
    void onlyDraftsCanBeDeletedOrPaidMustBeIssuedFirst() throws Exception {
        String draft = createInvoice(token, customer, keyboard, 1);
        call(token, postJson("/api/invoices/" + draft + "/pay", ""), 422);
        call(token, delete("/api/invoices/" + draft), 204);
        call(token, get("/api/invoices/" + draft), 404);

        String issued = createInvoice(token, customer, keyboard, 1);
        call(token, postJson("/api/invoices/" + issued + "/issue", ""), 200);
        call(token, delete("/api/invoices/" + issued), 422);
        call(token, postJson("/api/invoices/" + issued + "/issue", ""), 422);
    }

    @Test
    void dashboardSummarisesInvoicesAndLowStock() throws Exception {
        String overdue = call(token, postJson("/api/invoices", """
                {"customerId":"%s","dueDate":"2000-01-31","taxRate":0,"lines":[{"productId":"%s","quantity":1}]}"""
                .formatted(customer, keyboard)), 201).get("id").asText();
        call(token, postJson("/api/invoices/" + overdue + "/issue", ""), 200);
        String paid = createInvoice(token, customer, mouse, 2);
        call(token, postJson("/api/invoices/" + paid + "/issue", ""), 200);
        call(token, postJson("/api/invoices/" + paid + "/pay", ""), 200);
        createInvoice(token, customer, keyboard, 1);

        JsonNode dashboard = call(token, get("/api/dashboard"), 200);

        assertThat(dashboard.get("products").asLong()).isEqualTo(2);
        assertThat(dashboard.get("customers").asLong()).isEqualTo(1);
        assertThat(dashboard.get("invoices").get("DRAFT").get("count").asLong()).isEqualTo(1);
        assertThat(dashboard.get("invoices").get("ISSUED").get("amount").decimalValue()).isEqualByComparingTo("450000");
        assertThat(dashboard.get("overdueInvoices").asLong()).isEqualTo(1);
        assertThat(dashboard.get("paidThisMonth").decimalValue()).isEqualByComparingTo("277501.11");
        assertThat(dashboard.get("lowStock").get(0).get("sku").asText()).isEqualTo("MS-01");
        assertThat(call(token, get("/api/invoices/" + overdue), 200).get("overdue").asBoolean()).isTrue();
    }

    @Test
    void invoicesCanBeFilteredByStatusAndSearched() throws Exception {
        String issued = createInvoice(token, customer, keyboard, 1);
        call(token, postJson("/api/invoices/" + issued + "/issue", ""), 200);
        createInvoice(token, createCustomer(token, "Other Buyer"), keyboard, 1);

        assertThat(call(token, get("/api/invoices?status=ISSUED"), 200).get("totalElements").asLong()).isEqualTo(1);
        assertThat(call(token, get("/api/invoices?search=other"), 200).get("content").get(0).get("customer")
                .get("name").asText()).isEqualTo("Other Buyer");
        assertThat(call(token, get("/api/invoices?search=INV-"), 200).get("totalElements").asLong()).isEqualTo(1);
    }
}

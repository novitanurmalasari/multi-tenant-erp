package io.github.novitanurmalasari.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** Two companies, each in its own schema of the same database; neither may see or touch the other's data. */
class TenantIsolationTests extends IntegrationTest {

    private String alpha;
    private String beta;
    private String alphaProduct;
    private String alphaCustomer;
    private String alphaInvoice;

    @BeforeEach
    void twoCompanies() throws Exception {
        alpha = registerCompany("Alpha");
        beta = registerCompany("Beta");
        alphaProduct = createProduct(alpha, "SHARED-SKU", "1000", 10);
        alphaCustomer = createCustomer(alpha, "Alpha Customer");
        alphaInvoice = createInvoice(alpha, alphaCustomer, alphaProduct, 1);
    }

    @Test
    void listsOnlyShowOwnData() throws Exception {
        createProduct(beta, "BETA-ONLY", "500", 3);

        JsonNode betaProducts = call(beta, get("/api/products"), 200);
        assertThat(betaProducts.get("totalElements").asLong()).isEqualTo(1);
        assertThat(betaProducts.get("content").get(0).get("sku").asText()).isEqualTo("BETA-ONLY");
        assertThat(call(beta, get("/api/customers"), 200).get("totalElements").asLong()).isZero();
        assertThat(call(beta, get("/api/invoices"), 200).get("totalElements").asLong()).isZero();

        JsonNode betaDashboard = call(beta, get("/api/dashboard"), 200);
        assertThat(betaDashboard.get("products").asLong()).isEqualTo(1);
        assertThat(betaDashboard.get("invoices").get("DRAFT").get("count").asLong()).isZero();
    }

    @Test
    void anotherCompanysRecordsLookLikeTheyDoNotExist() throws Exception {
        call(beta, get("/api/products/" + alphaProduct), 404);
        call(beta, get("/api/customers/" + alphaCustomer), 404);
        call(beta, get("/api/invoices/" + alphaInvoice), 404);
    }

    @Test
    void anotherCompanysRecordsCannotBeChanged() throws Exception {
        call(beta, put("/api/products/" + alphaProduct).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Hijacked\",\"unitPrice\":1,\"version\":0}"), 404);
        call(beta, postJson("/api/products/" + alphaProduct + "/stock-adjustments", "{\"change\":-10}"), 404);
        call(beta, postJson("/api/invoices/" + alphaInvoice + "/issue", ""), 404);

        JsonNode product = call(alpha, get("/api/products/" + alphaProduct), 200);
        assertThat(product.get("name").asText()).isEqualTo("Product SHARED-SKU");
        assertThat(product.get("stockQuantity").asInt()).isEqualTo(10);
    }

    @Test
    void anotherCompanysCustomerOrProductCannotBeInvoiced() throws Exception {
        String betaCustomer = createCustomer(beta, "Beta Customer");
        String betaProduct = createProduct(beta, "B-1", "10", 5);

        call(beta, postJson("/api/invoices", """
                {"customerId":"%s","dueDate":"2099-01-31","taxRate":0,"lines":[{"productId":"%s","quantity":1}]}"""
                .formatted(alphaCustomer, betaProduct)), 404);
        call(beta, postJson("/api/invoices", """
                {"customerId":"%s","dueDate":"2099-01-31","taxRate":0,"lines":[{"productId":"%s","quantity":1}]}"""
                .formatted(betaCustomer, alphaProduct)), 404);
    }

    @Test
    void skusAndInvoiceNumbersAreCountedPerCompany() throws Exception {
        createProduct(beta, "SHARED-SKU", "1", 1);
        call(alpha, postJson("/api/products", """
                {"sku":"shared-sku","name":"Duplicate","unitPrice":1,"initialStock":1}"""), 409);

        String betaInvoice = createInvoice(beta, createCustomer(beta, "Beta Customer"),
                call(beta, get("/api/products"), 200).get("content").get(0).get("id").asText(), 1);
        String alphaNumber = call(alpha, postJson("/api/invoices/" + alphaInvoice + "/issue", ""), 200)
                .get("number").asText();
        String betaNumber = call(beta, postJson("/api/invoices/" + betaInvoice + "/issue", ""), 200)
                .get("number").asText();
        assertThat(alphaNumber).endsWith("-0001");
        assertThat(betaNumber).endsWith("-0001");
    }
}

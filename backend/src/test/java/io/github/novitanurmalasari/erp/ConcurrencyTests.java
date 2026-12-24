package io.github.novitanurmalasari.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class ConcurrencyTests extends IntegrationTest {

    /**
     * 30 invoices for 2 items each compete for 40 items in stock, all issued at once.
     * Exactly 20 may succeed, stock must end at 0, never below, and the 20 invoice
     * numbers must be unique and without gaps.
     */
    @Test
    void parallelIssuesNeverOversellStockAndGetUniqueGapFreeNumbers() throws Exception {
        String token = registerCompany("Busy Shop");
        String customer = createCustomer(token, "Walk-in");
        String product = createProduct(token, "HOT-ITEM", "10000", 40);
        String other = createProduct(token, "OTHER", "5000", 1000);

        List<String> invoices = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            // Half the invoices list the products in the opposite order, to provoke deadlocks.
            String lines = i % 2 == 0
                    ? "[{\"productId\":\"%s\",\"quantity\":2},{\"productId\":\"%s\",\"quantity\":1}]".formatted(product, other)
                    : "[{\"productId\":\"%s\",\"quantity\":1},{\"productId\":\"%s\",\"quantity\":2}]".formatted(other, product);
            invoices.add(call(token, postJson("/api/invoices", """
                    {"customerId":"%s","dueDate":"2099-01-31","taxRate":11,"lines":%s}""".formatted(customer, lines)),
                    201).get("id").asText());
        }

        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcResult>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(16)) {
            for (String invoice : invoices) {
                Callable<MvcResult> issue = () -> {
                    start.await();
                    return mvc.perform(postJson("/api/invoices/" + invoice + "/issue", "")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn();
                };
                results.add(pool.submit(issue));
            }
            start.countDown();

            Set<String> numbers = new HashSet<>();
            int failed = 0;
            for (Future<MvcResult> result : results) {
                MvcResult response = result.get();
                JsonNode body = json.readTree(response.getResponse().getContentAsString());
                if (response.getResponse().getStatus() == 200) {
                    numbers.add(body.get("number").asText());
                } else {
                    assertThat(response.getResponse().getStatus()).isEqualTo(422);
                    assertThat(body.get("code").asText()).isEqualTo("INSUFFICIENT_STOCK");
                    failed++;
                }
            }

            assertThat(numbers).hasSize(20);
            assertThat(failed).isEqualTo(10);
            assertThat(numbers.stream().map(n -> Integer.parseInt(n.substring(n.lastIndexOf('-') + 1))))
                    .containsExactlyInAnyOrderElementsOf(java.util.stream.IntStream.rangeClosed(1, 20).boxed().toList());
            assertThat(stockOf(token, product)).isZero();
            assertThat(stockOf(token, other)).isEqualTo(1000 - 20);
        }
    }

    /**
     * Eight clicks on "Issue" for the same invoice at the same moment. The invoice row lock
     * lets exactly one through; the others see an issued invoice and are refused, and the
     * stock is taken only once.
     */
    @Test
    void sameInvoiceIssuedManyTimesAtOnceIsIssuedExactlyOnce() throws Exception {
        String token = registerCompany("Double Click Shop");
        String customer = createCustomer(token, "Impatient");
        String product = createProduct(token, "CLICK-1", "10000", 50);
        String invoice = createInvoice(token, customer, product, 3);

        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcResult>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 8; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return mvc.perform(postJson("/api/invoices/" + invoice + "/issue", "")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn();
                }));
            }
            start.countDown();
            int issued = 0;
            for (Future<MvcResult> result : results) {
                MvcResult response = result.get();
                if (response.getResponse().getStatus() == 200) {
                    issued++;
                } else {
                    assertThat(response.getResponse().getStatus()).isEqualTo(422);
                    assertThat(json.readTree(response.getResponse().getContentAsString()).get("code").asText())
                            .isEqualTo("INVALID_INVOICE_STATUS");
                }
            }
            assertThat(issued).isEqualTo(1);
        }
        assertThat(stockOf(token, product)).isEqualTo(47);
    }

    /** An edit made from an outdated copy is refused instead of overwriting the newer one. */
    @Test
    void editsBasedOnAnOutdatedVersionAreRefused() throws Exception {
        String token = registerCompany("Two Tabs Shop");
        String product = createProduct(token, "TAB-1", "10000", 5);
        long version = call(token, get("/api/products/" + product), 200).get("version").asLong();

        call(token, put("/api/products/" + product).contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"Price from tab one","unitPrice":12000,"version":%d}""".formatted(version)), 200);
        assertThat(call(token, put("/api/products/" + product).contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"Price from tab two","unitPrice":9000,"version":%d}""".formatted(version)), 409)
                .get("code").asText()).isEqualTo("CONCURRENT_UPDATE");
        assertThat(call(token, get("/api/products/" + product), 200).get("name").asText())
                .isEqualTo("Price from tab one");

        String customer = createCustomer(token, "Versioned");
        long customerVersion = call(token, get("/api/customers/" + customer), 200).get("version").asLong();
        call(token, put("/api/customers/" + customer).contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"First edit","version":%d}""".formatted(customerVersion)), 200);
        call(token, put("/api/customers/" + customer).contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"Second edit","version":%d}""".formatted(customerVersion)), 409);
        call(token, put("/api/customers/" + customer).contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"No version"}"""), 400);
    }

    /** Ten requests create the same SKU at once: one wins, the others get a clean 409, never a 500. */
    @Test
    void parallelCreatesOfTheSameSkuGiveOneProductAndCleanConflicts() throws Exception {
        String token = registerCompany("Same SKU Shop");
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcResult>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(10)) {
            for (int i = 0; i < 10; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return mvc.perform(postJson("/api/products", """
                            {"sku":"DUP-1","name":"Duplicate","unitPrice":1000,"initialStock":1}""")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn();
                }));
            }
            start.countDown();
            int created = 0;
            for (Future<MvcResult> result : results) {
                MvcResult response = result.get();
                if (response.getResponse().getStatus() == 201) {
                    created++;
                } else {
                    assertThat(response.getResponse().getStatus()).isEqualTo(409);
                    assertThat(response.getResponse().getContentAsString()).contains("SKU_TAKEN");
                }
            }
            assertThat(created).isEqualTo(1);
        }
    }

    /** 30 stock write-offs of 1 against a stock of 20, at once: exactly 20 succeed, stock ends at 0. */
    @Test
    void parallelStockAdjustmentsNeverGoBelowZero() throws Exception {
        String token = registerCompany("Write-off Shop");
        String product = createProduct(token, "WO-1", "1000", 20);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcResult>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(16)) {
            for (int i = 0; i < 30; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return mvc.perform(postJson("/api/products/" + product + "/stock-adjustments", "{\"change\":-1}")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn();
                }));
            }
            start.countDown();
            int ok = 0;
            for (Future<MvcResult> result : results) {
                int status = result.get().getResponse().getStatus();
                if (status == 200) {
                    ok++;
                } else {
                    assertThat(status).isEqualTo(422);
                }
            }
            assertThat(ok).isEqualTo(20);
        }
        assertThat(stockOf(token, product)).isZero();
    }
}

package io.github.novitanurmalasari.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ObservabilityTests extends IntegrationTest {

    @Autowired
    MeterRegistry metrics;

    @Test
    void everyResponseCarriesARequestIdForTheLogs() throws Exception {
        String generated = mvc.perform(get("/api/auth/options")).andReturn().getResponse().getHeader("X-Request-Id");
        assertThat(generated).matches("[0-9a-f-]{36}");

        // nginx's id is taken over, so one id follows the request through both logs...
        assertThat(mvc.perform(get("/api/auth/options").header("X-Request-Id", "4f1c9e2ab7d3")).andReturn()
                .getResponse().getHeader("X-Request-Id")).isEqualTo("4f1c9e2ab7d3");
        // ...but not text that could forge log lines.
        assertThat(mvc.perform(get("/api/auth/options").header("X-Request-Id", "x\nlevel=ERROR fake")).andReturn()
                .getResponse().getHeader("X-Request-Id")).matches("[0-9a-f-]{36}");
    }

    @Test
    void signInsAndInvoiceEventsAreCounted() throws Exception {
        double failures = count("erp.logins", "outcome", "failure");
        double issued = count("erp.invoices", "event", "issued");
        long issueTimings = metrics.timer("erp.invoice.issue").count();

        String admin = registerCompany("Metrics Co");
        login("nobody@metrics.example", "wrong-password-1", 401);
        String product = createProduct(admin, "MET-1", "1000", 5);
        String invoice = createInvoice(admin, createCustomer(admin, "Counted"), product, 1);
        call(admin, postJson("/api/invoices/" + invoice + "/issue", ""), 200);
        // A refused issue is timed, but not counted as issued.
        call(admin, postJson("/api/invoices/" + invoice + "/issue", ""), 422);

        assertThat(count("erp.logins", "outcome", "failure")).isEqualTo(failures + 1);
        assertThat(count("erp.invoices", "event", "issued")).isEqualTo(issued + 1);
        assertThat(metrics.timer("erp.invoice.issue").count()).isEqualTo(issueTimings + 2);
    }

    private double count(String name, String tag, String value) {
        return metrics.counter(name, tag, value).count();
    }
}

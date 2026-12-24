package io.github.novitanurmalasari.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;

/** The "demo" profile used by docker compose: the sample company and its two users. */
@ActiveProfiles("demo")
class DemoDataTests extends IntegrationTest {

    @Test
    void createsTheSampleCompanyWithAnAdminAndAStaffUser() throws Exception {
        JsonNode admin = login("demo@example.com", "demo12345", 200);
        assertThat(admin.get("user").get("role").asText()).isEqualTo("ADMIN");
        assertThat(admin.get("user").get("companyName").asText()).isEqualTo("Toko Maju Jaya");
        String token = admin.get("accessToken").asText();

        JsonNode dashboard = call(token, get("/api/dashboard"), 200);
        assertThat(dashboard.get("products").asInt()).isEqualTo(5);
        assertThat(dashboard.get("customers").asInt()).isEqualTo(3);
        assertThat(dashboard.get("overdueInvoices").asInt()).isEqualTo(1);
        assertThat(call(token, get("/api/invoices"), 200).get("totalElements").asInt()).isEqualTo(4);

        JsonNode staff = login("staff@example.com", "demo12345", 200);
        assertThat(staff.get("user").get("role").asText()).isEqualTo("STAFF");
        assertThat(staff.get("user").get("tenantId").asText()).isEqualTo(admin.get("user").get("tenantId").asText());
    }
}

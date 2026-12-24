package io.github.novitanurmalasari.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class AuditTests extends IntegrationTest {

    @Test
    void adminActionsAreRecordedAndACompanySeesOnlyItsOwnTrail() throws Exception {
        JsonNode registered = registerCompanyResponse("Audited Co");
        String admin = registered.get("accessToken").asText();
        String companyId = registered.get("user").get("tenantId").asText();
        String product = createProduct(admin, "AUD-1", "10000", 10);

        long version = call(admin, get("/api/products/" + product), 200).get("version").asLong();
        call(admin, put("/api/products/" + product).contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"Product AUD-1","unitPrice":12500,"version":%d}""".formatted(version)), 200);
        call(admin, postJson("/api/products/" + product + "/stock-adjustments",
                "{\"change\":-2,\"reason\":\"Damaged in transit\"}"), 200);
        String email = "audited-staff-" + UUID.randomUUID() + "@example.com";
        String staffId = call(admin, postJson("/api/users", """
                {"fullName":"Staff","email":"%s","role":"STAFF"}""".formatted(email)), 201).get("id").asText();
        call(admin, patch("/api/users/" + staffId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":false}"), 200);
        String customer = createCustomer(admin, "Buyer");
        String invoice = createInvoice(admin, customer, product, 1);
        call(admin, postJson("/api/invoices/" + invoice + "/issue", ""), 200);
        call(admin, postJson("/api/invoices/" + invoice + "/void", ""), 200);

        JsonNode events = call(admin, get("/api/audit"), 200);
        assertThat(events.findValuesAsText("action")).contains("COMPANY_REGISTERED", "PRODUCT_PRICE_CHANGED",
                "STOCK_ADJUSTED", "USER_ADDED", "USER_DEACTIVATED", "INVOICE_VOIDED");
        assertThat(events.findValuesAsText("target")).contains("AUD-1: 10000.00 -> 12500",
                "AUD-1: -2 (Damaged in transit)");
        assertThat(events.findValuesAsText("tenantId")).containsOnly(companyId);
        assertThat(events.findValuesAsText("actorName")).contains("Admin Audited Co");

        // Another company's admin sees none of it.
        String other = registerCompany("Nosy Co");
        assertThat(call(other, get("/api/audit"), 200).findValuesAsText("target"))
                .noneMatch(target -> target.contains("AUD-1"));
    }

    @Test
    void failedAndSuccessfulSignInsAreRecordedForThePlatform() throws Exception {
        JsonNode registered = registerCompanyResponse("Watched Co");
        String email = registered.get("user").get("email").asText();
        String companyId = registered.get("user").get("tenantId").asText();
        login(email, "not-the-password", 401);
        login(email, "secret-pass-1", 200);

        JsonNode events = call(platformToken(), get("/api/platform/audit?tenantId=" + companyId), 200);
        assertThat(events.findValuesAsText("action")).contains("LOGIN_FAILED", "LOGIN_SUCCEEDED",
                "COMPANY_REGISTERED");
        assertThat(events.findValuesAsText("ip")).contains("127.0.0.1");
    }

    @Test
    void onlyAdminsReadTheCompanyTrailAndOnlyThePlatformReadsAll() throws Exception {
        String admin = registerCompany("Trail Co");
        String email = "trail-staff-" + UUID.randomUUID() + "@example.com";
        String staff = inviteAndActivate(admin, email, "STAFF", "trail-pass-1");

        call(staff, get("/api/audit"), 403);
        call(admin, get("/api/platform/audit"), 403);
        call(platformToken(), get("/api/audit"), 403);
    }

    @Test
    void platformActionsAreRecorded() throws Exception {
        JsonNode registered = registerCompanyResponse("Suspended Audit Co");
        String id = registered.get("user").get("tenantId").asText();
        String platform = platformToken();
        call(platform, postJson("/api/platform/companies/" + id + "/suspend", ""), 200);
        call(platform, postJson("/api/platform/companies/" + id + "/activate", ""), 200);
        call(platform, postJson("/api/platform/companies/" + id + "/suspend", ""), 200);
        call(platform, org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .delete("/api/platform/companies/" + id), 204);

        JsonNode events = call(platform, get("/api/platform/audit?tenantId=" + id), 200);
        assertThat(events.findValuesAsText("action")).contains("COMPANY_SUSPENDED", "COMPANY_ACTIVATED",
                "COMPANY_DELETED");
        // The trail of a deleted company stays.
        assertThat(events.findValuesAsText("actorName")).contains("Platform Admin");
    }
}

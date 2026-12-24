package io.github.novitanurmalasari.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class PlatformAdminTests extends IntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void platformAdminOnboardsACompanyAndItsAdminIsInvitedByEmail() throws Exception {
        String platform = platformToken();
        String email = "owner-" + UUID.randomUUID() + "@example.com";
        JsonNode onboarded = call(platform, postJson("/api/platform/companies", """
                {"companyName":"PT Besar Sekali","adminName":"Owner","adminEmail":"%s"}""".formatted(email)), 201);
        assertThat(onboarded.has("temporaryPassword")).isFalse();
        assertThat(onboarded.get("adminEmail").asText()).isEqualTo(email);
        assertThat(onboarded.get("company").get("status").asText()).isEqualTo("ACTIVE");
        assertThat(onboarded.get("company").get("schemaVersion").asText()).isEqualTo("3");
        assertThat(onboarded.get("company").get("pendingMigrations").asInt()).isZero();

        var invitation = mail.take(email);
        assertThat(invitation.subject()).isEqualTo("You are invited to PT Besar Sekali on Mini ERP");
        assertThat(invitation.body()).contains("Owner", "admin", "72 hours");
        // No password exists yet, so nothing can sign in with any password.
        login(email, "owner-pass-1", 401);

        JsonNode signedIn = setPassword(linkToken(invitation), "owner-pass-1", 200);
        assertThat(signedIn.get("user").get("role").asText()).isEqualTo("ADMIN");
        call(signedIn.get("accessToken").asText(), get("/api/products"), 200);
        login(email, "owner-pass-1", 200);
        // The link worked once.
        assertThat(setPassword(linkToken(invitation), "another-pass-2", 410).get("code").asText())
                .isEqualTo("LINK_INVALID");
    }

    @Test
    void platformAdminSeesCompaniesButNoBusinessData() throws Exception {
        String company = registerCompany("Private Data Co");
        createProduct(company, "SECRET-1", "1000", 5);
        String platform = platformToken();

        JsonNode companies = call(platform, get("/api/platform/companies"), 200);
        assertThat(companies.findValuesAsText("name")).contains("Private Data Co");
        JsonNode listed = null;
        for (JsonNode c : companies) {
            if (c.get("name").asText().equals("Private Data Co")) {
                listed = c;
            }
        }
        assertThat(listed.get("users").asLong()).isEqualTo(1);
        assertThat(listed.get("schemaName").asText()).startsWith("tenant_");

        // Its token has no company: the business API is closed to it.
        assertThat(call(platform, get("/api/products"), 403).get("code").asText()).isEqualTo("ACCESS_DENIED");
        call(platform, get("/api/invoices"), 403);
        call(platform, get("/api/dashboard"), 403);
        call(platform, get("/api/users"), 403);
    }

    @Test
    void companyAdminCannotUseThePlatformEndpoints() throws Exception {
        String admin = registerCompany("Curious Co");
        call(admin, get("/api/platform/companies"), 403);
        call(admin, postJson("/api/platform/companies", """
                {"companyName":"X","adminName":"Y","adminEmail":"y@example.com"}"""), 403);
    }

    @Test
    void suspendedCompanyCannotSignInAndItsTokensStopAtOnce() throws Exception {
        JsonNode registered = registerCompanyResponse("Late Payer");
        String token = registered.get("accessToken").asText();
        String email = registered.get("user").get("email").asText();
        String id = registered.get("user").get("tenantId").asText();
        call(token, get("/api/products"), 200);

        String platform = platformToken();
        call(platform, postJson("/api/platform/companies/" + id + "/suspend", ""), 200);
        assertThat(call(token, get("/api/products"), 401).get("code").asText()).isEqualTo("TENANT_SUSPENDED");
        assertThat(login(email, "secret-pass-1", 403).get("code").asText()).isEqualTo("TENANT_SUSPENDED");

        call(platform, postJson("/api/platform/companies/" + id + "/activate", ""), 200);
        call(token, get("/api/products"), 200);
        login(email, "secret-pass-1", 200);
    }

    @Test
    void onlyASuspendedCompanyCanBeDeletedAndItsSchemaGoesWithIt() throws Exception {
        JsonNode registered = registerCompanyResponse("Leaving Co");
        String id = registered.get("user").get("tenantId").asText();
        String email = registered.get("user").get("email").asText();
        String schema = "tenant_" + id.replace("-", "");
        String platform = platformToken();

        assertThat(call(platform, delete("/api/platform/companies/" + id), 422).get("code").asText())
                .isEqualTo("COMPANY_NOT_SUSPENDED");
        call(platform, postJson("/api/platform/companies/" + id + "/suspend", ""), 200);
        call(platform, delete("/api/platform/companies/" + id), 204);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM information_schema.schemata WHERE schema_name = ?",
                Integer.class, schema)).isZero();
        login(email, "secret-pass-1", 401);
    }

    @Test
    void repeatedWrongPasswordsLockTheEmailForAWhile() throws Exception {
        String email = registerCompanyResponse("Guessed Co").get("user").get("email").asText();
        for (int i = 0; i < 5; i++) {
            login(email, "wrong-guess-" + i, 401);
        }
        // Even the right password is refused now, so guessing on gains nothing.
        assertThat(login(email, "secret-pass-1", 429).get("code").asText()).isEqualTo("TOO_MANY_ATTEMPTS");
    }
}

package io.github.novitanurmalasari.erp;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;

/** With self sign-up off, only the platform admin can create companies. */
@TestPropertySource(properties = "app.signup.enabled=false")
class SignupDisabledTests extends IntegrationTest {

    @Test
    void registerIsRefusedButOnboardingStillWorks() throws Exception {
        MvcResult result = mvc.perform(postJson("/api/auth/register", """
                {"companyName":"Self Service","fullName":"Ana","email":"self@example.com","password":"secret-pass-1"}"""))
                .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(403);
        assertThat(json.readTree(result.getResponse().getContentAsString()).get("code").asText())
                .isEqualTo("SIGNUP_DISABLED");

        assertThat(json.readTree(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/auth/options")).andReturn().getResponse().getContentAsString()).get("signupEnabled")
                .asBoolean()).isFalse();

        JsonNode onboarded = call(platformToken(), postJson("/api/platform/companies", """
                {"companyName":"Onboarded","adminName":"Ana","adminEmail":"onboarded@example.com"}"""), 201);
        assertThat(onboarded.get("adminEmail").asText()).isEqualTo("onboarded@example.com");
        assertThat(mail.take("onboarded@example.com").subject()).contains("Onboarded");
    }
}

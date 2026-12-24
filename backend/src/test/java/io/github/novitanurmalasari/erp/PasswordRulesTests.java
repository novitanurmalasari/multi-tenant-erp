package io.github.novitanurmalasari.erp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

class PasswordRulesTests extends IntegrationTest {

    @Test
    void signUpRefusesAWeakPassword() throws Exception {
        MvcResult result = mvc.perform(postJson("/api/auth/register", """
                {"companyName":"Weak Co","fullName":"Wes","email":"wes-%s@example.com","password":"password123"}"""
                .formatted(UUID.randomUUID()))).andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(422);
        assertThat(result.getResponse().getContentAsString()).contains("WEAK_PASSWORD");
    }

    /** 19 emoji pass the 72-character check but are 76 bytes: refused cleanly, never a 500. */
    @Test
    void passwordsOverBcryptsByteLimitAreRefusedNotACrash() throws Exception {
        String emoji = "🔒".repeat(19);
        MvcResult signUp = mvc.perform(postJson("/api/auth/register", """
                {"companyName":"Emoji Co","fullName":"Emo","email":"emo-%s@example.com","password":"%s"}"""
                .formatted(UUID.randomUUID(), emoji))).andReturn();
        assertThat(signUp.getResponse().getStatus()).isEqualTo(422);

        String email = registerCompanyResponse("Emoji Login Co").get("user").get("email").asText();
        login(email, emoji, 401);
    }

    @Test
    void changingToAWeakPasswordIsRefused() throws Exception {
        String token = registerCompany("Change Co");
        MvcResult result = mvc.perform(postJson("/api/account/password", """
                {"currentPassword":"secret-pass-1","newPassword":"12345678"}""")
                .header("Authorization", "Bearer " + token)).andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(422);
    }
}

package io.github.novitanurmalasari.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class AuthTests extends IntegrationTest {

    @Test
    void registerThenLoginReturnsTokenThatOpensTheApi() throws Exception {
        String body = """
                {"companyName":"Acme","fullName":"Ana","email":"Ana.Login@Example.com","password":"secret-pass-1"}""";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("ADMIN"))
                .andExpect(jsonPath("$.user.email").value("ana.login@example.com"))
                .andExpect(jsonPath("$.user.companyName").value("Acme"));

        String login = """
                {"email":"ana.login@example.com","password":"secret-pass-1"}""";
        String response = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(login))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andReturn().getResponse().getContentAsString();
        String token = json.readTree(response).get("accessToken").asText();

        assertThat(call(token, get("/api/dashboard"), 200).get("products").asLong()).isZero();
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveTheSameAnswer() throws Exception {
        registerWithEmail("same.answer@example.com");
        for (String body : new String[] {
                "{\"email\":\"same.answer@example.com\",\"password\":\"wrong-pass-1\"}",
                "{\"email\":\"nobody@example.com\",\"password\":\"wrong-pass-1\"}" }) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        }
    }

    @Test
    void emailCanOnlyBeRegisteredOnce() throws Exception {
        registerWithEmail("taken@example.com");
        String again = """
                {"companyName":"Other","fullName":"Bo","email":"TAKEN@example.com","password":"secret-pass-1"}""";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(again))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
    }

    @Test
    void apiRejectsMissingOrForgedTokens() throws Exception {
        mvc.perform(get("/api/products")).andExpect(status().isUnauthorized());
        String forged = registerCompany("Forgery").substring(0, 20) + "x.y.z";
        mvc.perform(get("/api/products").header("Authorization", "Bearer " + forged))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void registrationIsValidated() throws Exception {
        String body = """
                {"companyName":"","fullName":"Ana","email":"not-an-email","password":"short"}""";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.companyName").exists())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    private void registerWithEmail(String email) throws Exception {
        String body = """
                {"companyName":"Co","fullName":"User","email":"%s","password":"secret-pass-1"}""".formatted(email);
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
    }
}

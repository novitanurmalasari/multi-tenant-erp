package io.github.novitanurmalasari.erp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The sign-in and sign-up limits with their production values. */
@TestPropertySource(properties = { "app.rate-limit.login-failures-per-ip=30", "app.rate-limit.signups-per-ip=5",
        "app.rate-limit.password-resets-per-hour=5" })
class RateLimitTests extends IntegrationTest {

    /** 40 parallel guesses at one account: the limit of 5 holds, the rest are refused. */
    @Test
    void parallelGuessesCannotGetPastTheLimit() throws Exception {
        String email = registerFrom("10.1.0.1").get("user").get("email").asText();
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(16)) {
            for (int i = 0; i < 40; i++) {
                String ip = "10.1.1." + i; // many addresses, so only the per-account limit applies
                String guess = "guess-number-" + i;
                results.add(pool.submit(() -> {
                    start.await();
                    return mvc.perform(from(ip, postJson("/api/auth/login", """
                            {"email":"%s","password":"%s"}""".formatted(email, guess)))).andReturn()
                            .getResponse().getStatus();
                }));
            }
            start.countDown();
            int wrong = 0;
            int refused = 0;
            for (Future<Integer> result : results) {
                int status = result.get();
                if (status == 401) {
                    wrong++;
                } else if (status == 429) {
                    refused++;
                }
            }
            assertThat(wrong).isEqualTo(5);
            assertThat(refused).isEqualTo(35);
        }
    }

    @Test
    void oneAddressTryingManyAccountsIsStopped() throws Exception {
        for (int i = 0; i < 30; i++) {
            assertThat(loginFrom("10.2.0.1", "nobody" + i + "@example.com").getResponse().getStatus()).isEqualTo(401);
        }
        MvcResult blocked = loginFrom("10.2.0.1", "someone-else@example.com");
        assertThat(blocked.getResponse().getStatus()).isEqualTo(429);
        assertThat(loginFrom("10.2.0.2", "someone-else@example.com").getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void oneAddressCanOnlyCreateAFewCompaniesAnHour() throws Exception {
        for (int i = 0; i < 5; i++) {
            registerFrom("10.3.0.1");
        }
        MvcResult sixth = mvc.perform(from("10.3.0.1", postJson("/api/auth/register", registerBody()))).andReturn();
        assertThat(sixth.getResponse().getStatus()).isEqualTo(429);
        registerFrom("10.3.0.2");
    }

    /** Reset links cannot be used to flood someone's inbox, nor to probe many e-mails from one address. */
    @Test
    void resetLinksArePerAddressAndPerEmailPerHour() throws Exception {
        String email = registerFrom("10.4.0.1").get("user").get("email").asText();
        for (int i = 0; i < 5; i++) {
            assertThat(resetFrom("10.4.1." + i, email)).isEqualTo(202);
        }
        assertThat(resetFrom("10.4.1.99", email)).isEqualTo(429);
        for (int i = 0; i < 5; i++) {
            assertThat(resetFrom("10.4.2.1", "nobody-" + i + "@example.com")).isEqualTo(202);
        }
        assertThat(resetFrom("10.4.2.1", "nobody-else@example.com")).isEqualTo(429);
        for (int i = 0; i < 5; i++) {
            mail.take(email);
        }
    }

    private int resetFrom(String ip, String email) throws Exception {
        return mvc.perform(from(ip, postJson("/api/auth/password-reset", """
                {"email":"%s"}""".formatted(email)))).andReturn().getResponse().getStatus();
    }

    private com.fasterxml.jackson.databind.JsonNode registerFrom(String ip) throws Exception {
        MvcResult result = mvc.perform(from(ip, postJson("/api/auth/register", registerBody()))).andReturn();
        assertThat(result.getResponse().getStatus()).as(result.getResponse().getContentAsString()).isEqualTo(201);
        return json.readTree(result.getResponse().getContentAsString());
    }

    private MvcResult loginFrom(String ip, String email) throws Exception {
        return mvc.perform(from(ip, postJson("/api/auth/login", """
                {"email":"%s","password":"wrong-password-1"}""".formatted(email)))).andReturn();
    }

    private static String registerBody() {
        return """
                {"companyName":"Limited Co","fullName":"Lim","email":"lim-%s@example.com","password":"secret-pass-1"}"""
                .formatted(UUID.randomUUID());
    }

    private static MockHttpServletRequestBuilder from(String ip, MockHttpServletRequestBuilder request) {
        return request.with(r -> {
            r.setRemoteAddr(ip);
            return r;
        });
    }
}

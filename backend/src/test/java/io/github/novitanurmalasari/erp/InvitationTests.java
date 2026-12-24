package io.github.novitanurmalasari.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.novitanurmalasari.erp.common.SecureTokens;
import io.github.novitanurmalasari.erp.mail.MailMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

/** Invitation and password reset links: one-time, short-lived, and never seen by anyone else. */
class InvitationTests extends IntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void anInvitedUserChoosesTheirOwnPasswordThroughTheLink() throws Exception {
        String admin = registerCompany("Welcome Co");
        String email = "new-" + UUID.randomUUID() + "@example.com";
        JsonNode invited = invite(admin, email, "STAFF");
        assertThat(invited.get("invited").asBoolean()).isTrue();
        assertThat(invited.has("temporaryPassword")).isFalse();

        MailMessage invitation = mail.take(email);
        assertThat(invitation.body()).contains("Admin Welcome Co invited you to Welcome Co on Mini ERP as staff");
        // The token is in the fragment, which browsers never send to a server or a log.
        assertThat(invitation.body()).contains("http://erp.test/set-password#");
        login(email, "anything-at-all", 401);

        String token = linkToken(invitation);
        JsonNode info = json.readTree(mvc.perform(postJson("/api/auth/link", """
                {"token":"%s"}""".formatted(token))).andReturn().getResponse().getContentAsString());
        assertThat(info.get("purpose").asText()).isEqualTo("INVITATION");
        assertThat(info.get("companyName").asText()).isEqualTo("Welcome Co");
        assertThat(info.get("email").asText()).isEqualTo(email);

        JsonNode signedIn = setPassword(token, "my-own-pass-1", 200);
        assertThat(signedIn.get("user").get("email").asText()).isEqualTo(email);
        call(signedIn.get("accessToken").asText(), get("/api/customers"), 200);
        assertThat(call(admin, get("/api/audit"), 200).findValuesAsText("action")).contains("ACCOUNT_ACTIVATED",
                "USER_ADDED");
    }

    @Test
    void aWeakPasswordDoesNotUseUpTheLink() throws Exception {
        String email = "weak-" + UUID.randomUUID() + "@example.com";
        invite(registerCompany("Weak Co"), email, "STAFF");
        String token = linkToken(mail.take(email));
        assertThat(setPassword(token, "password123", 422).get("code").asText()).isEqualTo("WEAK_PASSWORD");
        setPassword(token, "strong-enough-9", 200);
    }

    @Test
    void anExpiredOrUnknownLinkIsRefused() throws Exception {
        String email = "late-" + UUID.randomUUID() + "@example.com";
        invite(registerCompany("Late Co"), email, "STAFF");
        String token = linkToken(mail.take(email));
        jdbc.update("UPDATE public.account_tokens SET expires_at = now() - interval '1 minute' WHERE token_hash = ?",
                SecureTokens.hash(token));
        assertThat(setPassword(token, "too-late-pass-1", 410).get("code").asText()).isEqualTo("LINK_INVALID");
        setPassword(SecureTokens.generate(), "made-up-pass-1", 410);
    }

    /** The same link sent ten times at once sets a password once; the rest find it used. */
    @Test
    void aLinkUsedTenTimesAtOnceWorksOnce() throws Exception {
        String email = "race-" + UUID.randomUUID() + "@example.com";
        invite(registerCompany("Race Link Co"), email, "STAFF");
        String token = linkToken(mail.take(email));
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(10)) {
            for (int i = 0; i < 10; i++) {
                String password = "parallel-pass-" + i;
                results.add(pool.submit(() -> {
                    start.await();
                    return mvc.perform(postJson("/api/auth/password", """
                            {"token":"%s","password":"%s"}""".formatted(token, password)))
                            .andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> result : results) {
                statuses.add(result.get());
            }
            assertThat(statuses).containsOnlyOnce(200);
            assertThat(statuses).filteredOn(status -> status != 200).containsOnly(410);
        }
    }

    @Test
    void aDeactivatedUsersLinkStopsWorking() throws Exception {
        String admin = registerCompany("Changed Mind Co");
        String email = "unwanted-" + UUID.randomUUID() + "@example.com";
        String id = invite(admin, email, "STAFF").get("id").asText();
        String token = linkToken(mail.take(email));
        call(admin, patch("/api/users/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"),
                200);
        setPassword(token, "never-used-pass-1", 410);
    }

    /** "Forgot password" answers the same for every e-mail, so it cannot be used to find accounts. */
    @Test
    void forgotPasswordSendsALinkOnlyToKnownAccountsButAnswersTheSame() throws Exception {
        JsonNode registered = registerCompanyResponse("Forgetful Co");
        String email = registered.get("user").get("email").asText();
        String oldToken = registered.get("accessToken").asText();
        String unknown = "nobody-" + UUID.randomUUID() + "@example.com";

        assertThat(requestReset(unknown)).isEqualTo(202);
        assertThat(requestReset(email)).isEqualTo(202);
        assertThat(mail.noneTo(unknown)).isTrue();

        MailMessage reset = mail.take(email);
        assertThat(reset.subject()).isEqualTo("Reset your Mini ERP password");
        // Asking for a link changes nothing yet: someone else may have asked.
        login(email, "secret-pass-1", 200);

        setPassword(linkToken(reset), "fresh-start-2", 200);
        login(email, "secret-pass-1", 401);
        login(email, "fresh-start-2", 200);
        assertThat(call(oldToken, get("/api/products"), 401).get("code").asText()).isEqualTo("SESSION_ENDED");
    }

    @Test
    void anInvitedUserWhoForgetsGetsTheInvitationAgain() throws Exception {
        String email = "lost-" + UUID.randomUUID() + "@example.com";
        invite(registerCompany("Lost Mail Co"), email, "STAFF");
        String first = linkToken(mail.take(email));
        requestReset(email);
        MailMessage again = mail.take(email);
        assertThat(again.subject()).startsWith("You are invited");
        setPassword(first, "old-link-pass-1", 410);
        setPassword(linkToken(again), "new-link-pass-1", 200);
    }

    private int requestReset(String email) throws Exception {
        return mvc.perform(postJson("/api/auth/password-reset", """
                {"email":"%s"}""".formatted(email))).andReturn().getResponse().getStatus();
    }
}

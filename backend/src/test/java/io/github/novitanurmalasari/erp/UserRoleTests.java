package io.github.novitanurmalasari.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class UserRoleTests extends IntegrationTest {

    @Test
    void invitedStaffJoinsOnlyTheInvitingCompany() throws Exception {
        JsonNode admin = registerCompanyResponse("Team Co");
        String adminToken = admin.get("accessToken").asText();
        String product = createProduct(adminToken, "TEAM-1", "10000", 10);
        String otherCompany = registerCompany("Elsewhere Co");
        createProduct(otherCompany, "ELSE-1", "500", 1);

        String email = "staff-" + UUID.randomUUID() + "@example.com";
        String staff = inviteAndActivate(adminToken, email, "STAFF", "staff-pass-1");

        JsonNode me = call(staff, get("/api/account"), 200);
        assertThat(me.get("role").asText()).isEqualTo("STAFF");
        assertThat(me.get("tenantId").asText()).isEqualTo(admin.get("user").get("tenantId").asText());
        // Sees the inviting company's products, and only those.
        JsonNode products = call(staff, get("/api/products"), 200).get("content");
        assertThat(products.findValuesAsText("sku")).containsExactly("TEAM-1");
        assertThat(products.size()).isEqualTo(1);
        assertThat(product).isNotBlank();
    }

    @Test
    void staffWorksWithInvoicesButCannotDoAdminWork() throws Exception {
        String admin = registerCompany("Rules Co");
        String product = createProduct(admin, "RULE-1", "10000", 10);
        String staff = staffOf(admin);

        // Allowed: customers, drafts, issuing, marking paid, reading products.
        String customer = createCustomer(staff, "Walk-in");
        String invoice = createInvoice(staff, customer, product, 2);
        call(staff, postJson("/api/invoices/" + invoice + "/issue", ""), 200);
        call(staff, get("/api/products/" + product), 200);

        // Admin only: voiding, products, prices, stock and users.
        assertThat(call(staff, postJson("/api/invoices/" + invoice + "/void", ""), 403).get("code").asText())
                .isEqualTo("ACCESS_DENIED");
        call(staff, postJson("/api/products", """
                {"sku":"NEW-1","name":"New","unitPrice":1,"initialStock":1}"""), 403);
        call(staff, put("/api/products/" + product).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Cheap\",\"unitPrice\":1,\"version\":0}"), 403);
        call(staff, postJson("/api/products/" + product + "/stock-adjustments", "{\"change\":100}"), 403);
        call(staff, get("/api/users"), 403);

        assertThat(stockOf(admin, product)).isEqualTo(8);
        call(admin, postJson("/api/invoices/" + invoice + "/void", ""), 200);
        assertThat(stockOf(admin, product)).isEqualTo(10);
    }

    @Test
    void anAdminCannotSeeOrChangeAnotherCompanysUsers() throws Exception {
        String alpha = registerCompany("Alpha Users");
        String beta = registerCompany("Beta Users");
        String alphaEmail = "alpha-" + UUID.randomUUID() + "@example.com";
        String alphaStaff = invite(alpha, alphaEmail, "STAFF").get("id").asText();
        mail.take(alphaEmail);

        assertThat(call(beta, get("/api/users"), 200).findValuesAsText("id")).doesNotContain(alphaStaff);
        call(beta, patch("/api/users/" + alphaStaff).contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":false}"), 404);
        call(beta, postJson("/api/users/" + alphaStaff + "/password-reset", ""), 404);
        call(beta, postJson("/api/users/" + alphaStaff + "/invitation", ""), 404);
        assertThat(mail.noneTo(alphaEmail)).isTrue();
    }

    @Test
    void deactivatedUserIsSignedOutAtOnceAndCannotSignInAgain() throws Exception {
        String admin = registerCompany("Strict Co");
        String email = "leaver-" + UUID.randomUUID() + "@example.com";
        String staff = inviteAndActivate(admin, email, "STAFF", "staff-pass-1");
        call(staff, get("/api/products"), 200);

        call(admin, patch("/api/users/" + idOf(admin, email))
                .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"), 200);
        assertThat(call(staff, get("/api/products"), 401).get("code").asText()).isEqualTo("SESSION_ENDED");
        assertThat(login(email, "staff-pass-1", 403).get("code").asText()).isEqualTo("ACCOUNT_DISABLED");
    }

    @Test
    void anAdminCannotChangeTheirOwnAccountHere() throws Exception {
        JsonNode admin = registerCompanyResponse("Self Co");
        String token = admin.get("accessToken").asText();
        call(token, patch("/api/users/" + admin.get("user").get("id").asText())
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"STAFF\"}"), 422);
        call(token, postJson("/api/users", """
                {"fullName":"Boss","email":"boss-%s@example.com","role":"SUPER_ADMIN"}""".formatted(UUID.randomUUID())),
                400);
    }

    /**
     * Two admins demote each other at the same moment. The company row lock makes the
     * second request see the first one's result, so the company always keeps an admin.
     */
    @Test
    void twoAdminsDemotingEachOtherAtOnceLeaveOneAdmin() throws Exception {
        JsonNode first = registerCompanyResponse("Rivals Co");
        String firstToken = first.get("accessToken").asText();
        String firstId = first.get("user").get("id").asText();
        String secondEmail = "rival-" + UUID.randomUUID() + "@example.com";
        String secondToken = inviteAndActivate(firstToken, secondEmail, "ADMIN", "rival-pass-1");
        String secondId = idOf(firstToken, secondEmail);

        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (String[] pair : new String[][] { { firstToken, secondId }, { secondToken, firstId } }) {
                results.add(pool.submit(() -> {
                    start.await();
                    return mvc.perform(patch("/api/users/" + pair[1]).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"role\":\"STAFF\"}").header(HttpHeaders.AUTHORIZATION, "Bearer " + pair[0]))
                            .andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> result : results) {
                statuses.add(result.get());
            }
            assertThat(statuses).containsOnlyOnce(200);
            // The admin whose request won is still an admin; the other is now staff.
            String winner = statuses.get(0) == 200 ? firstToken : secondToken;
            JsonNode users = call(winner, get("/api/users"), 200);
            assertThat(users.findValuesAsText("role")).containsOnlyOnce("ADMIN");
        }
    }

    /** The admin never sees the new password: the colleague chooses it through an e-mailed link. */
    @Test
    void aResetLinkLetsTheColleagueChooseANewPasswordAndEndsOldSessions() throws Exception {
        String admin = registerCompany("Reset Co");
        String email = "forgetful-" + UUID.randomUUID() + "@example.com";
        String staff = inviteAndActivate(admin, email, "STAFF", "forgot-pass-1");
        String id = idOf(admin, email);

        JsonNode sent = call(admin, postJson("/api/users/" + id + "/password-reset", ""), 200);
        assertThat(sent.has("temporaryPassword")).isFalse();
        var reset = mail.take(email);
        assertThat(reset.subject()).isEqualTo("Reset your Mini ERP password");
        // Until the new password is chosen, nothing changes.
        call(staff, get("/api/products"), 200);

        setPassword(linkToken(reset), "remembered-pass-2", 200);
        assertThat(call(staff, get("/api/products"), 401).get("code").asText()).isEqualTo("SESSION_ENDED");
        login(email, "forgot-pass-1", 401);
        login(email, "remembered-pass-2", 200);
    }

    @Test
    void aResentInvitationReplacesTheOldLink() throws Exception {
        String admin = registerCompany("Resend Co");
        String email = "slow-" + UUID.randomUUID() + "@example.com";
        String id = invite(admin, email, "STAFF").get("id").asText();
        String first = linkToken(mail.take(email));
        // A reset link is for users with a password; this one is still invited.
        assertThat(call(admin, postJson("/api/users/" + id + "/password-reset", ""), 422).get("code").asText())
                .isEqualTo("STILL_INVITED");

        call(admin, postJson("/api/users/" + id + "/invitation", ""), 200);
        String second = linkToken(mail.take(email));
        setPassword(first, "first-link-1", 410);
        setPassword(second, "second-link-2", 200);
        assertThat(call(admin, get("/api/users"), 200).findValues("invited").stream()
                .noneMatch(JsonNode::asBoolean)).isTrue();
        assertThat(call(admin, postJson("/api/users/" + id + "/invitation", ""), 422).get("code").asText())
                .isEqualTo("ALREADY_ACTIVE");
    }

    @Test
    void roleChangesTakeEffectWithTheNextSignIn() throws Exception {
        String admin = registerCompany("Promote Co");
        String email = "promoted-" + UUID.randomUUID() + "@example.com";
        String staff = inviteAndActivate(admin, email, "STAFF", "promo-pass-1");
        call(staff, get("/api/users"), 403);

        call(admin, patch("/api/users/" + idOf(admin, email))
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"), 200);
        call(staff, get("/api/users"), 401); // the old token, with the old role, has ended
        String promoted = login(email, "promo-pass-1", 200).get("accessToken").asText();
        call(promoted, get("/api/users"), 200);
    }

    private String idOf(String adminToken, String email) throws Exception {
        for (JsonNode user : call(adminToken, get("/api/users"), 200)) {
            if (user.get("email").asText().equals(email)) {
                return user.get("id").asText();
            }
        }
        throw new AssertionError("No user " + email);
    }

    private String staffOf(String adminToken) throws Exception {
        return inviteAndActivate(adminToken, "staff-" + UUID.randomUUID() + "@example.com", "STAFF", "staff-pass-1");
    }
}

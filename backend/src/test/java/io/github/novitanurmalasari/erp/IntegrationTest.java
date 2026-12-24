package io.github.novitanurmalasari.erp;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.novitanurmalasari.erp.mail.MailMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "app.jwt.secret=" + IntegrationTest.JWT_SECRET,
        "app.platform-admin.email=" + IntegrationTest.PLATFORM_ADMIN_EMAIL,
        "app.platform-admin.password=" + IntegrationTest.PLATFORM_ADMIN_PASSWORD,
        // All tests share one address; RateLimitTests checks the limits with their real values.
        "app.rate-limit.login-failures-per-ip=100000", "app.rate-limit.signups-per-ip=100000",
        "app.rate-limit.password-resets-per-hour=100000", "app.mail.base-url=http://erp.test" })
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, TestMailConfiguration.class })
abstract class IntegrationTest {

    static final String JWT_SECRET = "integration-test-secret-0123456789abcdef";
    static final String PLATFORM_ADMIN_EMAIL = "platform@test.example";
    static final String PLATFORM_ADMIN_PASSWORD = "platform-pass-1";
    private static final Pattern LINK = Pattern.compile("http://erp\\.test/set-password#([A-Za-z0-9_-]{43})");

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected ObjectMapper json;

    @Autowired
    protected RecordingMailDelivery mail;

    /** Registers a new company and returns its admin's bearer token. */
    protected String registerCompany(String company) throws Exception {
        return registerCompanyResponse(company).get("accessToken").asText();
    }

    /** Registers a new company; the admin's password is "secret-pass-1". Returns the token response. */
    protected JsonNode registerCompanyResponse(String company) throws Exception {
        String email = "admin-" + UUID.randomUUID() + "@example.com";
        String body = """
                {"companyName":"%s","fullName":"Admin %s","email":"%s","password":"secret-pass-1"}"""
                .formatted(company, company, email);
        MvcResult result = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn();
        if (result.getResponse().getStatus() != 201) {
            throw new AssertionError("Register failed: " + result.getResponse().getContentAsString());
        }
        return read(result);
    }

    /** Signs in and returns the response body, failing unless the status is as expected. */
    protected JsonNode login(String email, String password, int expectedStatus) throws Exception {
        MvcResult result = mvc.perform(postJson("/api/auth/login", """
                {"email":"%s","password":"%s"}""".formatted(email, password))).andReturn();
        if (result.getResponse().getStatus() != expectedStatus) {
            throw new AssertionError("Expected HTTP %d but got %d: %s".formatted(expectedStatus,
                    result.getResponse().getStatus(), result.getResponse().getContentAsString()));
        }
        return read(result);
    }

    protected String platformToken() throws Exception {
        return login(PLATFORM_ADMIN_EMAIL, PLATFORM_ADMIN_PASSWORD, 200).get("accessToken").asText();
    }

    /** Invites a colleague; the response is the new user, still without a password. */
    protected JsonNode invite(String adminToken, String email, String role) throws Exception {
        return call(adminToken, postJson("/api/users", """
                {"fullName":"New Colleague","email":"%s","role":"%s"}""".formatted(email, role)), 201);
    }

    /** Invites a colleague, opens the link in their e-mail, chooses the password and returns their token. */
    protected String inviteAndActivate(String adminToken, String email, String role, String password)
            throws Exception {
        invite(adminToken, email, role);
        return setPassword(linkToken(mail.take(email)), password, 200).get("accessToken").asText();
    }

    /** The token in the link of an invitation or password reset e-mail. */
    protected static String linkToken(MailMessage message) {
        Matcher matcher = LINK.matcher(message.body());
        if (!matcher.find()) {
            throw new AssertionError("No link in: " + message.body());
        }
        return matcher.group(1);
    }

    /** Chooses a password with a link token (POST /api/auth/password). */
    protected JsonNode setPassword(String token, String password, int expectedStatus) throws Exception {
        MvcResult result = mvc.perform(postJson("/api/auth/password", """
                {"token":"%s","password":"%s"}""".formatted(token, password))).andReturn();
        if (result.getResponse().getStatus() != expectedStatus) {
            throw new AssertionError("Expected HTTP %d but got %d: %s".formatted(expectedStatus,
                    result.getResponse().getStatus(), result.getResponse().getContentAsString()));
        }
        return read(result);
    }

    protected JsonNode call(String token, MockHttpServletRequestBuilder request, int expectedStatus) throws Exception {
        MvcResult result = mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn();
        int status = result.getResponse().getStatus();
        if (status != expectedStatus) {
            throw new AssertionError("Expected HTTP %d but got %d: %s".formatted(expectedStatus, status,
                    result.getResponse().getContentAsString()));
        }
        return read(result);
    }

    protected MockHttpServletRequestBuilder postJson(String url, String body) {
        return post(url).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    protected String createProduct(String token, String sku, String price, int stock) throws Exception {
        return call(token, postJson("/api/products", """
                {"sku":"%s","name":"Product %s","unitPrice":%s,"initialStock":%d}""".formatted(sku, sku, price, stock)),
                201).get("id").asText();
    }

    protected String createCustomer(String token, String name) throws Exception {
        return call(token, postJson("/api/customers", """
                {"name":"%s","email":"billing@example.com"}""".formatted(name)), 201).get("id").asText();
    }

    protected String createInvoice(String token, String customerId, String productId, int quantity) throws Exception {
        return call(token, postJson("/api/invoices", """
                {"customerId":"%s","dueDate":"2099-01-31","taxRate":11,
                 "lines":[{"productId":"%s","quantity":%d}]}""".formatted(customerId, productId, quantity)), 201)
                .get("id").asText();
    }

    protected int stockOf(String token, String productId) throws Exception {
        return call(token, get("/api/products/" + productId), 200).get("stockQuantity").asInt();
    }

    protected JsonNode read(MvcResult result) throws Exception {
        String content = result.getResponse().getContentAsString();
        return content.isEmpty() ? json.nullNode() : json.readTree(content);
    }
}

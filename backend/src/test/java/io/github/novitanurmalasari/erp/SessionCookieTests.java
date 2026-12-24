package io.github.novitanurmalasari.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.novitanurmalasari.erp.common.SecureTokens;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The browser session: HttpOnly cookies, CSRF protection, refresh token rotation and theft detection. */
class SessionCookieTests extends IntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void signingInSetsHttpOnlyStrictCookiesScopedToTheApi() throws Exception {
        String email = registerCompanyResponse("Cookie Co").get("user").get("email").asText();
        MvcResult result = mvc.perform(postJson("/api/auth/login", """
                {"email":"%s","password":"secret-pass-1"}""".formatted(email))).andReturn();
        List<String> cookies = result.getResponse().getHeaders(HttpHeaders.SET_COOKIE);

        assertThat(cookies).anySatisfy(cookie -> assertThat(cookie).startsWith("erp_access=")
                .contains("Path=/api;", "Max-Age=900", "Secure", "HttpOnly", "SameSite=Strict"));
        assertThat(cookies).anySatisfy(cookie -> assertThat(cookie).startsWith("erp_refresh=")
                .contains("Path=/api/auth;", "Max-Age=604800", "Secure", "HttpOnly", "SameSite=Strict"));
    }

    @Test
    void theCookieSignsInAndAChangeAlsoNeedsTheCsrfToken() throws Exception {
        Map<String, String> browser = signIn("Csrf Co");

        // The CSRF token cookie comes with the first response, readable by the app (not HttpOnly).
        String xsrf = browser.get("XSRF-TOKEN");
        assertThat(xsrf).isNotBlank();
        // Reading with only the cookies works.
        assertThat(mvc.perform(withCookies(get("/api/customers"), browser)).andReturn().getResponse().getStatus())
                .isEqualTo(200);

        // A change with only the cookie, as a forged cross-site form would send it, is refused.
        MvcResult forged = mvc.perform(withCookies(postJson("/api/customers", "{\"name\":\"Forged\"}"), browser))
                .andReturn();
        assertThat(forged.getResponse().getStatus()).isEqualTo(403);
        assertThat(json.readTree(forged.getResponse().getContentAsString()).get("code").asText())
                .isEqualTo("CSRF_REJECTED");

        // The app copies the cookie into the header, which another site cannot read or set.
        MvcResult real = mvc.perform(withCookies(postJson("/api/customers", "{\"name\":\"Real\"}"), browser)
                .header("X-XSRF-TOKEN", xsrf)).andReturn();
        assertThat(real.getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    void theCsrfTokenStaysTheSameSoParallelRequestsDoNotRefuseEachOther() throws Exception {
        Map<String, String> browser = signIn("Parallel Co");
        String xsrf = browser.get("XSRF-TOKEN");
        for (String name : List.of("First", "Second", "Third")) {
            MvcResult result = mvc.perform(withCookies(postJson("/api/customers", "{\"name\":\"" + name + "\"}"), browser)
                    .header("X-XSRF-TOKEN", xsrf)).andReturn();
            assertThat(result.getResponse().getStatus()).isEqualTo(201);
            assertThat(result.getResponse().getHeaders(HttpHeaders.SET_COOKIE)).noneMatch(c -> c.startsWith("XSRF-TOKEN="));
        }
    }

    @Test
    void anOutdatedCookieNeitherSignsInNorBlocksSigningInAgain() throws Exception {
        String email = registerCompanyResponse("Stale Co").get("user").get("email").asText();
        Cookie stale = new Cookie("erp_access", "not-a-valid-token");
        assertThat(mvc.perform(get("/api/products").cookie(stale)).andReturn().getResponse().getStatus())
                .isEqualTo(401);
        assertThat(mvc.perform(postJson("/api/auth/login", """
                {"email":"%s","password":"secret-pass-1"}""".formatted(email)).cookie(stale)).andReturn()
                .getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void aRefreshRotatesTheTokenAndKeepsItOutOfTheBody() throws Exception {
        Map<String, String> browser = signIn("Rotate Co");
        String first = browser.get("erp_refresh");

        MvcResult refreshed = refresh(first);
        assertThat(refreshed.getResponse().getStatus()).isEqualTo(200);
        JsonNode body = json.readTree(refreshed.getResponse().getContentAsString());
        assertThat(body.has("accessToken")).isFalse();
        assertThat(body.get("expiresIn").asInt()).isEqualTo(900);
        Map<String, String> renewed = cookies(refreshed);
        assertThat(renewed.get("erp_refresh")).isNotEqualTo(first);
        assertThat(mvc.perform(withCookies(get("/api/products"), renewed)).andReturn().getResponse().getStatus())
                .isEqualTo(200);

        // A second tab that sent the old token at the same moment is told to retry, not signed out.
        assertThat(code(refresh(first))).isEqualTo("REFRESH_SUPERSEDED");
        assertThat(refresh(renewed.get("erp_refresh")).getResponse().getStatus()).isEqualTo(200);
    }

    /** A refresh token that comes back long after it was used is a stolen copy: the sign-in ends everywhere. */
    @Test
    void aReusedRefreshTokenEndsTheWholeSignIn() throws Exception {
        Map<String, String> browser = signIn("Theft Co");
        String stolen = browser.get("erp_refresh");
        String current = cookies(refresh(stolen)).get("erp_refresh");
        jdbc.update("UPDATE public.refresh_tokens SET used_at = now() - interval '5 minutes' WHERE token_hash = ?",
                SecureTokens.hash(stolen));

        assertThat(code(refresh(stolen))).isEqualTo("SESSION_ENDED");
        // The rightful user's newer token of the same sign-in is revoked as well.
        assertThat(code(refresh(current))).isEqualTo("SESSION_ENDED");
        assertThat(call(platformToken(), get("/api/platform/audit"), 200).findValuesAsText("action"))
                .contains("SESSION_TOKEN_REUSED");
    }

    @Test
    void signingOutRevokesTheRefreshTokenAndClearsTheCookies() throws Exception {
        Map<String, String> browser = signIn("Logout Co");
        MvcResult logout = mvc.perform(post("/api/auth/logout").cookie(new Cookie("erp_refresh",
                browser.get("erp_refresh")))).andReturn();
        assertThat(logout.getResponse().getStatus()).isEqualTo(204);
        assertThat(logout.getResponse().getHeaders(HttpHeaders.SET_COOKIE))
                .filteredOn(cookie -> cookie.startsWith("erp_")).hasSize(2)
                .allSatisfy(cookie -> assertThat(cookie).contains("Max-Age=0"));
        assertThat(code(refresh(browser.get("erp_refresh")))).isEqualTo("SESSION_ENDED");
    }

    @Test
    void aPasswordChangeEndsTheOtherBrowsersSessions() throws Exception {
        JsonNode registered = registerCompanyResponse("Two Browsers Co");
        String email = registered.get("user").get("email").asText();
        Map<String, String> laptop = cookies(loginResult(email));
        Map<String, String> phone = cookies(loginResult(email));

        MvcResult changed = mvc.perform(postJson("/api/account/password", """
                {"currentPassword":"secret-pass-1","newPassword":"new-secret-2"}""")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + laptop.get("erp_access"))).andReturn();
        assertThat(changed.getResponse().getStatus()).isEqualTo(200);

        assertThat(code(refresh(phone.get("erp_refresh")))).isEqualTo("SESSION_ENDED");
        assertThat(refresh(cookies(changed).get("erp_refresh")).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void aSuspendedCompanyCannotRefresh() throws Exception {
        JsonNode registered = registerCompanyResponse("Refresh Suspended Co");
        Map<String, String> browser = cookies(loginResult(registered.get("user").get("email").asText()));
        call(platformToken(), postJson("/api/platform/companies/" + registered.get("user").get("tenantId").asText()
                + "/suspend", ""), 200);
        assertThat(code(refresh(browser.get("erp_refresh")))).isEqualTo("SESSION_ENDED");
    }

    private Map<String, String> signIn(String company) throws Exception {
        return cookies(loginResult(registerCompanyResponse(company).get("user").get("email").asText()));
    }

    private MvcResult loginResult(String email) throws Exception {
        MvcResult result = mvc.perform(postJson("/api/auth/login", """
                {"email":"%s","password":"secret-pass-1"}""".formatted(email))).andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        return result;
    }

    private MvcResult refresh(String refreshToken) throws Exception {
        return mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .cookie(new Cookie("erp_refresh", refreshToken))).andReturn();
    }

    private String code(MvcResult result) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        return json.readTree(result.getResponse().getContentAsString()).get("code").asText();
    }

    private static MockHttpServletRequestBuilder withCookies(MockHttpServletRequestBuilder request,
            Map<String, String> cookies) {
        cookies.forEach((name, value) -> request.cookie(new Cookie(name, value)));
        return request;
    }

    /** name -> value of every cookie the response sets. */
    private static Map<String, String> cookies(MvcResult result) {
        Map<String, String> cookies = new HashMap<>();
        for (String header : result.getResponse().getHeaders(HttpHeaders.SET_COOKIE)) {
            String pair = header.split(";", 2)[0];
            int equals = pair.indexOf('=');
            cookies.put(pair.substring(0, equals), pair.substring(equals + 1));
        }
        return cookies;
    }
}

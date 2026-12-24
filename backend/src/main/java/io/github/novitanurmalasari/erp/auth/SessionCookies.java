package io.github.novitanurmalasari.erp.auth;

import java.time.Duration;

import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * The browser session lives in two HttpOnly cookies, which scripts in the page cannot read, so
 * an injected script cannot steal them:
 * <ul>
 * <li>{@value #ACCESS}: the short-lived JWT, sent with every API call (path /api).</li>
 * <li>{@value #REFRESH}: the refresh token, sent only to /api/auth, where it is exchanged for
 * a new pair.</li>
 * </ul>
 * SameSite=Strict keeps both off requests started by other sites (CSRF); a CSRF token is
 * checked on top of that for every state-changing call (see SecurityConfig).
 */
@Component
public class SessionCookies {

    public static final String ACCESS = "erp_access";
    public static final String REFRESH = "erp_refresh";

    private final JwtProperties properties;

    SessionCookies(JwtProperties properties) {
        this.properties = properties;
    }

    ResponseCookie access(String token) {
        return cookie(ACCESS, token, "/api", properties.ttl());
    }

    ResponseCookie refresh(String token) {
        return cookie(REFRESH, token, "/api/auth", properties.refreshTtl());
    }

    ResponseCookie clearAccess() {
        return cookie(ACCESS, "", "/api", Duration.ZERO);
    }

    ResponseCookie clearRefresh() {
        return cookie(REFRESH, "", "/api/auth", Duration.ZERO);
    }

    private ResponseCookie cookie(String name, String value, String path, Duration maxAge) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(properties.cookieSecure())
                .sameSite("Strict")
                .path(path)
                .maxAge(maxAge)
                .build();
    }
}

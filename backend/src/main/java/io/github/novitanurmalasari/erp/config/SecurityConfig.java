package io.github.novitanurmalasari.erp.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import io.github.novitanurmalasari.erp.auth.JwtProperties;
import io.github.novitanurmalasari.erp.auth.SessionCookies;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration(proxyBeanMethods = false)
class SecurityConfig {

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    /**
     * Who may call what. Roles come from the token; AccountStatusFilter runs first and refuses
     * tokens of deactivated users, suspended companies and replaced passwords or roles.
     *
     * <ul>
     * <li>SUPER_ADMIN: only the platform endpoints. Its token has no company, so business
     * data is out of reach in any case.</li>
     * <li>ADMIN: everything of their company, including users, products, prices, stock
     * and voiding invoices.</li>
     * <li>STAFF: customers, and drafting, issuing and marking invoices paid; read-only
     * for the rest.</li>
     * </ul>
     *
     * <p>The web app is signed in with HttpOnly cookies, API clients with a bearer header.
     * A cookie is sent by the browser on its own, so a state-changing request that relies on
     * it must also carry the CSRF token: Angular copies the XSRF-TOKEN cookie into the
     * X-XSRF-TOKEN header, which a page of another site cannot do. Requests with a bearer
     * header need no CSRF token: no browser adds that header by itself.
     */
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JdbcTemplate jdbc, ObjectMapper json)
            throws Exception {
        ProblemWriter problems = new ProblemWriter(json);
        BearerTokenAuthenticationEntryPoint bearer = new BearerTokenAuthenticationEntryPoint();
        CookieCsrfTokenRepository csrfTokens = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfTokens.setCookieCustomizer(cookie -> cookie.sameSite("Strict"));
        return http
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokens)
                        .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler())
                        .requireCsrfProtectionMatcher(cookieSessionChange())
                        // Spring would issue a new CSRF token on every request, because with
                        // stateless JWTs each request counts as a fresh authentication. Then two
                        // requests in flight (two tabs, a double click) refuse each other with 403.
                        // A double-submit token gains nothing from rotating: it is not tied to a
                        // session, and SameSite=Strict already keeps other sites from sending it.
                        .sessionAuthenticationStrategy((authentication, request, response) -> { }))
                // Only after the CSRF check: the resource server exempts requests that carry a
                // bearer token from CSRF, so the cookie must not look like one before that.
                .addFilterAfter(new SessionCookieFilter(), CsrfFilter.class)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/**", "/actuator/health/**", "/actuator/info",
                                "/actuator/prometheus", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
                                "/error").permitAll()
                        .requestMatchers("/api/account", "/api/account/**").authenticated()
                        .requestMatchers("/api/platform/**").hasRole("SUPER_ADMIN")
                        .requestMatchers("/api/users", "/api/users/**", "/api/audit").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/products", "/api/products/*/stock-adjustments")
                                .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/products/*").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/invoices/*/void").hasRole("ADMIN")
                        .requestMatchers("/api/**").hasAnyRole("ADMIN", "STAFF")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth.jwt(Customizer.withDefaults())
                        .authenticationEntryPoint((request, response, ex) -> {
                            bearer.commence(request, response, ex); // sets the WWW-Authenticate header
                            problems.write(request, response, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
                                    "Sign in to continue.");
                        }))
                .exceptionHandling(errors -> errors.accessDeniedHandler((request, response, ex) -> {
                    if (ex instanceof CsrfException) {
                        problems.write(request, response, HttpStatus.FORBIDDEN, "CSRF_REJECTED",
                                "This page is out of date. Reload it and try again.");
                    } else {
                        problems.write(request, response, HttpStatus.FORBIDDEN, "ACCESS_DENIED",
                                "You do not have permission to do this.");
                    }
                }))
                .addFilterAfter(new AccountStatusFilter(jdbc, problems), BearerTokenAuthenticationFilter.class)
                .build();
    }

    /** A state-changing request that is signed in by the session cookie, not by a header. */
    private static RequestMatcher cookieSessionChange() {
        return request -> !SAFE_METHODS.contains(request.getMethod())
                && request.getHeader(HttpHeaders.AUTHORIZATION) == null
                && cookie(request, SessionCookies.ACCESS) != null
                && !request.getRequestURI().startsWith("/api/auth/");
    }

    /**
     * Lets the resource server read the access token from the session cookie, as if it were a
     * bearer header. Runs after the CSRF check (see above). Not on /api/auth/**: those
     * endpoints are public, and an expired cookie must not stand in the way of signing in again.
     */
    private static final class SessionCookieFilter extends OncePerRequestFilter {
        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            String token = cookie(request, SessionCookies.ACCESS);
            if (token == null || token.isBlank() || request.getHeader(HttpHeaders.AUTHORIZATION) != null
                    || request.getRequestURI().startsWith("/api/auth/")) {
                chain.doFilter(request, response);
                return;
            }
            String bearer = "Bearer " + token;
            chain.doFilter(new HttpServletRequestWrapper(request) {
                @Override
                public String getHeader(String name) {
                    return HttpHeaders.AUTHORIZATION.equalsIgnoreCase(name) ? bearer : super.getHeader(name);
                }

                @Override
                public Enumeration<String> getHeaders(String name) {
                    return HttpHeaders.AUTHORIZATION.equalsIgnoreCase(name)
                            ? Collections.enumeration(List.of(bearer)) : super.getHeaders(name);
                }
            }, response);
        }
    }

    private static String cookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        return cookies == null ? null : Arrays.stream(cookies).filter(c -> name.equals(c.getName()))
                .map(Cookie::getValue).findFirst().orElse(null);
    }

    /**
     * CSRF handling for a single-page app (as in the Spring Security reference): the token is
     * read raw from the X-XSRF-TOKEN header that Angular sends, and loaded on every request,
     * so the XSRF-TOKEN cookie is there before the app's first change.
     */
    private static final class SpaCsrfTokenRequestHandler implements CsrfTokenRequestHandler {

        private final CsrfTokenRequestHandler plain = new CsrfTokenRequestAttributeHandler();
        private final CsrfTokenRequestHandler xor = new XorCsrfTokenRequestAttributeHandler();

        @Override
        public void handle(HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> csrfToken) {
            xor.handle(request, response, csrfToken);
            csrfToken.get();
        }

        @Override
        public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
            String header = request.getHeader(csrfToken.getHeaderName());
            return (StringUtils.hasText(header) ? plain : xor).resolveCsrfTokenValue(request, csrfToken);
        }
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("roles");
        roles.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return converter;
    }

    @Bean
    JwtEncoder jwtEncoder(JwtProperties properties) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key(properties)));
    }

    @Bean
    JwtDecoder jwtDecoder(JwtProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key(properties))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.issuer()));
        return decoder;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private static SecretKey key(JwtProperties properties) {
        return new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }
}

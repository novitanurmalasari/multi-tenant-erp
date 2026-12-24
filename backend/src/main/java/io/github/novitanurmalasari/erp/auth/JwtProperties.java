package io.github.novitanurmalasari.erp.auth;

import java.time.Duration;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Settings of the session. Anyone who knows the secret can sign a token for any user of any
 * company, so it has no default and must come from the environment.
 *
 * @param ttl          lifetime of an access token; short, as it cannot be taken back on its own
 * @param refreshTtl   lifetime of a refresh token, i.e. how long a browser stays signed in unused
 * @param cookieSecure Secure flag of the session cookies; browsers accept it on http://localhost too
 */
@Validated
@ConfigurationProperties("app.jwt")
public record JwtProperties(@NotBlank @Size(min = 32) String secret, @NotBlank String issuer, @NotNull Duration ttl,
        @NotNull Duration refreshTtl, boolean cookieSecure) {
}

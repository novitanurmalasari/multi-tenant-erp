package io.github.novitanurmalasari.erp.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Whether anyone may create a company workspace from the sign-in page. Switch it off when
 * companies are onboarded only by the platform admin, as is usual for larger customers.
 */
@ConfigurationProperties("app.signup")
public record SignupProperties(boolean enabled) {
}

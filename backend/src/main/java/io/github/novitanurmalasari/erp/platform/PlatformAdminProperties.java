package io.github.novitanurmalasari.erp.platform;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The first platform administrator, created at startup when both e-mail and password are set
 * (PLATFORM_ADMIN_EMAIL / PLATFORM_ADMIN_PASSWORD). Leave them empty to create none.
 */
@ConfigurationProperties("app.platform-admin")
public record PlatformAdminProperties(String email, String password, String name) {

    boolean configured() {
        return email != null && !email.isBlank() && password != null && !password.isBlank();
    }
}

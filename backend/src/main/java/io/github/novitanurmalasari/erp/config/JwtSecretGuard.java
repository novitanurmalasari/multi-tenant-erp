package io.github.novitanurmalasari.erp.config;

import java.util.Arrays;

import io.github.novitanurmalasari.erp.auth.JwtProperties;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Refuses to start with a placeholder secret such as the one in docker-compose.yml, which
 * is public on GitHub, unless the demo profile is active.
 */
@Component
class JwtSecretGuard implements InitializingBean {

    private final JwtProperties properties;
    private final Environment environment;

    JwtSecretGuard(JwtProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        boolean demo = Arrays.asList(environment.getActiveProfiles()).contains("demo");
        if (!demo && properties.secret().toLowerCase().contains("change-me")) {
            throw new IllegalStateException(
                    "JWT_SECRET is a published placeholder. Set a random secret of at least 32 characters.");
        }
    }
}

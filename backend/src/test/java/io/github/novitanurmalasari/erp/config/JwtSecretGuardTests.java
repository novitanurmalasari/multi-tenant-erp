package io.github.novitanurmalasari.erp.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import io.github.novitanurmalasari.erp.auth.JwtProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class JwtSecretGuardTests {

    private static final String PLACEHOLDER = "docker-compose-demo-secret-change-me-please";

    @Test
    void refusesThePublishedPlaceholderOutsideTheDemoProfile() {
        assertThatThrownBy(() -> guard(PLACEHOLDER, new MockEnvironment()).afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    void acceptsThePlaceholderForTheDemoAndARealSecretAnywhere() {
        MockEnvironment demo = new MockEnvironment();
        demo.setActiveProfiles("demo");
        assertThatCode(() -> guard(PLACEHOLDER, demo).afterPropertiesSet()).doesNotThrowAnyException();
        assertThatCode(() -> guard("q8Zr2vNw6Lm1Xp4Tk9Hs3Bf7Yc5Jd0Ue", new MockEnvironment()).afterPropertiesSet())
                .doesNotThrowAnyException();
    }

    private static JwtSecretGuard guard(String secret, MockEnvironment environment) {
        return new JwtSecretGuard(new JwtProperties(secret, "erp-backend", Duration.ofMinutes(15),
                Duration.ofDays(7), true), environment);
    }
}

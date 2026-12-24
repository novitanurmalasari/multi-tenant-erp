package io.github.novitanurmalasari.erp.platform;

import java.time.Clock;

import io.github.novitanurmalasari.erp.auth.AppUser;
import io.github.novitanurmalasari.erp.auth.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Creates the configured platform administrator on the first start. */
@Component
@Order(0)
class PlatformAdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PlatformAdminBootstrap.class);

    private final PlatformAdminProperties properties;
    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    PlatformAdminBootstrap(PlatformAdminProperties properties, AppUserRepository users,
            PasswordEncoder passwordEncoder, Clock clock) {
        this.properties = properties;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.configured()) {
            return;
        }
        String email = properties.email().strip().toLowerCase();
        if (properties.password().length() < 8) {
            throw new IllegalStateException("PLATFORM_ADMIN_PASSWORD needs at least 8 characters");
        }
        if (users.existsByEmailIgnoreCase(email)) {
            return;
        }
        String name = properties.name() == null || properties.name().isBlank() ? "Platform Admin" : properties.name();
        users.save(AppUser.platformAdmin(name, email, passwordEncoder.encode(properties.password()), clock.instant()));
        log.info("Platform administrator {} created", email);
    }
}

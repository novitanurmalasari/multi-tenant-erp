package io.github.novitanurmalasari.erp.tenant;

import java.util.Optional;
import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** The tenant (company) of the signed-in user, read from the "tenant" claim of the JWT. */
public final class CurrentTenant {

    public static final String CLAIM = "tenant";

    private CurrentTenant() {
    }

    public static Optional<UUID> find() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwt) {
            String tenant = jwt.getToken().getClaimAsString(CLAIM);
            return Optional.ofNullable(tenant).map(UUID::fromString);
        }
        return Optional.empty();
    }

    public static UUID require() {
        return find().orElseThrow(() -> new IllegalStateException("No tenant in the security context"));
    }
}

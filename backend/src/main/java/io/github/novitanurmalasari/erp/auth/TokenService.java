package io.github.novitanurmalasari.erp.auth;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import io.github.novitanurmalasari.erp.tenant.CurrentTenant;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class TokenService {

    /** The user's session version when the token was issued; see AppUser#getSessionVersion. */
    public static final String SESSION_CLAIM = "sv";

    private final JwtEncoder encoder;
    private final JwtProperties properties;
    private final Clock clock;

    TokenService(JwtEncoder encoder, JwtProperties properties, Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.clock = clock;
    }

    /** A SUPER_ADMIN's token has no "tenant" claim, so it can never open a company's schema. */
    String issue(AppUser user) {
        Instant now = clock.instant();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(properties.ttl()))
                .claim("roles", List.of(user.getRole().name()))
                .claim("name", user.getFullName())
                .claim(SESSION_CLAIM, user.getSessionVersion());
        if (user.getTenant() != null) {
            claims.claim(CurrentTenant.CLAIM, user.getTenant().getId().toString());
        }
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }

    long ttlSeconds() {
        return properties.ttl().toSeconds();
    }
}

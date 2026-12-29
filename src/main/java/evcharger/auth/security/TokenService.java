package evcharger.auth.security;

import evcharger.auth.config.AuthProperties;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class TokenService {
    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final AuthProperties properties;
    private final JwtKeys keys;

    public TokenService(JwtEncoder encoder, JwtDecoder decoder, AuthProperties properties, JwtKeys keys) {
        this.encoder = encoder;
        this.decoder = decoder;
        this.properties = properties;
        this.keys = keys;
    }

    public record IssuedToken(String value, Instant expiresAt, Duration ttl) {
    }

    public record UserTokenSubject(UUID userId, String email, String name, UUID organizationId, String organizationCode,
                                   UUID platformId, String platformCode, Set<String> roles, String clientId) {
    }

    public IssuedToken issueUserToken(UserTokenSubject subject) {
        JwtClaimsSet.Builder builder = baseClaims(subject.userId().toString(),
                subject.clientId() == null ? properties.jwt().issuer() : subject.clientId())
                .claim(Claims.TOKEN_TYPE, "USER")
                .claim(Claims.NAME, subject.name())
                .claim(Claims.ROLES, List.copyOf(subject.roles()));
        if (subject.email() != null) {
            builder.claim(Claims.EMAIL, subject.email());
        }
        if (subject.clientId() != null) {
            builder.claim(Claims.CLIENT_ID, subject.clientId());
        }
        if (subject.organizationId() != null) {
            builder.claim(Claims.ORG_ID, subject.organizationId().toString());
            builder.claim(Claims.ORG_CODE, subject.organizationCode());
        }
        if (subject.platformId() != null) {
            builder.claim(Claims.PLATFORM_ID, subject.platformId().toString());
            builder.claim(Claims.PLATFORM_CODE, subject.platformCode());
        }
        return sign(builder.build());
    }

    public IssuedToken issueClientToken(String clientId, String scopes) {
        JwtClaimsSet.Builder builder = baseClaims(clientId, clientId)
                .claim(Claims.TOKEN_TYPE, "SERVICE")
                .claim(Claims.CLIENT_ID, clientId)
                .claim(Claims.ROLES, List.of(Roles.SERVICE));
        if (scopes != null && !scopes.isBlank()) {
            builder.claim(Claims.SCOPE, scopes);
        }
        return sign(builder.build());
    }

    /** Verifies signature, issuer, expiry and token use; throws JwtException when invalid. */
    public Jwt decode(String token) {
        return decoder.decode(token);
    }

    private JwtClaimsSet.Builder baseClaims(String subject, String audience) {
        Instant now = Instant.now();
        return JwtClaimsSet.builder()
                .issuer(properties.jwt().issuer())
                .subject(subject)
                .audience(List.of(audience))
                .issuedAt(now)
                .expiresAt(now.plus(properties.jwt().accessTokenTtl()))
                .id(UUID.randomUUID().toString())
                .claim(Claims.TOKEN_USE, Claims.TOKEN_USE_ACCESS);
    }

    private IssuedToken sign(JwtClaimsSet claims) {
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(keys.signingKey().getKeyID()).build();
        Jwt jwt = encoder.encode(JwtEncoderParameters.from(header, claims));
        return new IssuedToken(jwt.getTokenValue(), jwt.getExpiresAt(), properties.jwt().accessTokenTtl());
    }
}

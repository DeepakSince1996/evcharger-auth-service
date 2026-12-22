package evcharger.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.util.List;

@ConfigurationProperties(prefix = "auth")
public record AuthProperties(
        @DefaultValue Jwt jwt,
        @DefaultValue Platform platform,
        @DefaultValue Login login,
        @DefaultValue Cors cors) {

    public record Jwt(
            @DefaultValue("evcharger-auth") String issuer,
            @DefaultValue("15m") Duration accessTokenTtl,
            @DefaultValue("14d") Duration refreshTokenTtl,
            String privateKey,
            String publicKey,
            String keyId) {
    }

    /** The organization whose ADMIN members act as platform administrators. */
    public record Platform(
            @DefaultValue("EVPLATFORM") String orgCode,
            @DefaultValue("EV Platform") String orgName,
            @DefaultValue("Platform Admin") String adminName,
            @DefaultValue("admin@evcharger.local") String adminEmail,
            String adminPassword) {
    }

    public record Login(@DefaultValue("5") int maxFailedAttempts) {
    }

    public record Cors(@DefaultValue List<String> allowedOrigins) {
    }
}

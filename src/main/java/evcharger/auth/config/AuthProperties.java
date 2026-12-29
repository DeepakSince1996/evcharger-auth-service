package evcharger.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.util.List;

@ConfigurationProperties(prefix = "auth")
public record AuthProperties(
        @DefaultValue Jwt jwt,
        @DefaultValue SuperAdmin superAdmin,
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

    /** The application super user: the bootstrap root of the platform/organization hierarchy. */
    public record SuperAdmin(
            @DefaultValue("Super Admin") String name,
            @DefaultValue("admin@evcharger.local") String email,
            String password) {
    }

    public record Login(@DefaultValue("5") int maxFailedAttempts) {
    }

    public record Cors(@DefaultValue List<String> allowedOrigins) {
    }
}

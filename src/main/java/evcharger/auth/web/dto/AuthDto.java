package evcharger.auth.web.dto;

import code.document.annotation.Doc;
import evcharger.auth.web.ApiResponse;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public final class AuthDto {
    private AuthDto() {
    }

    @Doc(name = "LoginRequest", description = "Password login credentials.")
    public record LoginRequest(
            @Doc(required = true, nullable = false, description = "Email address or phone number of the user.", example = "alice@acme.test")
            @NotBlank String identifier,
            @Doc(required = true, nullable = false, description = "Account password.", example = "AlicePassw0rd")
            @NotBlank String password,
            @Doc(description = "Registered WEB_APP client the user logs in through; becomes the token audience.", example = "hub-ui")
            String clientId) {
    }

    @Doc(name = "RefreshRequest", description = "Refresh token to rotate.")
    public record RefreshRequest(
            @Doc(required = true, nullable = false, description = "Refresh token issued at login or by a previous refresh.")
            @NotBlank String refreshToken) {
    }

    @Doc(name = "LogoutRequest", description = "Refresh token to revoke.")
    public record LogoutRequest(
            @Doc(required = true, nullable = false, description = "Refresh token to revoke.")
            @NotBlank String refreshToken) {
    }

    @Doc(name = "ClientTokenRequest", description = "Credentials of a registered SERVICE client.")
    public record ClientTokenRequest(
            @Doc(required = true, nullable = false, description = "Client id of the SERVICE client.", example = "hub-service")
            @NotBlank String clientId,
            @Doc(required = true, nullable = false, description = "Client secret, shown once at registration or rotation.")
            @NotBlank String clientSecret) {
    }

    @Doc(name = "TokenResponse", description = "Issued token pair.")
    public record TokenResponse(
            @Doc(description = "RS256-signed JWT access token.")
            String accessToken,
            @Doc(description = "Token type to use in the Authorization header.", example = "Bearer")
            String tokenType,
            @Doc(description = "Access token lifetime in seconds.", example = "900")
            long expiresIn,
            @Doc(description = "Rotating refresh token; absent for service tokens.")
            String refreshToken,
            @Doc(description = "Space separated scopes; only present for service tokens.")
            String scope) {
    }

    /** Documents the full {@code {payload, responseStatus}} envelope for token-issuing endpoints; never constructed. */
    @Doc(name = "TokenResponseEnvelope", description = "Envelope wrapping an issued token pair.")
    public record TokenResponseEnvelope(
            @Doc(description = "The issued tokens.")
            TokenResponse payload,
            @Doc(description = "Outcome of the call.")
            ApiResponse.Status responseStatus) {
    }

    @Doc(name = "ValidateRequest", description = "Token to authenticate.")
    public record ValidateRequest(
            @Doc(required = true, nullable = false, description = "Access token to validate.")
            @NotBlank String token,
            @Doc(description = "Expected audience (client id); the token is inactive when it differs.", example = "hub-ui")
            String audience) {
    }

    @Doc(name = "TokenInfo", description = "Live authentication result for a token.")
    public record TokenInfo(
            @Doc(description = "True when the token is valid and its subject is still allowed to sign in.")
            boolean active,
            @Doc(description = "Why the token is inactive, e.g. AUDIENCE_MISMATCH; absent when active.")
            String reason,
            @Doc(description = "USER or SERVICE.")
            String tokenType,
            @Doc(description = "User id, or client id for service tokens.")
            String subject,
            @Doc(description = "Email of the user.")
            String email,
            @Doc(description = "Display name of the user.")
            String name,
            @Doc(description = "Client the token was issued for.")
            String clientId,
            @Doc(description = "Organization the user belongs to.")
            UUID organizationId,
            @Doc(description = "Code of the organization the user belongs to.")
            String organizationCode,
            @Doc(description = "Platform (OEM) the user belongs to.")
            UUID platformId,
            @Doc(description = "Code of the platform the user belongs to.")
            String platformCode,
            @Doc(description = "Roles held by the subject.")
            Set<String> roles,
            @Doc(description = "Scopes of a service token.")
            String scope,
            @Doc(description = "Expiry time of the token.")
            Instant expiresAt) {

        public static TokenInfo inactive(String reason) {
            return new TokenInfo(false, reason, null, null, null, null, null, null, null, null, null, null, null, null);
        }
    }

    /** Documents the full {@code {payload, responseStatus}} envelope for the validate-token endpoint; never constructed. */
    @Doc(name = "TokenInfoEnvelope", description = "Envelope wrapping a TokenInfo.")
    public record TokenInfoEnvelope(
            @Doc(description = "The live authentication result.")
            TokenInfo payload,
            @Doc(description = "Outcome of the call.")
            ApiResponse.Status responseStatus) {
    }

    /**
     * @param organizationId organization the caller wants to act on; null when not org-scoped
     * @param requiredRoles  any one of these roles grants access; empty means no role requirement
     */
    @Doc(name = "AuthorizeRequest", description = "Authorization question for a token.")
    public record AuthorizeRequest(
            @Doc(required = true, nullable = false, description = "Access token of the caller.")
            @NotBlank String token,
            @Doc(description = "Organization the caller wants to act on; omit when the action is not organization scoped.")
            UUID organizationId,
            @Doc(description = "Any one of these roles grants access; empty means no role requirement.", example = "ADMIN")
            Set<String> requiredRoles) {
    }

    @Doc(name = "AuthorizeResponse", description = "Authorization decision.")
    public record AuthorizeResponse(
            @Doc(description = "True when the caller may perform the action.")
            boolean allowed,
            @Doc(description = "Why access was denied; absent when allowed.")
            String reason,
            @Doc(description = "User id, or client id for service tokens.")
            String subject,
            @Doc(description = "Organization of the caller.")
            UUID organizationId,
            @Doc(description = "Platform (OEM) of the caller.")
            UUID platformId,
            @Doc(description = "Roles held by the caller.")
            Set<String> roles) {
    }

    /** Documents the full {@code {payload, responseStatus}} envelope for the authorize endpoint; never constructed. */
    @Doc(name = "AuthorizeResponseEnvelope", description = "Envelope wrapping an AuthorizeResponse.")
    public record AuthorizeResponseEnvelope(
            @Doc(description = "The authorization decision.")
            AuthorizeResponse payload,
            @Doc(description = "Outcome of the call.")
            ApiResponse.Status responseStatus) {
    }
}

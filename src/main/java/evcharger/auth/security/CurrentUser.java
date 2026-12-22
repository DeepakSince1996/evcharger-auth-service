package evcharger.auth.security;

import evcharger.auth.exception.ApiException;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** The authenticated caller of a management API, derived from the verified access token. */
public record CurrentUser(UUID userId, String clientId, UUID organizationId, Set<String> roles) {

    public static CurrentUser from(Jwt jwt) {
        List<String> roleClaim = jwt.getClaimAsStringList(Claims.ROLES);
        Set<String> roles = roleClaim == null ? Set.of() : Set.copyOf(roleClaim);
        boolean service = roles.contains(Roles.SERVICE);
        String orgId = jwt.getClaimAsString(Claims.ORG_ID);
        return new CurrentUser(
                service ? null : UUID.fromString(jwt.getSubject()),
                service ? jwt.getSubject() : jwt.getClaimAsString(Claims.CLIENT_ID),
                orgId == null ? null : UUID.fromString(orgId),
                roles);
    }

    public boolean isService() {
        return roles.contains(Roles.SERVICE);
    }

    public boolean isPlatformAdmin() {
        return roles.contains(Roles.PLATFORM_ADMIN);
    }

    public UUID requireUserId() {
        if (userId == null) {
            throw ApiException.forbidden("USER_TOKEN_REQUIRED", "This operation requires a user token");
        }
        return userId;
    }

    public void requirePlatformAdmin() {
        if (!isPlatformAdmin()) {
            throw ApiException.forbidden("FORBIDDEN", "Platform administrator access required");
        }
    }

    /** Org ADMIN of the given organization, or a platform admin. */
    public void requireOrgAdmin(UUID orgId) {
        if (isPlatformAdmin()) {
            return;
        }
        if (userId == null || !orgId.equals(organizationId) || !roles.contains("ADMIN")) {
            throw ApiException.forbidden("FORBIDDEN", "Organization administrator access required");
        }
    }

    /** Any member of the given organization, a platform admin, or a registered service (read access). */
    public void requireOrgReader(UUID orgId) {
        if (isPlatformAdmin() || isService()) {
            return;
        }
        if (organizationId == null || !orgId.equals(organizationId)) {
            throw ApiException.forbidden("FORBIDDEN", "Not a member of this organization");
        }
    }
}

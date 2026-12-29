package evcharger.auth.security;

import evcharger.auth.exception.ApiException;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** The authenticated caller of a management API, derived from the verified access token. */
public record CurrentUser(UUID userId, String clientId, UUID organizationId, UUID platformId, Set<String> roles) {

    public static CurrentUser from(Jwt jwt) {
        List<String> roleClaim = jwt.getClaimAsStringList(Claims.ROLES);
        Set<String> roles = roleClaim == null ? Set.of() : Set.copyOf(roleClaim);
        boolean service = roles.contains(Roles.SERVICE);
        String orgId = jwt.getClaimAsString(Claims.ORG_ID);
        String platformId = jwt.getClaimAsString(Claims.PLATFORM_ID);
        return new CurrentUser(
                service ? null : UUID.fromString(jwt.getSubject()),
                service ? jwt.getSubject() : jwt.getClaimAsString(Claims.CLIENT_ID),
                orgId == null ? null : UUID.fromString(orgId),
                platformId == null ? null : UUID.fromString(platformId),
                roles);
    }

    public boolean isService() {
        return roles.contains(Roles.SERVICE);
    }

    /** The application super user: above every platform and organization. */
    public boolean isSuperAdmin() {
        return roles.contains(Roles.SUPER_ADMIN);
    }

    public boolean isPlatformAdmin() {
        return roles.contains(Roles.PLATFORM_ADMIN);
    }

    public boolean isPlatformUser() {
        return roles.contains(Roles.PLATFORM_USER);
    }

    /** ADMIN or USER member of a platform. */
    public boolean isPlatformMember() {
        return isPlatformAdmin() || isPlatformUser();
    }

    /** The super user, or the ADMIN of the given platform. */
    public boolean isPlatformAdminOf(UUID platformId) {
        return isSuperAdmin() || (isPlatformAdmin() && platformId.equals(this.platformId));
    }

    /** The super user, or an ADMIN or USER member of the given platform. */
    public boolean isPlatformMemberOf(UUID platformId) {
        return isSuperAdmin() || (isPlatformMember() && platformId.equals(this.platformId));
    }

    /** Org ADMIN of the given organization. */
    public boolean isOrgAdminOf(UUID orgId) {
        return userId != null && orgId.equals(organizationId) && roles.contains("ADMIN");
    }

    /** Any member of the given organization. */
    public boolean isOrgMemberOf(UUID orgId) {
        return organizationId != null && orgId.equals(organizationId);
    }

    public UUID requireUserId() {
        if (userId == null) {
            throw ApiException.forbidden("USER_TOKEN_REQUIRED", "This operation requires a user token");
        }
        return userId;
    }

    public void requireSuperAdmin() {
        if (!isSuperAdmin()) {
            throw ApiException.forbidden("FORBIDDEN", "Application super user access required");
        }
    }

    /** The super user, or the ADMIN of the given platform. */
    public void requirePlatformAdminOf(UUID platformId) {
        if (!isPlatformAdminOf(platformId)) {
            throw ApiException.forbidden("FORBIDDEN", "Platform administrator access required");
        }
    }

    /** The super user, or an ADMIN or USER member of the given platform. */
    public void requirePlatformMemberOf(UUID platformId) {
        if (!isPlatformMemberOf(platformId)) {
            throw ApiException.forbidden("FORBIDDEN", "Platform member access required");
        }
    }

    /** Org ADMIN of the given organization, the ADMIN of its owning platform, or the super user. */
    public void requireOrgAdmin(UUID orgId, UUID platformId) {
        if (isPlatformAdminOf(platformId)) {
            return;
        }
        if (!isOrgAdminOf(orgId)) {
            throw ApiException.forbidden("FORBIDDEN", "Organization administrator access required");
        }
    }

    /** Any member of the given organization, a member of its owning platform, the super user, or a registered service. */
    public void requireOrgReader(UUID orgId, UUID platformId) {
        if (isPlatformMemberOf(platformId) || isService()) {
            return;
        }
        if (!isOrgMemberOf(orgId)) {
            throw ApiException.forbidden("FORBIDDEN", "Not a member of this organization");
        }
    }
}

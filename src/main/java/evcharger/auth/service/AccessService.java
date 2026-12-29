package evcharger.auth.service;

import evcharger.auth.repository.OrgMemberRepository;
import evcharger.auth.repository.OrgMemberRoleRepository;
import evcharger.auth.repository.PlatformMemberRepository;
import evcharger.auth.repository.PlatformMemberRoleRepository;
import evcharger.auth.security.Roles;
import evcharger.enums.auth.OrgMembershipStatus;
import evcharger.enums.auth.OrgStatus;
import evcharger.enums.auth.PlatformMembershipStatus;
import evcharger.enums.auth.PlatformRole;
import evcharger.enums.auth.PlatformStatus;
import evcharger.enums.auth.UserAccountStatus;
import evcharger.model.auth.org.OrgMember;
import evcharger.model.auth.org.Organization;
import evcharger.model.auth.platform.Platform;
import evcharger.model.auth.platform.PlatformMember;
import evcharger.model.auth.user.UserAccount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Resolves a user's place in the platform/organization hierarchy and effective roles, and whether they may sign in. */
@Service
public class AccessService {
    private final OrgMemberRepository members;
    private final OrgMemberRoleRepository memberRoles;
    private final PlatformMemberRepository platformMembers;
    private final PlatformMemberRoleRepository platformMemberRoles;

    public AccessService(OrgMemberRepository members, OrgMemberRoleRepository memberRoles,
                         PlatformMemberRepository platformMembers, PlatformMemberRoleRepository platformMemberRoles) {
        this.members = members;
        this.memberRoles = memberRoles;
        this.platformMembers = platformMembers;
        this.platformMemberRoles = platformMemberRoles;
    }

    /**
     * @param member       non-null only for an organization member
     * @param platformMember non-null only for a platform member
     * @param roles        token role names (UserRole/PlatformRole names plus synthetic roles)
     * @param denialReason non-null when the user must not be issued or keep using tokens
     */
    public record AccessContext(UserAccount user, OrgMember member, Organization organization,
                                PlatformMember platformMember, Platform platform, Set<String> roles,
                                String denialReason) {
        public boolean allowed() {
            return denialReason == null;
        }
    }

    @Transactional(readOnly = true)
    public AccessContext resolve(UserAccount user) {
        if (user.getStatus() != UserAccountStatus.ACTIVE) {
            return new AccessContext(user, null, null, null, null, Set.of(), "USER_NOT_ACTIVE");
        }
        if (Boolean.TRUE.equals(user.getSuperAdmin())) {
            return new AccessContext(user, null, null, null, null, Set.of(Roles.SUPER_ADMIN), null);
        }
        Optional<PlatformMember> platformMembership = platformMembers.findByUserId(user.getId());
        if (platformMembership.isPresent()) {
            return resolvePlatformMember(user, platformMembership.get());
        }
        Optional<OrgMember> membership = members.findByUserId(user.getId());
        if (membership.isEmpty()) {
            return new AccessContext(user, null, null, null, null, Set.of(Roles.DRIVER), null);
        }
        return resolveOrgMember(user, membership.get());
    }

    private AccessContext resolvePlatformMember(UserAccount user, PlatformMember member) {
        Platform platform = member.getPlatform();
        if (member.getStatus() != PlatformMembershipStatus.ACTIVE) {
            return new AccessContext(user, null, null, member, platform, Set.of(), "MEMBERSHIP_NOT_ACTIVE");
        }
        if (platform.getStatus() != PlatformStatus.ACTIVE) {
            return new AccessContext(user, null, null, member, platform, Set.of(), "PLATFORM_NOT_ACTIVE");
        }
        Set<String> roles = platformMemberRoles.findByMemberId(member.getId()).stream()
                .map(r -> r.getRole() == PlatformRole.ADMIN ? Roles.PLATFORM_ADMIN : Roles.PLATFORM_USER)
                .collect(Collectors.toCollection(HashSet::new));
        return new AccessContext(user, null, null, member, platform, Set.copyOf(roles), null);
    }

    private AccessContext resolveOrgMember(UserAccount user, OrgMember member) {
        Organization org = member.getOrganization();
        Set<String> roles = memberRoles.findByMemberId(member.getId()).stream()
                .map(r -> r.getRole().name())
                .collect(Collectors.toCollection(HashSet::new));
        if (member.getStatus() != OrgMembershipStatus.ACTIVE) {
            return new AccessContext(user, member, org, null, null, Set.of(), "MEMBERSHIP_NOT_ACTIVE");
        }
        if (org.getStatus() != OrgStatus.ACTIVE) {
            return new AccessContext(user, member, org, null, null, Set.of(), "ORGANIZATION_NOT_ACTIVE");
        }
        return new AccessContext(user, member, org, null, null, Set.copyOf(roles), null);
    }
}

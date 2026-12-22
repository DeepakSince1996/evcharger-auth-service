package evcharger.auth.service;

import evcharger.auth.config.AuthProperties;
import evcharger.auth.repository.OrgMemberRepository;
import evcharger.auth.repository.OrgMemberRoleRepository;
import evcharger.auth.security.Roles;
import evcharger.enums.auth.OrgMembershipStatus;
import evcharger.enums.auth.OrgStatus;
import evcharger.enums.auth.UserAccountStatus;
import evcharger.enums.auth.UserRole;
import evcharger.model.auth.org.OrgMember;
import evcharger.model.auth.org.Organization;
import evcharger.model.auth.user.UserAccount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Resolves a user's organization membership and effective roles, and whether they may currently sign in. */
@Service
public class AccessService {
    private final OrgMemberRepository members;
    private final OrgMemberRoleRepository memberRoles;
    private final AuthProperties properties;

    public AccessService(OrgMemberRepository members, OrgMemberRoleRepository memberRoles, AuthProperties properties) {
        this.members = members;
        this.memberRoles = memberRoles;
        this.properties = properties;
    }

    /**
     * @param member       null for users that belong to no organization
     * @param roles        token role names (UserRole names plus synthetic roles)
     * @param denialReason non-null when the user must not be issued or keep using tokens
     */
    public record AccessContext(UserAccount user, OrgMember member, Organization organization, Set<String> roles,
                                String denialReason) {
        public boolean allowed() {
            return denialReason == null;
        }
    }

    @Transactional(readOnly = true)
    public AccessContext resolve(UserAccount user) {
        if (user.getStatus() != UserAccountStatus.ACTIVE) {
            return new AccessContext(user, null, null, Set.of(), "USER_NOT_ACTIVE");
        }
        Optional<OrgMember> membership = members.findByUserId(user.getId());
        if (membership.isEmpty()) {
            return new AccessContext(user, null, null, Set.of(Roles.DRIVER), null);
        }
        OrgMember member = membership.get();
        Organization org = member.getOrganization();
        Set<String> roles = memberRoles.findByMemberId(member.getId()).stream()
                .map(r -> r.getRole().name())
                .collect(Collectors.toCollection(HashSet::new));
        if (member.getStatus() != OrgMembershipStatus.ACTIVE) {
            return new AccessContext(user, member, org, Set.of(), "MEMBERSHIP_NOT_ACTIVE");
        }
        if (org.getStatus() != OrgStatus.ACTIVE) {
            return new AccessContext(user, member, org, Set.of(), "ORGANIZATION_NOT_ACTIVE");
        }
        if (org.getOrgCode().equals(properties.platform().orgCode()) && roles.contains(UserRole.ADMIN.name())) {
            roles.add(Roles.PLATFORM_ADMIN);
        }
        return new AccessContext(user, member, org, Set.copyOf(roles), null);
    }
}

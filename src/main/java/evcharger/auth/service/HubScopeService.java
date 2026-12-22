package evcharger.auth.service;

import evcharger.auth.exception.ApiException;
import evcharger.auth.repository.OrgMemberRepository;
import evcharger.auth.repository.OrgMemberRoleRepository;
import evcharger.auth.web.dto.AuthDto.AuthorizeRequest;
import evcharger.auth.web.dto.HubScopeDto.HubAccess;
import evcharger.auth.web.dto.HubScopeDto.HubScope;
import evcharger.enums.auth.OrgMembershipStatus;
import evcharger.enums.auth.UserRole;
import evcharger.model.auth.org.OrgMember;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class HubScopeService {
    private final AuthService auth;
    private final OrgMemberRepository members;
    private final OrgMemberRoleRepository roles;
    private final JdbcTemplate jdbc;

    public HubScopeService(AuthService auth, OrgMemberRepository members, OrgMemberRoleRepository roles,
                           JdbcTemplate jdbc) {
        this.auth = auth;
        this.members = members;
        this.roles = roles;
        this.jdbc = jdbc;
    }

    @Transactional
    public HubScope replace(String token, UUID orgId, UUID memberId, HubScope scope) {
        requireAdmin(token, orgId);
        OrgMember member = members.findForUpdate(memberId, orgId)
                .filter(m -> m.getStatus() != OrgMembershipStatus.REMOVED)
                .orElseThrow(() -> ApiException.notFound("Member"));
        Set<UserRole> currentRoles = roles.findByMemberId(memberId).stream()
                .map(role -> role.getRole()).collect(Collectors.toSet());
        if (!scope.hubIds().isEmpty() && !currentRoles.contains(UserRole.HUB_MANAGER)
                && !currentRoles.contains(UserRole.HUB_OWNER)) {
            throw ApiException.badRequest("ROLE_REQUIRED", "Hub assignments require HUB_MANAGER or HUB_OWNER");
        }
        if (!scope.hubGroupIds().isEmpty() && !currentRoles.contains(UserRole.HUB_GROUP_MANAGER)) {
            throw ApiException.badRequest("ROLE_REQUIRED", "Group assignments require HUB_GROUP_MANAGER");
        }
        jdbc.update("delete from member_hub_scope where org_member_id = ?", member.getId());
        for (UUID id : scope.hubIds()) {
            jdbc.update("insert into member_hub_scope (org_member_id, scope_type, scope_id) values (?, 'HUB', ?)",
                    member.getId(), id);
        }
        for (UUID id : scope.hubGroupIds()) {
            jdbc.update("insert into member_hub_scope (org_member_id, scope_type, scope_id) values (?, 'HUB_GROUP', ?)",
                    member.getId(), id);
        }
        return scope;
    }

    @Transactional(readOnly = true)
    public HubScope get(String token, UUID orgId, UUID memberId) {
        requireAdmin(token, orgId);
        return read(member(orgId, memberId).getId());
    }

    @Transactional(readOnly = true)
    public HubAccess access(String token, UUID orgId) {
        var info = auth.introspect(token, null);
        if (!info.active() || !"USER".equals(info.tokenType())) {
            throw ApiException.unauthorized("INVALID_TOKEN", "A valid user token is required");
        }
        Set<String> currentRoles = info.roles();
        if (currentRoles.contains("PLATFORM_ADMIN")) {
            return new HubAccess(true, Set.of(), Set.of());
        }
        if (!orgId.equals(info.organizationId())) {
            throw ApiException.forbidden("ORGANIZATION_MISMATCH", "Not a member of this organization");
        }
        if (currentRoles.contains("ADMIN")) {
            return new HubAccess(true, Set.of(), Set.of());
        }
        var member = members.findByUserId(UUID.fromString(info.subject()))
                .orElseThrow(() -> ApiException.forbidden("FORBIDDEN", "Membership required"));
        HubScope assigned = read(member.getId());
        boolean hubRole = currentRoles.contains("HUB_MANAGER") || currentRoles.contains("HUB_OWNER");
        boolean groupRole = currentRoles.contains("HUB_GROUP_MANAGER");
        return new HubAccess(false, hubRole ? assigned.hubIds() : Set.of(),
                groupRole ? assigned.hubGroupIds() : Set.of());
    }

    private void requireAdmin(String token, UUID orgId) {
        var result = auth.authorize(new AuthorizeRequest(token, orgId, Set.of("ADMIN")));
        if (!result.allowed()) {
            throw ApiException.forbidden("FORBIDDEN", "Organization administrator access required");
        }
    }

    private OrgMember member(UUID orgId, UUID memberId) {
        return members.findByIdAndOrganizationId(memberId, orgId)
                .filter(m -> m.getStatus() != OrgMembershipStatus.REMOVED)
                .orElseThrow(() -> ApiException.notFound("Member"));
    }

    private HubScope read(UUID memberId) {
        Set<UUID> hubs = Set.copyOf(jdbc.queryForList(
                "select scope_id from member_hub_scope where org_member_id = ? and scope_type = 'HUB'",
                UUID.class, memberId));
        Set<UUID> groups = Set.copyOf(jdbc.queryForList(
                "select scope_id from member_hub_scope where org_member_id = ? and scope_type = 'HUB_GROUP'",
                UUID.class, memberId));
        return new HubScope(hubs, groups);
    }
}

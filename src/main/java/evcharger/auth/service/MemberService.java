package evcharger.auth.service;

import evcharger.auth.exception.ApiException;
import evcharger.auth.repository.OrgMemberRepository;
import evcharger.auth.repository.OrgMemberRoleRepository;
import evcharger.auth.repository.RefreshTokenRepository;
import evcharger.auth.repository.OrganizationRepository;
import evcharger.auth.security.CurrentUser;
import evcharger.auth.web.dto.OrgDto.AddMemberRequest;
import evcharger.auth.web.dto.OrgDto.MemberResponse;
import evcharger.auth.web.dto.OrgDto.PageResponse;
import evcharger.auth.web.dto.OrgDto.UpdateMemberRequest;
import evcharger.enums.auth.OrgMembershipStatus;
import evcharger.enums.auth.OrgStatus;
import evcharger.enums.auth.UserRole;
import evcharger.enums.common.CustomerSegment;
import evcharger.model.auth.org.OrgMember;
import evcharger.model.auth.org.OrgMemberRole;
import evcharger.model.auth.org.Organization;
import evcharger.model.auth.user.UserAccount;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class MemberService {
    private final OrganizationRepository organizations;
    private final OrgMemberRepository members;
    private final OrgMemberRoleRepository memberRoles;
    private final RefreshTokenRepository refreshTokens;
    private final UserProvisioner provisioner;
    private final JdbcTemplate jdbc;

    public MemberService(OrganizationRepository organizations, OrgMemberRepository members,
                         OrgMemberRoleRepository memberRoles, RefreshTokenRepository refreshTokens,
                         UserProvisioner provisioner, JdbcTemplate jdbc) {
        this.organizations = organizations;
        this.members = members;
        this.memberRoles = memberRoles;
        this.refreshTokens = refreshTokens;
        this.provisioner = provisioner;
        this.jdbc = jdbc;
    }

    @Transactional
    public MemberResponse add(UUID orgId, AddMemberRequest request, CurrentUser actor) {
        requireOrgAdminClaim(actor, orgId);
        Organization org = requireOrganization(orgId);
        actor.requireOrgAdmin(orgId, org.getPlatform().getId());
        if (org.getStatus() != OrgStatus.ACTIVE) {
            throw ApiException.conflict("ORGANIZATION_NOT_ACTIVE", "Members can only be added to an active organization");
        }
        return provision(org, request.fullName(), request.email(), request.phone(), request.password(),
                request.title(), request.roles(), actor.userId());
    }

    /** Creates the user account, password, membership and roles; shared with organization onboarding. */
    @Transactional
    public MemberResponse provision(Organization org, String fullName, String email, String phone, String password,
                                    String title, Set<UserRole> roles, UUID actorId) {
        UserAccount user = provisioner.createUser(fullName, email, phone, CustomerSegment.STAFF, actorId);
        String generated = password == null || password.isBlank() ? provisioner.generatePassword() : null;
        provisioner.setPassword(user, generated != null ? generated : password);

        OrgMember member = new OrgMember();
        member.setUser(user);
        member.setOrganization(org);
        member.setStatus(OrgMembershipStatus.ACTIVE);
        member.setTitle(title);
        member.setCreatedBy(actorId);
        members.save(member);
        saveRoles(member, roles, actorId);
        return toResponse(member, roles).withTemporaryPassword(generated);
    }

    @Transactional(readOnly = true)
    public PageResponse<MemberResponse> list(UUID orgId, Pageable pageable, CurrentUser actor) {
        requireOrgReaderClaim(actor, orgId);
        Organization org = requireOrganization(orgId);
        actor.requireOrgReader(orgId, org.getPlatform().getId());
        Page<OrgMember> page = members.findByOrganization(orgId, OrgMembershipStatus.REMOVED, pageable);
        Map<UUID, Set<UserRole>> rolesByMember = memberRoles
                .findByMemberIds(page.getContent().stream().map(OrgMember::getId).toList()).stream()
                .collect(Collectors.groupingBy(r -> r.getOrgMember().getId(),
                        Collectors.mapping(OrgMemberRole::getRole, Collectors.toSet())));
        List<MemberResponse> content = page.getContent().stream()
                .map(m -> toResponse(m, rolesByMember.getOrDefault(m.getId(), Set.of())))
                .toList();
        return new PageResponse<>(content, page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public MemberResponse get(UUID orgId, UUID memberId, CurrentUser actor) {
        requireOrgReaderClaim(actor, orgId);
        OrgMember member = find(orgId, memberId);
        actor.requireOrgReader(orgId, member.getOrganization().getPlatform().getId());
        return toResponse(member, currentRoles(member));
    }

    @Transactional
    public MemberResponse update(UUID orgId, UUID memberId, UpdateMemberRequest request, CurrentUser actor) {
        requireOrgAdminClaim(actor, orgId);
        OrgMember member = findForUpdate(orgId, memberId);
        actor.requireOrgAdmin(orgId, member.getOrganization().getPlatform().getId());
        Set<UserRole> currentRoles = currentRoles(member);
        Set<UserRole> newRoles = request.roles() == null ? currentRoles : request.roles();
        OrgMembershipStatus newStatus = request.status() == null ? member.getStatus() : request.status();
        if (newStatus == OrgMembershipStatus.REMOVED) {
            throw ApiException.badRequest("USE_DELETE", "Use DELETE to remove a member");
        }
        if (newRoles.isEmpty()) {
            throw ApiException.badRequest("ROLES_REQUIRED", "A member needs at least one role");
        }
        ensureAdminRemains(member, currentRoles, newRoles, newStatus);

        if (request.roles() != null) {
            if (!newRoles.contains(UserRole.HUB_MANAGER) && !newRoles.contains(UserRole.HUB_OWNER)) {
                jdbc.update("delete from member_hub_scope where org_member_id = ? and scope_type = 'HUB'", memberId);
            }
            if (!newRoles.contains(UserRole.HUB_GROUP_MANAGER)) {
                jdbc.update("delete from member_hub_scope where org_member_id = ? and scope_type = 'HUB_GROUP'", memberId);
            }
            memberRoles.findByMemberId(memberId).stream()
                    .filter(r -> !newRoles.contains(r.getRole()))
                    .forEach(memberRoles::delete);
            Set<UserRole> toAdd = EnumSet.noneOf(UserRole.class);
            toAdd.addAll(newRoles);
            toAdd.removeAll(currentRoles);
            saveRoles(member, toAdd, actor.userId());
        }
        if (request.title() != null) {
            member.setTitle(request.title());
        }
        if (newStatus != member.getStatus()) {
            member.setStatus(newStatus);
            if (newStatus != OrgMembershipStatus.ACTIVE) {
                refreshTokens.revokeAllForUser(member.getUser().getId(), Instant.now());
            }
        }
        member.setUpdatedBy(actor.userId());
        return toResponse(member, newRoles);
    }

    @Transactional
    public void remove(UUID orgId, UUID memberId, CurrentUser actor) {
        requireOrgAdminClaim(actor, orgId);
        OrgMember member = findForUpdate(orgId, memberId);
        actor.requireOrgAdmin(orgId, member.getOrganization().getPlatform().getId());
        Set<UserRole> currentRoles = currentRoles(member);
        ensureAdminRemains(member, currentRoles, Set.of(), OrgMembershipStatus.REMOVED);
        memberRoles.deleteAll(memberRoles.findByMemberId(memberId));
        jdbc.update("delete from member_hub_scope where org_member_id = ?", memberId);
        member.setStatus(OrgMembershipStatus.REMOVED);
        member.setUpdatedBy(actor.userId());
        refreshTokens.revokeAllForUser(member.getUser().getId(), Instant.now());
    }

    @Transactional
    public MemberResponse resetPassword(UUID orgId, UUID memberId, CurrentUser actor) {
        requireOrgAdminClaim(actor, orgId);
        OrgMember member = find(orgId, memberId);
        actor.requireOrgAdmin(orgId, member.getOrganization().getPlatform().getId());
        String temporary = provisioner.generatePassword();
        provisioner.setPassword(member.getUser(), temporary);
        return toResponse(member, currentRoles(member)).withTemporaryPassword(temporary);
    }

    private void ensureAdminRemains(OrgMember member, Set<UserRole> currentRoles, Set<UserRole> newRoles,
                                    OrgMembershipStatus newStatus) {
        boolean isActiveAdmin = member.getStatus() == OrgMembershipStatus.ACTIVE && currentRoles.contains(UserRole.ADMIN);
        boolean staysActiveAdmin = newStatus == OrgMembershipStatus.ACTIVE && newRoles.contains(UserRole.ADMIN);
        if (isActiveAdmin && !staysActiveAdmin && memberRoles.countByOrganizationAndRoleAndMemberStatus(
                member.getOrganization().getId(), UserRole.ADMIN, OrgMembershipStatus.ACTIVE) <= 1) {
            throw ApiException.conflict("LAST_ADMIN", "The organization must keep at least one active ADMIN");
        }
    }

    private void saveRoles(OrgMember member, Set<UserRole> roles, UUID actorId) {
        for (UserRole role : roles) {
            OrgMemberRole entity = new OrgMemberRole();
            entity.setOrgMember(member);
            entity.setRole(role);
            entity.setCreatedBy(actorId);
            memberRoles.save(entity);
        }
    }

    private Set<UserRole> currentRoles(OrgMember member) {
        return memberRoles.findByMemberId(member.getId()).stream()
                .map(OrgMemberRole::getRole)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(UserRole.class)));
    }

    private OrgMember find(UUID orgId, UUID memberId) {
        return members.findByIdAndOrganizationId(memberId, orgId)
                .filter(m -> m.getStatus() != OrgMembershipStatus.REMOVED)
                .orElseThrow(() -> ApiException.notFound("Member"));
    }

    private OrgMember findForUpdate(UUID orgId, UUID memberId) {
        return members.findForUpdate(memberId, orgId)
                .filter(m -> m.getStatus() != OrgMembershipStatus.REMOVED)
                .orElseThrow(() -> ApiException.notFound("Member"));
    }

    private Organization requireOrganization(UUID orgId) {
        return organizations.findById(orgId).orElseThrow(() -> ApiException.notFound("Organization"));
    }

    // Cheap, claims-only rejection before touching the database, so a caller with no possible claim to this
    // organization (not a platform member, not a service, not this exact org) never learns whether it exists.
    private void requireOrgReaderClaim(CurrentUser actor, UUID orgId) {
        if (!actor.isSuperAdmin() && !actor.isPlatformMember() && !actor.isService() && !actor.isOrgMemberOf(orgId)) {
            throw ApiException.forbidden("FORBIDDEN", "Not a member of this organization");
        }
    }

    private void requireOrgAdminClaim(CurrentUser actor, UUID orgId) {
        if (!actor.isSuperAdmin() && !actor.isPlatformAdmin() && !actor.isOrgAdminOf(orgId)) {
            throw ApiException.forbidden("FORBIDDEN", "Organization administrator access required");
        }
    }

    private MemberResponse toResponse(OrgMember member, Set<UserRole> roles) {
        UserAccount user = member.getUser();
        return new MemberResponse(member.getId(), user.getId(), user.getFullName(), user.getEmail(), user.getPhone(),
                member.getStatus(), member.getTitle(), Set.copyOf(roles), null);
    }
}

package evcharger.auth.service;

import evcharger.auth.exception.ApiException;
import evcharger.auth.repository.PlatformMemberRepository;
import evcharger.auth.repository.PlatformMemberRoleRepository;
import evcharger.auth.repository.PlatformRepository;
import evcharger.auth.repository.RefreshTokenRepository;
import evcharger.auth.security.CurrentUser;
import evcharger.auth.web.dto.PlatformDto.AddPlatformMemberRequest;
import evcharger.auth.web.dto.PlatformDto.PlatformMemberResponse;
import evcharger.auth.web.dto.OrgDto.PageResponse;
import evcharger.auth.web.dto.PlatformDto.UpdatePlatformMemberRequest;
import evcharger.enums.auth.PlatformMembershipStatus;
import evcharger.enums.auth.PlatformRole;
import evcharger.enums.common.CustomerSegment;
import evcharger.model.auth.platform.Platform;
import evcharger.model.auth.platform.PlatformMember;
import evcharger.model.auth.platform.PlatformMemberRole;
import evcharger.model.auth.user.UserAccount;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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
public class PlatformMemberService {
    private final PlatformRepository platforms;
    private final PlatformMemberRepository members;
    private final PlatformMemberRoleRepository memberRoles;
    private final RefreshTokenRepository refreshTokens;
    private final UserProvisioner provisioner;

    public PlatformMemberService(PlatformRepository platforms, PlatformMemberRepository members,
                                 PlatformMemberRoleRepository memberRoles, RefreshTokenRepository refreshTokens,
                                 UserProvisioner provisioner) {
        this.platforms = platforms;
        this.members = members;
        this.memberRoles = memberRoles;
        this.refreshTokens = refreshTokens;
        this.provisioner = provisioner;
    }

    @Transactional
    public PlatformMemberResponse add(UUID platformId, AddPlatformMemberRequest request, CurrentUser actor) {
        actor.requirePlatformAdminOf(platformId);
        Platform platform = requirePlatform(platformId);
        return provision(platform, request.fullName(), request.email(), request.phone(), request.password(),
                request.title(), request.roles(), actor.userId());
    }

    /** Creates the user account, password, membership and roles; shared with platform onboarding. */
    @Transactional
    public PlatformMemberResponse provision(Platform platform, String fullName, String email, String phone,
                                            String password, String title, Set<PlatformRole> roles, UUID actorId) {
        UserAccount user = provisioner.createUser(fullName, email, phone, CustomerSegment.STAFF, actorId);
        String generated = password == null || password.isBlank() ? provisioner.generatePassword() : null;
        provisioner.setPassword(user, generated != null ? generated : password);

        PlatformMember member = new PlatformMember();
        member.setUser(user);
        member.setPlatform(platform);
        member.setStatus(PlatformMembershipStatus.ACTIVE);
        member.setTitle(title);
        member.setCreatedBy(actorId);
        members.save(member);
        saveRoles(member, roles, actorId);
        return toResponse(member, roles).withTemporaryPassword(generated);
    }

    @Transactional(readOnly = true)
    public PageResponse<PlatformMemberResponse> list(UUID platformId, Pageable pageable, CurrentUser actor) {
        actor.requirePlatformMemberOf(platformId);
        requirePlatform(platformId);
        Page<PlatformMember> page = members.findByPlatform(platformId, PlatformMembershipStatus.REMOVED, pageable);
        Map<UUID, Set<PlatformRole>> rolesByMember = memberRoles
                .findByMemberIds(page.getContent().stream().map(PlatformMember::getId).toList()).stream()
                .collect(Collectors.groupingBy(r -> r.getPlatformMember().getId(),
                        Collectors.mapping(PlatformMemberRole::getRole, Collectors.toSet())));
        List<PlatformMemberResponse> content = page.getContent().stream()
                .map(m -> toResponse(m, rolesByMember.getOrDefault(m.getId(), Set.of())))
                .toList();
        return new PageResponse<>(content, page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public PlatformMemberResponse get(UUID platformId, UUID memberId, CurrentUser actor) {
        actor.requirePlatformMemberOf(platformId);
        PlatformMember member = find(platformId, memberId);
        return toResponse(member, currentRoles(member));
    }

    @Transactional
    public PlatformMemberResponse update(UUID platformId, UUID memberId, UpdatePlatformMemberRequest request,
                                         CurrentUser actor) {
        actor.requirePlatformAdminOf(platformId);
        PlatformMember member = findForUpdate(platformId, memberId);
        Set<PlatformRole> currentRoles = currentRoles(member);
        Set<PlatformRole> newRoles = request.roles() == null ? currentRoles : request.roles();
        PlatformMembershipStatus newStatus = request.status() == null ? member.getStatus() : request.status();
        if (newStatus == PlatformMembershipStatus.REMOVED) {
            throw ApiException.badRequest("USE_DELETE", "Use DELETE to remove a member");
        }
        if (newRoles.isEmpty()) {
            throw ApiException.badRequest("ROLES_REQUIRED", "A member needs at least one role");
        }
        ensureAdminRemains(member, currentRoles, newRoles, newStatus);

        if (request.roles() != null) {
            memberRoles.findByMemberId(memberId).stream()
                    .filter(r -> !newRoles.contains(r.getRole()))
                    .forEach(memberRoles::delete);
            Set<PlatformRole> toAdd = EnumSet.noneOf(PlatformRole.class);
            toAdd.addAll(newRoles);
            toAdd.removeAll(currentRoles);
            saveRoles(member, toAdd, actor.userId());
        }
        if (request.title() != null) {
            member.setTitle(request.title());
        }
        if (newStatus != member.getStatus()) {
            member.setStatus(newStatus);
            if (newStatus != PlatformMembershipStatus.ACTIVE) {
                refreshTokens.revokeAllForUser(member.getUser().getId(), Instant.now());
            }
        }
        member.setUpdatedBy(actor.userId());
        return toResponse(member, newRoles);
    }

    @Transactional
    public void remove(UUID platformId, UUID memberId, CurrentUser actor) {
        actor.requirePlatformAdminOf(platformId);
        PlatformMember member = findForUpdate(platformId, memberId);
        Set<PlatformRole> currentRoles = currentRoles(member);
        ensureAdminRemains(member, currentRoles, Set.of(), PlatformMembershipStatus.REMOVED);
        memberRoles.deleteAll(memberRoles.findByMemberId(memberId));
        member.setStatus(PlatformMembershipStatus.REMOVED);
        member.setUpdatedBy(actor.userId());
        refreshTokens.revokeAllForUser(member.getUser().getId(), Instant.now());
    }

    @Transactional
    public PlatformMemberResponse resetPassword(UUID platformId, UUID memberId, CurrentUser actor) {
        actor.requirePlatformAdminOf(platformId);
        PlatformMember member = find(platformId, memberId);
        String temporary = provisioner.generatePassword();
        provisioner.setPassword(member.getUser(), temporary);
        return toResponse(member, currentRoles(member)).withTemporaryPassword(temporary);
    }

    private void ensureAdminRemains(PlatformMember member, Set<PlatformRole> currentRoles, Set<PlatformRole> newRoles,
                                    PlatformMembershipStatus newStatus) {
        boolean isActiveAdmin = member.getStatus() == PlatformMembershipStatus.ACTIVE && currentRoles.contains(PlatformRole.ADMIN);
        boolean staysActiveAdmin = newStatus == PlatformMembershipStatus.ACTIVE && newRoles.contains(PlatformRole.ADMIN);
        if (isActiveAdmin && !staysActiveAdmin && memberRoles.countByPlatformAndRoleAndMemberStatus(
                member.getPlatform().getId(), PlatformRole.ADMIN, PlatformMembershipStatus.ACTIVE) <= 1) {
            throw ApiException.conflict("LAST_ADMIN", "The platform must keep at least one active ADMIN");
        }
    }

    private void saveRoles(PlatformMember member, Set<PlatformRole> roles, UUID actorId) {
        for (PlatformRole role : roles) {
            PlatformMemberRole entity = new PlatformMemberRole();
            entity.setPlatformMember(member);
            entity.setRole(role);
            entity.setCreatedBy(actorId);
            memberRoles.save(entity);
        }
    }

    private Set<PlatformRole> currentRoles(PlatformMember member) {
        return memberRoles.findByMemberId(member.getId()).stream()
                .map(PlatformMemberRole::getRole)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(PlatformRole.class)));
    }

    private PlatformMember find(UUID platformId, UUID memberId) {
        return members.findByIdAndPlatformId(memberId, platformId)
                .filter(m -> m.getStatus() != PlatformMembershipStatus.REMOVED)
                .orElseThrow(() -> ApiException.notFound("Platform member"));
    }

    private PlatformMember findForUpdate(UUID platformId, UUID memberId) {
        return members.findForUpdate(memberId, platformId)
                .filter(m -> m.getStatus() != PlatformMembershipStatus.REMOVED)
                .orElseThrow(() -> ApiException.notFound("Platform member"));
    }

    private Platform requirePlatform(UUID platformId) {
        return platforms.findById(platformId).orElseThrow(() -> ApiException.notFound("Platform"));
    }

    private PlatformMemberResponse toResponse(PlatformMember member, Set<PlatformRole> roles) {
        UserAccount user = member.getUser();
        return new PlatformMemberResponse(member.getId(), user.getId(), user.getFullName(), user.getEmail(),
                user.getPhone(), member.getStatus(), member.getTitle(), Set.copyOf(roles), null);
    }
}

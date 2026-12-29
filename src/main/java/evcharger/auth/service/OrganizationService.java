package evcharger.auth.service;

import evcharger.auth.exception.ApiException;
import evcharger.auth.repository.OrganizationRepository;
import evcharger.auth.repository.PlatformRepository;
import evcharger.auth.security.CurrentUser;
import evcharger.auth.web.dto.OrgDto.MemberResponse;
import evcharger.auth.web.dto.OrgDto.OnboardOrganizationRequest;
import evcharger.auth.web.dto.OrgDto.OnboardResponse;
import evcharger.auth.web.dto.OrgDto.OrganizationResponse;
import evcharger.auth.web.dto.OrgDto.PageResponse;
import evcharger.auth.web.dto.OrgDto.UpdateOrganizationRequest;
import evcharger.enums.auth.OrgStatus;
import evcharger.enums.auth.UserRole;
import evcharger.model.auth.org.Organization;
import evcharger.model.auth.platform.Platform;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class OrganizationService {
    private final OrganizationRepository organizations;
    private final PlatformRepository platforms;
    private final MemberService memberService;

    public OrganizationService(OrganizationRepository organizations, PlatformRepository platforms,
                               MemberService memberService) {
        this.organizations = organizations;
        this.platforms = platforms;
        this.memberService = memberService;
    }

    /** Onboards an organization under a platform, together with its first ADMIN member. */
    @Transactional
    public OnboardResponse onboard(OnboardOrganizationRequest request, CurrentUser actor) {
        Platform platform = findPlatform(request.platformId());
        actor.requirePlatformMemberOf(platform.getId());
        String orgCode = request.orgCode().trim().toUpperCase(Locale.ROOT);
        if (organizations.existsByOrgCode(orgCode)) {
            throw ApiException.conflict("ORG_CODE_IN_USE", "An organization with this code already exists");
        }
        Organization org = createOrganization(platform, orgCode, request.legalName(), request.displayName(),
                request.supportEmail(), request.supportPhone(), request.billingEmail(), actor.userId());
        MemberResponse admin = memberService.provision(org, request.admin().fullName(), request.admin().email(),
                request.admin().phone(), request.admin().password(), request.admin().title(),
                Set.of(UserRole.ADMIN), actor.userId());
        return new OnboardResponse(OrganizationResponse.from(org), admin);
    }

    @Transactional
    public Organization createOrganization(Platform platform, String orgCode, String legalName, String displayName,
                                           String supportEmail, String supportPhone, String billingEmail, UUID actorId) {
        Organization org = new Organization();
        org.setPlatform(platform);
        org.setOrgCode(orgCode);
        org.setLegalName(legalName.trim());
        org.setDisplayName(displayName.trim());
        org.setStatus(OrgStatus.ACTIVE);
        org.setSupportEmail(UserProvisioner.normalizeEmail(supportEmail));
        org.setSupportPhone(UserProvisioner.normalizePhone(supportPhone));
        org.setBillingEmail(UserProvisioner.normalizeEmail(billingEmail));
        org.setCreatedBy(actorId);
        return organizations.save(org);
    }

    /** Lists organizations: every one for the super user, a platform's own for its members, nobody else. */
    @Transactional(readOnly = true)
    public PageResponse<OrganizationResponse> list(Pageable pageable, CurrentUser actor) {
        Page<Organization> page;
        if (actor.isSuperAdmin()) {
            page = organizations.findAll(pageable);
        } else if (actor.isPlatformMember() && actor.platformId() != null) {
            page = organizations.findByPlatformId(actor.platformId(), pageable);
        } else {
            throw ApiException.forbidden("FORBIDDEN", "Platform member access required");
        }
        return new PageResponse<>(page.getContent().stream().map(OrganizationResponse::from).toList(),
                page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public OrganizationResponse get(UUID id, CurrentUser actor) {
        // Cheap, claims-only rejection before touching the database, so a caller with no possible claim to this
        // organization (not a platform member, not a service, not this exact org) never learns whether it exists.
        if (!actor.isSuperAdmin() && !actor.isPlatformMember() && !actor.isService() && !actor.isOrgMemberOf(id)) {
            throw ApiException.forbidden("FORBIDDEN", "Not a member of this organization");
        }
        Organization org = find(id);
        actor.requireOrgReader(id, org.getPlatform().getId());
        return OrganizationResponse.from(org);
    }

    @Transactional
    public OrganizationResponse update(UUID id, UpdateOrganizationRequest request, CurrentUser actor) {
        if (!actor.isSuperAdmin() && !actor.isPlatformAdmin() && !actor.isOrgAdminOf(id)) {
            throw ApiException.forbidden("FORBIDDEN", "Organization administrator access required");
        }
        Organization org = find(id);
        actor.requireOrgAdmin(id, org.getPlatform().getId());
        if (request.legalName() != null) {
            org.setLegalName(request.legalName().trim());
        }
        if (request.displayName() != null) {
            org.setDisplayName(request.displayName().trim());
        }
        if (request.supportEmail() != null) {
            org.setSupportEmail(UserProvisioner.normalizeEmail(request.supportEmail()));
        }
        if (request.supportPhone() != null) {
            org.setSupportPhone(UserProvisioner.normalizePhone(request.supportPhone()));
        }
        if (request.billingEmail() != null) {
            org.setBillingEmail(UserProvisioner.normalizeEmail(request.billingEmail()));
        }
        org.setUpdatedBy(actor.userId());
        return OrganizationResponse.from(org);
    }

    @Transactional
    public OrganizationResponse setStatus(UUID id, OrgStatus status, CurrentUser actor) {
        if (!actor.isSuperAdmin() && !actor.isPlatformAdmin()) {
            throw ApiException.forbidden("FORBIDDEN", "Platform administrator access required");
        }
        Organization org = find(id);
        actor.requirePlatformAdminOf(org.getPlatform().getId());
        org.setStatus(status);
        org.setUpdatedBy(actor.userId());
        return OrganizationResponse.from(org);
    }

    private Organization find(UUID id) {
        return organizations.findById(id).orElseThrow(() -> ApiException.notFound("Organization"));
    }

    private Platform findPlatform(UUID id) {
        return platforms.findById(id).orElseThrow(() -> ApiException.notFound("Platform"));
    }
}

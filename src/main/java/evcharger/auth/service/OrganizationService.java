package evcharger.auth.service;

import evcharger.auth.config.AuthProperties;
import evcharger.auth.exception.ApiException;
import evcharger.auth.repository.OrganizationRepository;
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
    private final MemberService memberService;
    private final AuthProperties properties;

    public OrganizationService(OrganizationRepository organizations, MemberService memberService,
                               AuthProperties properties) {
        this.organizations = organizations;
        this.memberService = memberService;
        this.properties = properties;
    }

    /** Onboards an organization together with its first ADMIN member. */
    @Transactional
    public OnboardResponse onboard(OnboardOrganizationRequest request, CurrentUser actor) {
        actor.requirePlatformAdmin();
        String orgCode = request.orgCode().trim().toUpperCase(Locale.ROOT);
        if (organizations.existsByOrgCode(orgCode)) {
            throw ApiException.conflict("ORG_CODE_IN_USE", "An organization with this code already exists");
        }
        Organization org = createOrganization(orgCode, request.legalName(), request.displayName(),
                request.supportEmail(), request.supportPhone(), request.billingEmail(), actor.userId());
        MemberResponse admin = memberService.provision(org, request.admin().fullName(), request.admin().email(),
                request.admin().phone(), request.admin().password(), request.admin().title(),
                Set.of(UserRole.ADMIN), actor.userId());
        return new OnboardResponse(OrganizationResponse.from(org), admin);
    }

    @Transactional
    public Organization createOrganization(String orgCode, String legalName, String displayName, String supportEmail,
                                           String supportPhone, String billingEmail, UUID actorId) {
        Organization org = new Organization();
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

    @Transactional(readOnly = true)
    public PageResponse<OrganizationResponse> list(Pageable pageable, CurrentUser actor) {
        actor.requirePlatformAdmin();
        Page<Organization> page = organizations.findAll(pageable);
        return new PageResponse<>(page.getContent().stream().map(OrganizationResponse::from).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public OrganizationResponse get(UUID id, CurrentUser actor) {
        actor.requireOrgReader(id);
        return OrganizationResponse.from(find(id));
    }

    @Transactional
    public OrganizationResponse update(UUID id, UpdateOrganizationRequest request, CurrentUser actor) {
        actor.requireOrgAdmin(id);
        Organization org = find(id);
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
        actor.requirePlatformAdmin();
        Organization org = find(id);
        if (org.getOrgCode().equals(properties.platform().orgCode()) && status != OrgStatus.ACTIVE) {
            throw ApiException.conflict("PLATFORM_ORG_PROTECTED", "The platform organization cannot be deactivated");
        }
        org.setStatus(status);
        org.setUpdatedBy(actor.userId());
        return OrganizationResponse.from(org);
    }

    private Organization find(UUID id) {
        return organizations.findById(id).orElseThrow(() -> ApiException.notFound("Organization"));
    }
}

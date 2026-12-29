package evcharger.auth.service;

import evcharger.auth.exception.ApiException;
import evcharger.auth.repository.PlatformRepository;
import evcharger.auth.security.CurrentUser;
import evcharger.auth.web.dto.PlatformDto.OnboardPlatformRequest;
import evcharger.auth.web.dto.PlatformDto.OnboardPlatformResponse;
import evcharger.auth.web.dto.PlatformDto.PlatformMemberResponse;
import evcharger.auth.web.dto.PlatformDto.PlatformResponse;
import evcharger.auth.web.dto.OrgDto.PageResponse;
import evcharger.auth.web.dto.PlatformDto.UpdatePlatformRequest;
import evcharger.enums.auth.PlatformRole;
import evcharger.enums.auth.PlatformStatus;
import evcharger.model.auth.platform.Platform;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class PlatformService {
    private final PlatformRepository platforms;
    private final PlatformMemberService memberService;

    public PlatformService(PlatformRepository platforms, PlatformMemberService memberService) {
        this.platforms = platforms;
        this.memberService = memberService;
    }

    /** Onboards a platform (OEM) together with its first ADMIN member; the application super user only. */
    @Transactional
    public OnboardPlatformResponse onboard(OnboardPlatformRequest request, CurrentUser actor) {
        actor.requireSuperAdmin();
        String platformCode = request.platformCode().trim().toUpperCase(Locale.ROOT);
        if (platforms.existsByPlatformCode(platformCode)) {
            throw ApiException.conflict("PLATFORM_CODE_IN_USE", "A platform with this code already exists");
        }
        Platform platform = createPlatform(platformCode, request.legalName(), request.displayName(),
                request.supportEmail(), request.supportPhone(), request.billingEmail(), actor.userId());
        PlatformMemberResponse admin = memberService.provision(platform, request.admin().fullName(),
                request.admin().email(), request.admin().phone(), request.admin().password(), request.admin().title(),
                Set.of(PlatformRole.ADMIN), actor.userId());
        return new OnboardPlatformResponse(PlatformResponse.from(platform), admin);
    }

    @Transactional
    public Platform createPlatform(String platformCode, String legalName, String displayName, String supportEmail,
                                   String supportPhone, String billingEmail, UUID actorId) {
        Platform platform = new Platform();
        platform.setPlatformCode(platformCode);
        platform.setLegalName(legalName.trim());
        platform.setDisplayName(displayName.trim());
        platform.setStatus(PlatformStatus.ACTIVE);
        platform.setSupportEmail(UserProvisioner.normalizeEmail(supportEmail));
        platform.setSupportPhone(UserProvisioner.normalizePhone(supportPhone));
        platform.setBillingEmail(UserProvisioner.normalizeEmail(billingEmail));
        platform.setCreatedBy(actorId);
        return platforms.save(platform);
    }

    /** Lists every platform; the application super user only. */
    @Transactional(readOnly = true)
    public PageResponse<PlatformResponse> list(Pageable pageable, CurrentUser actor) {
        actor.requireSuperAdmin();
        Page<Platform> page = platforms.findAll(pageable);
        return new PageResponse<>(page.getContent().stream().map(PlatformResponse::from).toList(),
                page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public PlatformResponse get(UUID id, CurrentUser actor) {
        actor.requirePlatformMemberOf(id);
        return PlatformResponse.from(find(id));
    }

    @Transactional
    public PlatformResponse update(UUID id, UpdatePlatformRequest request, CurrentUser actor) {
        actor.requirePlatformAdminOf(id);
        Platform platform = find(id);
        if (request.legalName() != null) {
            platform.setLegalName(request.legalName().trim());
        }
        if (request.displayName() != null) {
            platform.setDisplayName(request.displayName().trim());
        }
        if (request.supportEmail() != null) {
            platform.setSupportEmail(UserProvisioner.normalizeEmail(request.supportEmail()));
        }
        if (request.supportPhone() != null) {
            platform.setSupportPhone(UserProvisioner.normalizePhone(request.supportPhone()));
        }
        if (request.billingEmail() != null) {
            platform.setBillingEmail(UserProvisioner.normalizeEmail(request.billingEmail()));
        }
        platform.setUpdatedBy(actor.userId());
        return PlatformResponse.from(platform);
    }

    /** Activates, suspends or deactivates a platform; the application super user only. */
    @Transactional
    public PlatformResponse setStatus(UUID id, PlatformStatus status, CurrentUser actor) {
        actor.requireSuperAdmin();
        Platform platform = find(id);
        platform.setStatus(status);
        platform.setUpdatedBy(actor.userId());
        return PlatformResponse.from(platform);
    }

    Platform find(UUID id) {
        return platforms.findById(id).orElseThrow(() -> ApiException.notFound("Platform"));
    }
}

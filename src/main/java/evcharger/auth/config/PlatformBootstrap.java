package evcharger.auth.config;

import evcharger.auth.repository.OrganizationRepository;
import evcharger.auth.service.MemberService;
import evcharger.auth.service.OrganizationService;
import evcharger.auth.service.UserProvisioner;
import evcharger.auth.web.dto.OrgDto.MemberResponse;
import evcharger.enums.auth.UserRole;
import evcharger.model.auth.org.Organization;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.util.Set;

/** Creates the platform organization and its first ADMIN on an empty database. */
@Component
public class PlatformBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(PlatformBootstrap.class);
    // Console-only logger (see logback-spring.xml): the generated password must not be written to the log file.
    private static final Logger secretLog = LoggerFactory.getLogger("evcharger.auth.sensitive");

    private final AuthProperties properties;
    private final OrganizationRepository organizations;
    private final OrganizationService organizationService;
    private final MemberService memberService;
    private final TransactionTemplate transaction;

    public PlatformBootstrap(AuthProperties properties, OrganizationRepository organizations,
                             OrganizationService organizationService, MemberService memberService,
                             TransactionTemplate transaction) {
        this.properties = properties;
        this.organizations = organizations;
        this.organizationService = organizationService;
        this.memberService = memberService;
        this.transaction = transaction;
    }

    @Override
    public void run(ApplicationArguments args) {
        AuthProperties.Platform platform = properties.platform();
        if (organizations.existsByOrgCode(platform.orgCode())) {
            return;
        }
        MemberResponse admin = transaction.execute(status -> {
            Organization org = organizationService.createOrganization(platform.orgCode(), platform.orgName(),
                    platform.orgName(), null, null, null, null);
            return memberService.provision(org, platform.adminName(), UserProvisioner.normalizeEmail(platform.adminEmail()),
                    null, StringUtils.hasText(platform.adminPassword()) ? platform.adminPassword() : null,
                    "Platform Administrator", Set.of(UserRole.ADMIN), null);
        });
        log.info("Created platform organization '{}' with admin '{}'", platform.orgCode(), admin.email());
        if (admin.temporaryPassword() != null) {
            secretLog.warn("Generated platform admin password (shown once, change it): {}", admin.temporaryPassword());
        }
    }
}

package evcharger.auth.config;

import evcharger.auth.repository.UserAccountRepository;
import evcharger.auth.service.UserProvisioner;
import evcharger.enums.common.CustomerSegment;
import evcharger.model.auth.user.UserAccount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

/** Creates the application super user on an empty database: the root of the platform/organization hierarchy. */
@Component
public class PlatformBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(PlatformBootstrap.class);
    // Console-only logger (see logback-spring.xml): the generated password must not be written to the log file.
    private static final Logger secretLog = LoggerFactory.getLogger("evcharger.auth.sensitive");

    private final AuthProperties properties;
    private final UserAccountRepository users;
    private final UserProvisioner provisioner;
    private final TransactionTemplate transaction;

    public PlatformBootstrap(AuthProperties properties, UserAccountRepository users, UserProvisioner provisioner,
                             TransactionTemplate transaction) {
        this.properties = properties;
        this.users = users;
        this.provisioner = provisioner;
        this.transaction = transaction;
    }

    @Override
    public void run(ApplicationArguments args) {
        AuthProperties.SuperAdmin superAdmin = properties.superAdmin();
        String email = UserProvisioner.normalizeEmail(superAdmin.email());
        if (email != null && users.existsByEmail(email)) {
            return;
        }
        String generated = transaction.execute(status -> {
            UserAccount user = provisioner.createUser(superAdmin.name(), superAdmin.email(), null,
                    CustomerSegment.STAFF, null);
            user.setSuperAdmin(true);
            String password = StringUtils.hasText(superAdmin.password()) ? superAdmin.password()
                    : provisioner.generatePassword();
            provisioner.setPassword(user, password);
            return StringUtils.hasText(superAdmin.password()) ? null : password;
        });
        log.info("Created application super user '{}'", email);
        if (generated != null) {
            secretLog.warn("Generated super user password (shown once, change it): {}", generated);
        }
    }
}

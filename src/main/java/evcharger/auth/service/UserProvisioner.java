package evcharger.auth.service;

import evcharger.auth.exception.ApiException;
import evcharger.auth.repository.AuthCredentialRepository;
import evcharger.auth.repository.RefreshTokenRepository;
import evcharger.auth.repository.UserAccountRepository;
import evcharger.enums.auth.CredentialStatus;
import evcharger.enums.auth.CredentialType;
import evcharger.enums.auth.UserAccountStatus;
import evcharger.enums.common.CustomerSegment;
import evcharger.model.auth.user.AuthCredential;
import evcharger.model.auth.user.UserAccount;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/** Creates user accounts and manages their password credential. */
@Service
public class UserProvisioner {
    private static final String PASSWORD_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";

    private final UserAccountRepository users;
    private final AuthCredentialRepository credentials;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom random = new SecureRandom();

    public UserProvisioner(UserAccountRepository users, AuthCredentialRepository credentials,
                           RefreshTokenRepository refreshTokens, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.credentials = credentials;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
    }

    public static String normalizeEmail(String email) {
        return email == null || email.isBlank() ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    public static String normalizePhone(String phone) {
        return phone == null || phone.isBlank() ? null : phone.trim();
    }

    @Transactional
    public UserAccount createUser(String fullName, String email, String phone, CustomerSegment segment, UUID actorId) {
        String normalizedEmail = normalizeEmail(email);
        String normalizedPhone = normalizePhone(phone);
        if (normalizedEmail != null && users.existsByEmail(normalizedEmail)) {
            throw ApiException.conflict("EMAIL_IN_USE", "An account with this email already exists");
        }
        if (normalizedPhone != null && users.existsByPhone(normalizedPhone)) {
            throw ApiException.conflict("PHONE_IN_USE", "An account with this phone number already exists");
        }
        UserAccount user = new UserAccount();
        user.setFullName(fullName.trim());
        user.setEmail(normalizedEmail);
        user.setEmailVerified(false);
        user.setPhone(normalizedPhone);
        user.setPhoneVerified(false);
        user.setStatus(UserAccountStatus.ACTIVE);
        user.setCustomerSegment(segment);
        user.setSuperAdmin(false);
        user.setCreatedBy(actorId);
        return users.save(user);
    }

    /** Creates or replaces the user's password, clears any lockout and revokes existing refresh tokens. */
    @Transactional
    public void setPassword(UserAccount user, String rawPassword) {
        AuthCredential credential = credentials.findByUserIdAndCredentialType(user.getId(), CredentialType.PASSWORD)
                .orElseGet(() -> {
                    AuthCredential created = new AuthCredential();
                    created.setUser(user);
                    created.setCredentialType(CredentialType.PASSWORD);
                    created.setIsPrimary(true);
                    created.setIsVerified(false);
                    return created;
                });
        credential.setIdentifier(user.getEmail() != null ? user.getEmail() : user.getPhone());
        credential.setSecretHash(passwordEncoder.encode(rawPassword));
        credential.setStatus(CredentialStatus.ACTIVE);
        credential.setFailedAttemptCount((short) 0);
        credentials.save(credential);
        refreshTokens.revokeAllForUser(user.getId(), Instant.now());
    }

    public String generatePassword() {
        StringBuilder sb = new StringBuilder(16);
        for (int i = 0; i < 16; i++) {
            sb.append(PASSWORD_ALPHABET.charAt(random.nextInt(PASSWORD_ALPHABET.length())));
        }
        return sb.toString();
    }
}

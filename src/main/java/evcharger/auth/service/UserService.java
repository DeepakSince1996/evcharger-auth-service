package evcharger.auth.service;

import evcharger.auth.exception.ApiException;
import evcharger.auth.repository.AuthCredentialRepository;
import evcharger.auth.repository.RefreshTokenRepository;
import evcharger.auth.repository.UserAccountRepository;
import evcharger.auth.service.AccessService.AccessContext;
import evcharger.auth.web.dto.UserDto.ChangePasswordRequest;
import evcharger.auth.web.dto.UserDto.RegisterRequest;
import evcharger.auth.web.dto.UserDto.UpdateProfileRequest;
import evcharger.auth.web.dto.UserDto.UserResponse;
import evcharger.enums.auth.CredentialType;
import evcharger.enums.common.CustomerSegment;
import evcharger.model.auth.user.AuthCredential;
import evcharger.model.auth.user.UserAccount;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class UserService {
    private final UserAccountRepository users;
    private final AuthCredentialRepository credentials;
    private final RefreshTokenRepository refreshTokens;
    private final UserProvisioner provisioner;
    private final AccessService accessService;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserAccountRepository users, AuthCredentialRepository credentials,
                       RefreshTokenRepository refreshTokens, UserProvisioner provisioner,
                       AccessService accessService, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.credentials = credentials;
        this.refreshTokens = refreshTokens;
        this.provisioner = provisioner;
        this.accessService = accessService;
        this.passwordEncoder = passwordEncoder;
    }

    /** Self-registration of an end user (EV driver) who belongs to no organization. */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        UserAccount user = provisioner.createUser(request.fullName(), request.email(), request.phone(),
                CustomerSegment.PUBLIC, null);
        provisioner.setPassword(user, request.password());
        return toResponse(accessService.resolve(user));
    }

    @Transactional(readOnly = true)
    public UserResponse me(UUID userId) {
        return toResponse(accessService.resolve(find(userId)));
    }

    @Transactional
    public UserResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        UserAccount user = find(userId);
        if (request.fullName() != null) {
            user.setFullName(request.fullName().trim());
        }
        String phone = UserProvisioner.normalizePhone(request.phone());
        if (phone != null && !phone.equals(user.getPhone())) {
            if (users.existsByPhone(phone)) {
                throw ApiException.conflict("PHONE_IN_USE", "An account with this phone number already exists");
            }
            user.setPhone(phone);
            user.setPhoneVerified(false);
        }
        user.setUpdatedBy(userId);
        return toResponse(accessService.resolve(user));
    }

    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        UserAccount user = find(userId);
        AuthCredential credential = credentials.findByUserIdAndCredentialType(userId, CredentialType.PASSWORD)
                .orElseThrow(() -> ApiException.badRequest("NO_PASSWORD", "This account has no password credential"));
        if (!passwordEncoder.matches(request.currentPassword(), credential.getSecretHash())) {
            throw ApiException.badRequest("INVALID_PASSWORD", "Current password is incorrect");
        }
        provisioner.setPassword(user, request.newPassword());
        refreshTokens.revokeAllForUser(userId, Instant.now());
    }

    private UserAccount find(UUID userId) {
        return users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
    }

    private UserResponse toResponse(AccessContext access) {
        UserAccount user = access.user();
        return new UserResponse(user.getId(), user.getFullName(), user.getEmail(),
                Boolean.TRUE.equals(user.getEmailVerified()), user.getPhone(),
                Boolean.TRUE.equals(user.getPhoneVerified()), user.getStatus(), user.getCustomerSegment(),
                access.organization() == null ? null : access.organization().getId(),
                access.organization() == null ? null : access.organization().getOrgCode(),
                access.roles(), user.getLastLoginAt());
    }
}

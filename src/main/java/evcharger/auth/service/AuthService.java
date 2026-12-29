package evcharger.auth.service;

import evcharger.auth.config.AuthProperties;
import evcharger.auth.domain.ClientType;
import evcharger.auth.domain.RefreshToken;
import evcharger.auth.domain.RegisteredClient;
import evcharger.auth.exception.ApiException;
import evcharger.auth.repository.AuthCredentialRepository;
import evcharger.auth.repository.RefreshTokenRepository;
import evcharger.auth.repository.RegisteredClientRepository;
import evcharger.auth.repository.UserAccountRepository;
import evcharger.auth.security.Claims;
import evcharger.auth.security.Roles;
import evcharger.auth.security.TokenService;
import evcharger.auth.security.TokenService.IssuedToken;
import evcharger.auth.service.AccessService.AccessContext;
import evcharger.auth.web.dto.AuthDto.*;
import evcharger.enums.auth.CredentialStatus;
import evcharger.enums.auth.CredentialType;
import evcharger.enums.common.RecordStatus;
import evcharger.model.auth.user.AuthCredential;
import evcharger.model.auth.user.UserAccount;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class AuthService {
    private static final String INVALID_CREDENTIALS = "Invalid credentials";

    private final UserAccountRepository users;
    private final AuthCredentialRepository credentials;
    private final RefreshTokenRepository refreshTokens;
    private final RegisteredClientRepository clients;
    private final AccessService accessService;
    private final TokenService tokenService;
    private final PasswordEncoder passwordEncoder;
    private final AuthProperties properties;
    private final SecureRandom random = new SecureRandom();
    private final String dummyHash;

    public AuthService(UserAccountRepository users, AuthCredentialRepository credentials,
                       RefreshTokenRepository refreshTokens, RegisteredClientRepository clients,
                       AccessService accessService, TokenService tokenService, PasswordEncoder passwordEncoder,
                       AuthProperties properties) {
        this.users = users;
        this.credentials = credentials;
        this.refreshTokens = refreshTokens;
        this.clients = clients;
        this.accessService = accessService;
        this.tokenService = tokenService;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        // Compared against when the account does not exist so response time does not reveal it.
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    // Failed-attempt counters must be persisted even though the request ends in an error.
    @Transactional(noRollbackFor = ApiException.class)
    public TokenResponse login(LoginRequest request) {
        UserAccount user = findByIdentifier(request.identifier());
        Optional<AuthCredential> found = user == null ? Optional.empty()
                : credentials.findByUserIdAndCredentialType(user.getId(), CredentialType.PASSWORD);
        if (found.isEmpty() || found.get().getSecretHash() == null) {
            passwordEncoder.matches(request.password(), dummyHash);
            throw ApiException.unauthorized("INVALID_CREDENTIALS", INVALID_CREDENTIALS);
        }
        AuthCredential credential = found.get();
        if (credential.getStatus() == CredentialStatus.LOCKED) {
            throw new ApiException(HttpStatus.LOCKED, "ACCOUNT_LOCKED",
                    "Account is locked after too many failed attempts; ask an administrator to reset the password");
        }
        if (!passwordEncoder.matches(request.password(), credential.getSecretHash())) {
            registerFailure(credential);
            throw ApiException.unauthorized("INVALID_CREDENTIALS", INVALID_CREDENTIALS);
        }
        if (credential.getStatus() != CredentialStatus.ACTIVE) {
            throw ApiException.unauthorized("INVALID_CREDENTIALS", INVALID_CREDENTIALS);
        }
        String clientId = resolveClient(request.clientId());
        AccessContext access = accessService.resolve(user);
        if (!access.allowed()) {
            throw ApiException.forbidden(access.denialReason(), "Sign-in is not permitted for this account");
        }
        credential.setFailedAttemptCount((short) 0);
        credential.setLastUsedAt(Instant.now());
        credentials.save(credential);
        user.setLastLoginAt(Instant.now());
        users.save(user);
        return issueTokens(access, clientId);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public TokenResponse refresh(RefreshRequest request) {
        RefreshToken stored = refreshTokens.findByTokenHash(hash(request.refreshToken()))
                .orElseThrow(() -> ApiException.unauthorized("INVALID_REFRESH_TOKEN", "Invalid refresh token"));
        Instant now = Instant.now();
        if (stored.getRevokedAt() != null) {
            // A rotated token being replayed suggests theft: invalidate every session of the user.
            refreshTokens.revokeAllForUser(stored.getUser().getId(), now);
            throw ApiException.unauthorized("INVALID_REFRESH_TOKEN", "Invalid refresh token");
        }
        if (stored.getExpiresAt().isBefore(now)) {
            throw ApiException.unauthorized("INVALID_REFRESH_TOKEN", "Refresh token expired");
        }
        AccessContext access = accessService.resolve(stored.getUser());
        if (!access.allowed()) {
            stored.setRevokedAt(now);
            throw ApiException.forbidden(access.denialReason(), "Sign-in is not permitted for this account");
        }
        stored.setRevokedAt(now);
        refreshTokens.save(stored);
        return issueTokens(access, stored.getClientId());
    }

    @Transactional
    public void logout(LogoutRequest request) {
        refreshTokens.findByTokenHash(hash(request.refreshToken())).ifPresent(token -> {
            if (token.getRevokedAt() == null) {
                token.setRevokedAt(Instant.now());
            }
        });
    }

    @Transactional(readOnly = true)
    public TokenResponse clientToken(ClientTokenRequest request) {
        RegisteredClient client = clients.findByClientId(request.clientId()).orElse(null);
        boolean valid = client != null
                && client.getClientType() == ClientType.SERVICE
                && client.getStatus() == RecordStatus.ACTIVE
                && client.getSecretHash() != null
                && passwordEncoder.matches(request.clientSecret(), client.getSecretHash());
        if (!valid) {
            if (client == null) {
                passwordEncoder.matches(request.clientSecret(), dummyHash);
            }
            throw ApiException.unauthorized("INVALID_CLIENT", "Invalid client credentials");
        }
        IssuedToken token = tokenService.issueClientToken(client.getClientId(), client.getScopes());
        return new TokenResponse(token.value(), "Bearer", token.ttl().toSeconds(), null, client.getScopes());
    }

    /** Verifies a token and re-checks the live state of its subject, so suspensions take effect immediately. */
    @Transactional(readOnly = true)
    public TokenInfo introspect(String token, String audience) {
        Jwt jwt;
        try {
            jwt = tokenService.decode(token);
        } catch (JwtException e) {
            return TokenInfo.inactive("INVALID_OR_EXPIRED_TOKEN");
        }
        if (audience != null && !audience.isBlank() && !jwt.getAudience().contains(audience)) {
            return TokenInfo.inactive("AUDIENCE_MISMATCH");
        }
        List<String> roleClaim = jwt.getClaimAsStringList(Claims.ROLES);
        if (roleClaim != null && roleClaim.contains(Roles.SERVICE)) {
            return introspectClient(jwt);
        }
        return introspectUser(jwt);
    }

    @Transactional(readOnly = true)
    public AuthorizeResponse authorize(AuthorizeRequest request) {
        TokenInfo info = introspect(request.token(), null);
        if (!info.active()) {
            return new AuthorizeResponse(false, info.reason(), null, null, null, Set.of());
        }
        boolean superAdmin = info.roles().contains(Roles.SUPER_ADMIN);
        String reason = null;
        if (request.organizationId() != null && !superAdmin
                && !request.organizationId().equals(info.organizationId())) {
            reason = "ORGANIZATION_MISMATCH";
        } else if (request.requiredRoles() != null && !request.requiredRoles().isEmpty() && !superAdmin
                && request.requiredRoles().stream().noneMatch(info.roles()::contains)) {
            reason = "INSUFFICIENT_ROLE";
        }
        return new AuthorizeResponse(reason == null, reason, info.subject(), info.organizationId(), info.platformId(), info.roles());
    }

    private TokenInfo introspectClient(Jwt jwt) {
        RegisteredClient client = clients.findByClientId(jwt.getSubject()).orElse(null);
        if (client == null || client.getStatus() != RecordStatus.ACTIVE) {
            return TokenInfo.inactive("CLIENT_NOT_ACTIVE");
        }
        return new TokenInfo(true, null, "SERVICE", client.getClientId(), null, client.getName(),
                client.getClientId(), null, null, null, null, Set.of(Roles.SERVICE), client.getScopes(), jwt.getExpiresAt());
    }

    private TokenInfo introspectUser(Jwt jwt) {
        UserAccount user = users.findById(UUID.fromString(jwt.getSubject())).orElse(null);
        if (user == null) {
            return TokenInfo.inactive("USER_NOT_FOUND");
        }
        AccessContext access = accessService.resolve(user);
        if (!access.allowed()) {
            return TokenInfo.inactive(access.denialReason());
        }
        return new TokenInfo(true, null, "USER", user.getId().toString(), user.getEmail(), user.getFullName(),
                jwt.getClaimAsString(Claims.CLIENT_ID),
                access.organization() == null ? null : access.organization().getId(),
                access.organization() == null ? null : access.organization().getOrgCode(),
                access.platform() == null ? null : access.platform().getId(),
                access.platform() == null ? null : access.platform().getPlatformCode(),
                access.roles(), null, jwt.getExpiresAt());
    }

    private TokenResponse issueTokens(AccessContext access, String clientId) {
        UserAccount user = access.user();
        IssuedToken accessToken = tokenService.issueUserToken(new TokenService.UserTokenSubject(
                user.getId(), user.getEmail(), user.getFullName(),
                access.organization() == null ? null : access.organization().getId(),
                access.organization() == null ? null : access.organization().getOrgCode(),
                access.platform() == null ? null : access.platform().getId(),
                access.platform() == null ? null : access.platform().getPlatformCode(),
                access.roles(), clientId));

        byte[] raw = new byte[32];
        random.nextBytes(raw);
        String refreshValue = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        RefreshToken refresh = new RefreshToken();
        refresh.setUser(user);
        refresh.setClientId(clientId);
        refresh.setTokenHash(hash(refreshValue));
        refresh.setExpiresAt(Instant.now().plus(properties.jwt().refreshTokenTtl()));
        refreshTokens.save(refresh);

        return new TokenResponse(accessToken.value(), "Bearer", accessToken.ttl().toSeconds(), refreshValue, null);
    }

    private void registerFailure(AuthCredential credential) {
        int failures = (credential.getFailedAttemptCount() == null ? 0 : credential.getFailedAttemptCount()) + 1;
        credential.setFailedAttemptCount((short) failures);
        if (failures >= properties.login().maxFailedAttempts()) {
            credential.setStatus(CredentialStatus.LOCKED);
        }
        credentials.save(credential);
    }

    private UserAccount findByIdentifier(String identifier) {
        String value = identifier.trim();
        return (value.contains("@")
                ? users.findByEmail(UserProvisioner.normalizeEmail(value))
                : users.findByPhone(value)).orElse(null);
    }

    private String resolveClient(String clientId) {
        if (clientId == null || clientId.isBlank()) {
            return null;
        }
        RegisteredClient client = clients.findByClientId(clientId)
                .filter(c -> c.getStatus() == RecordStatus.ACTIVE)
                .orElseThrow(() -> ApiException.unauthorized("INVALID_CLIENT", "Unknown or inactive client"));
        return client.getClientId();
    }

    private static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

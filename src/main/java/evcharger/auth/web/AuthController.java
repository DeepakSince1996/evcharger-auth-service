package evcharger.auth.web;

import code.document.annotation.APIDoc;
import code.document.annotation.AuthType;
import code.document.annotation.Response;
import evcharger.auth.service.AuthService;
import evcharger.auth.service.HubScopeService;
import evcharger.auth.service.UserService;
import evcharger.auth.web.dto.AuthDto.*;
import evcharger.auth.web.dto.HubScopeDto.HubAccess;
import evcharger.auth.web.dto.HubScopeDto.HubAccessEnvelope;
import evcharger.auth.web.dto.HubScopeDto.HubAccessRequest;
import evcharger.auth.web.dto.UserDto.RegisterRequest;
import evcharger.auth.web.dto.UserDto.UserResponse;
import evcharger.auth.web.dto.UserDto.UserResponseEnvelope;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;
    private final UserService userService;
    private final HubScopeService hubScopes;

    public AuthController(AuthService authService, UserService userService, HubScopeService hubScopes) {
        this.authService = authService;
        this.userService = userService;
        this.hubScopes = hubScopes;
    }

    @PostMapping("/hub-access")
    @APIDoc(reqCode = "AUTH-008", name = "Check hub scope",
            description = "Returns the caller's current hub and group assignments within an organization.",
            request = HubAccessRequest.class, authType = AuthType.NONE, defaultResponses = {400, 401, 403},
            since = "0.1.0", responses = @Response(code = 200, description = "Current access.", schema = HubAccessEnvelope.class))
    public HubAccess hubAccess(@Valid @RequestBody HubAccessRequest request) {
        return hubScopes.access(request.token(), request.organizationId());
    }

    /** Password login for any user; returns a JWT access token and a rotating refresh token. */
    @PostMapping("/login")
    @APIDoc(reqCode = "AUTH-001", name = "Login",
            description = "Password login for any user with an email address or phone number. Returns a JWT access token and a rotating refresh token. "
                    + "Credentials lock after repeated failures until an admin resets the password.",
            request = LoginRequest.class, authType = AuthType.NONE, defaultResponses = {400, 401}, since = "0.1.0",
            responses = @Response(code = 200, description = "Tokens issued.", schema = TokenResponseEnvelope.class))
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/refresh")
    @APIDoc(reqCode = "AUTH-002", name = "Refresh token",
            description = "Rotates a refresh token and issues a new token pair. Replaying an already used refresh token revokes all sessions of the user.",
            request = RefreshRequest.class, authType = AuthType.NONE, defaultResponses = {400, 401}, since = "0.1.0",
            responses = @Response(code = 200, description = "New tokens issued.", schema = TokenResponseEnvelope.class))
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return authService.refresh(request);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @APIDoc(reqCode = "AUTH-003", name = "Logout",
            description = "Revokes a refresh token.",
            request = LogoutRequest.class, authType = AuthType.NONE, defaultResponses = {400}, since = "0.1.0",
            responses = @Response(code = 204, description = "Refresh token revoked."))
    public void logout(@Valid @RequestBody LogoutRequest request) {
        authService.logout(request);
    }

    /** Self-registration for EV drivers. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @APIDoc(reqCode = "AUTH-004", name = "Register driver",
            description = "Self-registration for EV drivers. The new user has no organization and the DRIVER role.",
            request = RegisterRequest.class, authType = AuthType.NONE, defaultResponses = {400, 409}, since = "0.1.0",
            responses = @Response(code = 201, description = "Driver registered.", schema = UserResponseEnvelope.class))
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return userService.register(request);
    }

    /** client_credentials style token for a registered SERVICE client (e.g. the hub service). */
    @PostMapping("/client-token")
    @APIDoc(reqCode = "AUTH-005", name = "Client token",
            description = "client_credentials style token for a registered SERVICE client such as the Hub service.",
            request = ClientTokenRequest.class, authType = AuthType.NONE, defaultResponses = {400, 401}, since = "0.1.0",
            responses = @Response(code = 200, description = "Service token issued.", schema = TokenResponseEnvelope.class))
    public TokenResponse clientToken(@Valid @RequestBody ClientTokenRequest request) {
        return authService.clientToken(request);
    }

    /** Authentication: is this token valid, and who does it belong to right now? */
    @PostMapping("/validate")
    @APIDoc(reqCode = "AUTH-006", name = "Validate token",
            description = "Authentication: tells whether a token is valid and who it belongs to right now. "
                    + "Reflects live state, so suspended users and deactivated organizations are reported inactive at once.",
            request = ValidateRequest.class, authType = AuthType.NONE, defaultResponses = {400}, since = "0.1.0",
            responses = @Response(code = 200, description = "Token information; check the active flag.", schema = TokenInfoEnvelope.class))
    public TokenInfo validate(@Valid @RequestBody ValidateRequest request) {
        return authService.introspect(request.token(), request.audience());
    }

    /** Authorization: may the holder of this token act on the organization with one of the required roles? */
    @PostMapping("/authorize")
    @APIDoc(reqCode = "AUTH-007", name = "Authorize token",
            description = "Authorization: allowed when the token's organization matches and it holds any of the required roles. "
                    + "PLATFORM_ADMIN bypasses the organization and role checks.",
            request = AuthorizeRequest.class, authType = AuthType.NONE, defaultResponses = {400}, since = "0.1.0",
            responses = @Response(code = 200, description = "Authorization decision; check the allowed flag.", schema = AuthorizeResponseEnvelope.class))
    public AuthorizeResponse authorize(@Valid @RequestBody AuthorizeRequest request) {
        return authService.authorize(request);
    }
}

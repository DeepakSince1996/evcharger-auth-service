package evcharger.auth.web;

import code.document.annotation.APIDoc;
import code.document.annotation.Response;
import code.document.annotation.RestProp;
import evcharger.auth.security.CurrentUser;
import evcharger.auth.service.MemberService;
import evcharger.auth.service.HubScopeService;
import evcharger.auth.service.OrganizationService;
import evcharger.auth.web.dto.OrgDto.*;
import static evcharger.auth.web.dto.OrgDto.ORGANIZATION_LIST_EXAMPLE;
import static evcharger.auth.web.dto.OrgDto.MEMBER_LIST_EXAMPLE;
import evcharger.auth.web.dto.HubScopeDto.HubScope;
import evcharger.auth.web.dto.HubScopeDto.HubScopeEnvelope;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/organizations")
public class OrganizationController {
    private static final int MAX_PAGE_SIZE = 100;

    private final OrganizationService organizations;
    private final MemberService members;
    private final HubScopeService hubScopes;

    public OrganizationController(OrganizationService organizations, MemberService members, HubScopeService hubScopes) {
        this.organizations = organizations;
        this.members = members;
        this.hubScopes = hubScopes;
    }

    @PutMapping("/{orgId}/members/{memberId}/hub-scope")
    @APIDoc(reqCode = "ORG-012", name = "Set member hub scope",
            description = "Replaces assigned hub and group identifiers for a member. Organization administrators only.",
            request = HubScope.class, defaultResponses = {400, 401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 200, description = "Updated scope.", schema = HubScopeEnvelope.class))
    public HubScope setHubScope(@PathVariable UUID orgId, @PathVariable UUID memberId,
                                @Valid @RequestBody HubScope scope, @AuthenticationPrincipal Jwt jwt) {
        return hubScopes.replace(jwt.getTokenValue(), orgId, memberId, scope);
    }

    @GetMapping("/{orgId}/members/{memberId}/hub-scope")
    @APIDoc(reqCode = "ORG-013", name = "Get member hub scope",
            description = "Returns a member's assigned hub and group identifiers. Organization administrators only.",
            defaultResponses = {401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 200, description = "Assigned scope.", schema = HubScopeEnvelope.class))
    public HubScope getHubScope(@PathVariable UUID orgId, @PathVariable UUID memberId,
                                @AuthenticationPrincipal Jwt jwt) {
        return hubScopes.get(jwt.getTokenValue(), orgId, memberId);
    }

    /** Onboards an organization with its first ADMIN (platform admin only). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @APIDoc(reqCode = "ORG-001", name = "Onboard organization",
            description = "Onboards an organization together with its first ADMIN member (platform admin only).",
            request = OnboardOrganizationRequest.class, defaultResponses = {400, 401, 403, 409}, since = "0.1.0",
            responses = @Response(code = 201, description = "Organization onboarded.", schema = OnboardResponseEnvelope.class))
    public OnboardResponse onboard(@Valid @RequestBody OnboardOrganizationRequest request, @AuthenticationPrincipal Jwt jwt) {
        return organizations.onboard(request, CurrentUser.from(jwt));
    }

    @GetMapping
    @APIDoc(reqCode = "ORG-002", name = "List organizations",
            description = "Lists organizations: all of them for a platform admin, otherwise only the caller's own.",
            queryParams = {
                    @RestProp(name = "page", type = "int", required = false, description = "Zero-based page index (default 0)."),
                    @RestProp(name = "size", type = "int", required = false, description = "Page size, 1-100 (default 20).")},
            defaultResponses = {401, 403}, since = "0.1.0",
            responses = @Response(code = 200, description = "Page of organizations.", schema = OrganizationListEnvelope.class,
                    example = ORGANIZATION_LIST_EXAMPLE))
    public PageResponse<OrganizationResponse> list(@RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size,
                                                   @AuthenticationPrincipal Jwt jwt) {
        return organizations.list(pageable(page, size, "orgCode"), CurrentUser.from(jwt));
    }

    @GetMapping("/{orgId}")
    @APIDoc(reqCode = "ORG-003", name = "Get organization",
            description = "Returns an organization (platform admin or a member of that organization).",
            pathVariables = @RestProp(name = "orgId", type = "UUID", description = "Organization id."),
            defaultResponses = {401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 200, description = "The organization.", schema = OrganizationResponseEnvelope.class))
    public OrganizationResponse get(@PathVariable UUID orgId, @AuthenticationPrincipal Jwt jwt) {
        return organizations.get(orgId, CurrentUser.from(jwt));
    }

    @PatchMapping("/{orgId}")
    @APIDoc(reqCode = "ORG-004", name = "Update organization",
            description = "Updates organization details; omitted fields are left unchanged (platform admin or organization admin).",
            request = UpdateOrganizationRequest.class,
            pathVariables = @RestProp(name = "orgId", type = "UUID", description = "Organization id."),
            defaultResponses = {400, 401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 200, description = "The updated organization.", schema = OrganizationResponseEnvelope.class))
    public OrganizationResponse update(@PathVariable UUID orgId, @Valid @RequestBody UpdateOrganizationRequest request,
                                       @AuthenticationPrincipal Jwt jwt) {
        return organizations.update(orgId, request, CurrentUser.from(jwt));
    }

    @PutMapping("/{orgId}/status")
    @APIDoc(reqCode = "ORG-005", name = "Set organization status",
            description = "Activates, suspends or deactivates an organization (platform admin only). Takes effect on token validation at once.",
            request = OrganizationStatusRequest.class,
            pathVariables = @RestProp(name = "orgId", type = "UUID", description = "Organization id."),
            defaultResponses = {400, 401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 200, description = "The updated organization.", schema = OrganizationResponseEnvelope.class))
    public OrganizationResponse setStatus(@PathVariable UUID orgId, @Valid @RequestBody OrganizationStatusRequest request,
                                          @AuthenticationPrincipal Jwt jwt) {
        return organizations.setStatus(orgId, request.status(), CurrentUser.from(jwt));
    }

    @PostMapping("/{orgId}/members")
    @ResponseStatus(HttpStatus.CREATED)
    @APIDoc(reqCode = "ORG-006", name = "Add member",
            description = "Adds a member with roles to an organization (organization admin). "
                    + "Omit the password to receive a one-time temporaryPassword.",
            request = AddMemberRequest.class,
            pathVariables = @RestProp(name = "orgId", type = "UUID", description = "Organization id."),
            defaultResponses = {400, 401, 403, 404, 409}, since = "0.1.0",
            responses = @Response(code = 201, description = "Member added.", schema = MemberResponseEnvelope.class))
    public MemberResponse addMember(@PathVariable UUID orgId, @Valid @RequestBody AddMemberRequest request,
                                    @AuthenticationPrincipal Jwt jwt) {
        return members.add(orgId, request, CurrentUser.from(jwt));
    }

    @GetMapping("/{orgId}/members")
    @APIDoc(reqCode = "ORG-007", name = "List members",
            description = "Lists the members of an organization (organization members and services).",
            pathVariables = @RestProp(name = "orgId", type = "UUID", description = "Organization id."),
            queryParams = {
                    @RestProp(name = "page", type = "int", required = false, description = "Zero-based page index (default 0)."),
                    @RestProp(name = "size", type = "int", required = false, description = "Page size, 1-100 (default 20).")},
            defaultResponses = {401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 200, description = "Page of members.", schema = MemberListEnvelope.class,
                    example = MEMBER_LIST_EXAMPLE))
    public PageResponse<MemberResponse> listMembers(@PathVariable UUID orgId,
                                                    @RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "20") int size,
                                                    @AuthenticationPrincipal Jwt jwt) {
        return members.list(orgId, pageable(page, size, "createdAt"), CurrentUser.from(jwt));
    }

    @GetMapping("/{orgId}/members/{memberId}")
    @APIDoc(reqCode = "ORG-008", name = "Get member",
            description = "Returns a member of an organization (organization members and services).",
            pathVariables = {
                    @RestProp(name = "orgId", type = "UUID", description = "Organization id."),
                    @RestProp(name = "memberId", type = "UUID", description = "Membership id.")},
            defaultResponses = {401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 200, description = "The member.", schema = MemberResponseEnvelope.class))
    public MemberResponse getMember(@PathVariable UUID orgId, @PathVariable UUID memberId,
                                    @AuthenticationPrincipal Jwt jwt) {
        return members.get(orgId, memberId, CurrentUser.from(jwt));
    }

    @PatchMapping("/{orgId}/members/{memberId}")
    @APIDoc(reqCode = "ORG-009", name = "Update member",
            description = "Changes a member's title, status or roles (organization admin). Roles, when present, replace the current set.",
            request = UpdateMemberRequest.class,
            pathVariables = {
                    @RestProp(name = "orgId", type = "UUID", description = "Organization id."),
                    @RestProp(name = "memberId", type = "UUID", description = "Membership id.")},
            defaultResponses = {400, 401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 200, description = "The updated member.", schema = MemberResponseEnvelope.class))
    public MemberResponse updateMember(@PathVariable UUID orgId, @PathVariable UUID memberId,
                                       @Valid @RequestBody UpdateMemberRequest request,
                                       @AuthenticationPrincipal Jwt jwt) {
        return members.update(orgId, memberId, request, CurrentUser.from(jwt));
    }

    @DeleteMapping("/{orgId}/members/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @APIDoc(reqCode = "ORG-010", name = "Remove member",
            description = "Removes a member from an organization (organization admin).",
            pathVariables = {
                    @RestProp(name = "orgId", type = "UUID", description = "Organization id."),
                    @RestProp(name = "memberId", type = "UUID", description = "Membership id.")},
            defaultResponses = {401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 204, description = "Member removed."))
    public void removeMember(@PathVariable UUID orgId, @PathVariable UUID memberId, @AuthenticationPrincipal Jwt jwt) {
        members.remove(orgId, memberId, CurrentUser.from(jwt));
    }

    /** Generates a new temporary password for the member, unlocking the account. */
    @PostMapping("/{orgId}/members/{memberId}/reset-password")
    @APIDoc(reqCode = "ORG-011", name = "Reset member password",
            description = "Generates a new one-time temporary password for the member and unlocks the account (organization admin).",
            pathVariables = {
                    @RestProp(name = "orgId", type = "UUID", description = "Organization id."),
                    @RestProp(name = "memberId", type = "UUID", description = "Membership id.")},
            defaultResponses = {401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 200, description = "The member with a temporaryPassword.", schema = MemberResponseEnvelope.class))
    public MemberResponse resetPassword(@PathVariable UUID orgId, @PathVariable UUID memberId,
                                        @AuthenticationPrincipal Jwt jwt) {
        return members.resetPassword(orgId, memberId, CurrentUser.from(jwt));
    }

    private static PageRequest pageable(int page, int size, String sortProperty) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE), Sort.by(sortProperty));
    }
}

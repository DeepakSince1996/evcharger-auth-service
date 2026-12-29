package evcharger.auth.web;

import code.document.annotation.APIDoc;
import code.document.annotation.Response;
import code.document.annotation.RestProp;
import evcharger.auth.security.CurrentUser;
import evcharger.auth.service.PlatformMemberService;
import evcharger.auth.service.PlatformService;
import evcharger.auth.web.dto.PlatformDto.*;
import evcharger.auth.web.dto.OrgDto.PageResponse;
import static evcharger.auth.web.dto.PlatformDto.PLATFORM_LIST_EXAMPLE;
import static evcharger.auth.web.dto.PlatformDto.PLATFORM_MEMBER_LIST_EXAMPLE;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/platforms")
public class PlatformController {
    private static final int MAX_PAGE_SIZE = 100;

    private final PlatformService platforms;
    private final PlatformMemberService members;

    public PlatformController(PlatformService platforms, PlatformMemberService members) {
        this.platforms = platforms;
        this.members = members;
    }

    /** Onboards a platform (OEM) with its first ADMIN (application super user only). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @APIDoc(reqCode = "PLAT-001", name = "Onboard platform",
            description = "Onboards a platform (OEM) together with its first ADMIN member (application super user only).",
            request = OnboardPlatformRequest.class, defaultResponses = {400, 401, 403, 409}, since = "0.1.0",
            responses = @Response(code = 201, description = "Platform onboarded.", schema = OnboardPlatformResponseEnvelope.class))
    public OnboardPlatformResponse onboard(@Valid @RequestBody OnboardPlatformRequest request, @AuthenticationPrincipal Jwt jwt) {
        return platforms.onboard(request, CurrentUser.from(jwt));
    }

    @GetMapping
    @APIDoc(reqCode = "PLAT-002", name = "List platforms",
            description = "Lists every platform (application super user only).",
            queryParams = {
                    @RestProp(name = "page", type = "int", required = false, description = "Zero-based page index (default 0)."),
                    @RestProp(name = "size", type = "int", required = false, description = "Page size, 1-100 (default 20).")},
            defaultResponses = {401, 403}, since = "0.1.0",
            responses = @Response(code = 200, description = "Page of platforms.", schema = PlatformListEnvelope.class,
                    example = PLATFORM_LIST_EXAMPLE))
    public PageResponse<PlatformResponse> list(@RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size,
                                               @AuthenticationPrincipal Jwt jwt) {
        return platforms.list(pageable(page, size, "platformCode"), CurrentUser.from(jwt));
    }

    @GetMapping("/{platformId}")
    @APIDoc(reqCode = "PLAT-003", name = "Get platform",
            description = "Returns a platform (application super user or a member of that platform).",
            pathVariables = @RestProp(name = "platformId", type = "UUID", description = "Platform id."),
            defaultResponses = {401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 200, description = "The platform.", schema = PlatformResponseEnvelope.class))
    public PlatformResponse get(@PathVariable UUID platformId, @AuthenticationPrincipal Jwt jwt) {
        return platforms.get(platformId, CurrentUser.from(jwt));
    }

    @PatchMapping("/{platformId}")
    @APIDoc(reqCode = "PLAT-004", name = "Update platform",
            description = "Updates platform details; omitted fields are left unchanged (platform administrator only).",
            request = UpdatePlatformRequest.class,
            pathVariables = @RestProp(name = "platformId", type = "UUID", description = "Platform id."),
            defaultResponses = {400, 401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 200, description = "The updated platform.", schema = PlatformResponseEnvelope.class))
    public PlatformResponse update(@PathVariable UUID platformId, @Valid @RequestBody UpdatePlatformRequest request,
                                   @AuthenticationPrincipal Jwt jwt) {
        return platforms.update(platformId, request, CurrentUser.from(jwt));
    }

    @PutMapping("/{platformId}/status")
    @APIDoc(reqCode = "PLAT-005", name = "Set platform status",
            description = "Activates, suspends or deactivates a platform (application super user only). "
                    + "Takes effect on token validation at once.",
            request = PlatformStatusRequest.class,
            pathVariables = @RestProp(name = "platformId", type = "UUID", description = "Platform id."),
            defaultResponses = {400, 401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 200, description = "The updated platform.", schema = PlatformResponseEnvelope.class))
    public PlatformResponse setStatus(@PathVariable UUID platformId, @Valid @RequestBody PlatformStatusRequest request,
                                      @AuthenticationPrincipal Jwt jwt) {
        return platforms.setStatus(platformId, request.status(), CurrentUser.from(jwt));
    }

    @PostMapping("/{platformId}/members")
    @ResponseStatus(HttpStatus.CREATED)
    @APIDoc(reqCode = "PLAT-006", name = "Add platform member",
            description = "Adds a member with roles to a platform (platform administrator). "
                    + "Omit the password to receive a one-time temporaryPassword.",
            request = AddPlatformMemberRequest.class,
            pathVariables = @RestProp(name = "platformId", type = "UUID", description = "Platform id."),
            defaultResponses = {400, 401, 403, 404, 409}, since = "0.1.0",
            responses = @Response(code = 201, description = "Member added.", schema = PlatformMemberResponseEnvelope.class))
    public PlatformMemberResponse addMember(@PathVariable UUID platformId, @Valid @RequestBody AddPlatformMemberRequest request,
                                            @AuthenticationPrincipal Jwt jwt) {
        return members.add(platformId, request, CurrentUser.from(jwt));
    }

    @GetMapping("/{platformId}/members")
    @APIDoc(reqCode = "PLAT-007", name = "List platform members",
            description = "Lists the members of a platform (platform members).",
            pathVariables = @RestProp(name = "platformId", type = "UUID", description = "Platform id."),
            queryParams = {
                    @RestProp(name = "page", type = "int", required = false, description = "Zero-based page index (default 0)."),
                    @RestProp(name = "size", type = "int", required = false, description = "Page size, 1-100 (default 20).")},
            defaultResponses = {401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 200, description = "Page of members.", schema = PlatformMemberListEnvelope.class,
                    example = PLATFORM_MEMBER_LIST_EXAMPLE))
    public PageResponse<PlatformMemberResponse> listMembers(@PathVariable UUID platformId,
                                                            @RequestParam(defaultValue = "0") int page,
                                                            @RequestParam(defaultValue = "20") int size,
                                                            @AuthenticationPrincipal Jwt jwt) {
        return members.list(platformId, pageable(page, size, "createdAt"), CurrentUser.from(jwt));
    }

    @GetMapping("/{platformId}/members/{memberId}")
    @APIDoc(reqCode = "PLAT-008", name = "Get platform member",
            description = "Returns a member of a platform (platform members).",
            pathVariables = {
                    @RestProp(name = "platformId", type = "UUID", description = "Platform id."),
                    @RestProp(name = "memberId", type = "UUID", description = "Membership id.")},
            defaultResponses = {401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 200, description = "The member.", schema = PlatformMemberResponseEnvelope.class))
    public PlatformMemberResponse getMember(@PathVariable UUID platformId, @PathVariable UUID memberId,
                                            @AuthenticationPrincipal Jwt jwt) {
        return members.get(platformId, memberId, CurrentUser.from(jwt));
    }

    @PatchMapping("/{platformId}/members/{memberId}")
    @APIDoc(reqCode = "PLAT-009", name = "Update platform member",
            description = "Changes a member's title, status or roles (platform administrator). "
                    + "Roles, when present, replace the current set.",
            request = UpdatePlatformMemberRequest.class,
            pathVariables = {
                    @RestProp(name = "platformId", type = "UUID", description = "Platform id."),
                    @RestProp(name = "memberId", type = "UUID", description = "Membership id.")},
            defaultResponses = {400, 401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 200, description = "The updated member.", schema = PlatformMemberResponseEnvelope.class))
    public PlatformMemberResponse updateMember(@PathVariable UUID platformId, @PathVariable UUID memberId,
                                               @Valid @RequestBody UpdatePlatformMemberRequest request,
                                               @AuthenticationPrincipal Jwt jwt) {
        return members.update(platformId, memberId, request, CurrentUser.from(jwt));
    }

    @DeleteMapping("/{platformId}/members/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @APIDoc(reqCode = "PLAT-010", name = "Remove platform member",
            description = "Removes a member from a platform (platform administrator).",
            pathVariables = {
                    @RestProp(name = "platformId", type = "UUID", description = "Platform id."),
                    @RestProp(name = "memberId", type = "UUID", description = "Membership id.")},
            defaultResponses = {401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 204, description = "Member removed."))
    public void removeMember(@PathVariable UUID platformId, @PathVariable UUID memberId, @AuthenticationPrincipal Jwt jwt) {
        members.remove(platformId, memberId, CurrentUser.from(jwt));
    }

    /** Generates a new temporary password for the member, unlocking the account. */
    @PostMapping("/{platformId}/members/{memberId}/reset-password")
    @APIDoc(reqCode = "PLAT-011", name = "Reset platform member password",
            description = "Generates a new one-time temporary password for the member and unlocks the account (platform administrator).",
            pathVariables = {
                    @RestProp(name = "platformId", type = "UUID", description = "Platform id."),
                    @RestProp(name = "memberId", type = "UUID", description = "Membership id.")},
            defaultResponses = {401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 200, description = "The member with a temporaryPassword.", schema = PlatformMemberResponseEnvelope.class))
    public PlatformMemberResponse resetPassword(@PathVariable UUID platformId, @PathVariable UUID memberId,
                                                @AuthenticationPrincipal Jwt jwt) {
        return members.resetPassword(platformId, memberId, CurrentUser.from(jwt));
    }

    private static PageRequest pageable(int page, int size, String sortProperty) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE), Sort.by(sortProperty));
    }
}

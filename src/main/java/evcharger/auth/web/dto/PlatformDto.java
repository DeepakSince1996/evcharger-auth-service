package evcharger.auth.web.dto;

import code.document.annotation.Doc;
import evcharger.auth.web.ApiResponse;
import evcharger.auth.web.dto.OrgDto.AccountRequest;
import evcharger.enums.auth.PlatformMembershipStatus;
import evcharger.enums.auth.PlatformRole;
import evcharger.enums.auth.PlatformStatus;
import evcharger.model.auth.platform.Platform;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class PlatformDto {
    private PlatformDto() {
    }

    /** Literal example for "List platforms"; see UserDto.VEHICLE_LIST_EXAMPLE for why this bypasses schema reflection. */
    public static final String PLATFORM_LIST_EXAMPLE = """
            {
              "payload": {
                "platform": [
                  {
                    "id": "01a29d44-50a9-7eeb-aa8b-3ccce8a4289d",
                    "platformCode": "ACME-OEM",
                    "legalName": "Acme Mobility Inc",
                    "displayName": "Acme Mobility",
                    "status": "ACTIVE",
                    "supportEmail": "support@acme-oem.test",
                    "supportPhone": "9765826146",
                    "billingEmail": "billing@acme-oem.test",
                    "createdAt": "2026-12-22T10:20:29.737526Z"
                  }
                ],
                "totalCount": 1
              },
              "responseStatus": {
                "statusCode": "200",
                "statusDesc": "Success",
                "statusDetails": []
              }
            }""";

    /** Literal example for "List platform members"; see UserDto.VEHICLE_LIST_EXAMPLE for why this bypasses schema reflection. */
    public static final String PLATFORM_MEMBER_LIST_EXAMPLE = """
            {
              "payload": {
                "platformMember": [
                  {
                    "id": "01a29d48-0778-7475-b5ae-8a8c0e9cb6e1",
                    "userId": "01a29d48-0778-7475-b5ae-8a8c0e9cb6e2",
                    "fullName": "Priya Platform",
                    "email": "priya@acme-oem.test",
                    "phone": "+919876543210",
                    "status": "ACTIVE",
                    "title": "Platform Operations",
                    "roles": ["USER"],
                    "temporaryPassword": null
                  }
                ],
                "totalCount": 1
              },
              "responseStatus": {
                "statusCode": "200",
                "statusDesc": "Success",
                "statusDetails": []
              }
            }""";

    @Doc(name = "OnboardPlatformRequest", description = "Platform (OEM) to onboard together with its first admin.")
    public record OnboardPlatformRequest(
            @Doc(required = true, nullable = false, lengthMin = 3, lengthMax = 30,
                    description = "Unique platform code: letters, digits, '-' or '_'.", example = "ACME-OEM")
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]{3,30}$", message = "3-30 letters, digits, '-' or '_'") String platformCode,
            @Doc(required = true, nullable = false, lengthMax = 200, description = "Legal name.", example = "Acme Mobility Inc")
            @NotBlank @Size(max = 200) String legalName,
            @Doc(required = true, nullable = false, lengthMax = 150, description = "Display name.", example = "Acme Mobility")
            @NotBlank @Size(max = 150) String displayName,
            @Doc(lengthMax = 150, description = "Support email address.")
            @Email @Size(max = 150) String supportEmail,
            @Doc(description = "Support phone number, 7-15 digits with an optional leading +.")
            @Pattern(regexp = "^\\+?[0-9]{7,15}$", message = "must be 7-15 digits with an optional leading +") String supportPhone,
            @Doc(lengthMax = 150, description = "Billing email address.")
            @Email @Size(max = 150) String billingEmail,
            @Doc(required = true, nullable = false, description = "First ADMIN member of the platform.")
            @NotNull @Valid AccountRequest admin) {
    }

    @Doc(name = "UpdatePlatformRequest", description = "Platform fields to change; omitted fields are left unchanged.")
    public record UpdatePlatformRequest(
            @Doc(lengthMin = 1, lengthMax = 200, description = "Legal name.")
            @Size(min = 1, max = 200) String legalName,
            @Doc(lengthMin = 1, lengthMax = 150, description = "Display name.")
            @Size(min = 1, max = 150) String displayName,
            @Doc(lengthMax = 150, description = "Support email address.")
            @Email @Size(max = 150) String supportEmail,
            @Doc(description = "Support phone number, 7-15 digits with an optional leading +.")
            @Pattern(regexp = "^\\+?[0-9]{7,15}$", message = "must be 7-15 digits with an optional leading +") String supportPhone,
            @Doc(lengthMax = 150, description = "Billing email address.")
            @Email @Size(max = 150) String billingEmail) {
    }

    @Doc(name = "PlatformStatusRequest", description = "New status of a platform.")
    public record PlatformStatusRequest(
            @Doc(required = true, nullable = false, enumClass = PlatformStatus.class, description = "New status.")
            @NotNull PlatformStatus status) {
    }

    @Doc(name = "PlatformResponse", description = "Platform (OEM).")
    public record PlatformResponse(
            @Doc(description = "Platform id.")
            UUID id,
            @Doc(description = "Unique platform code.")
            String platformCode,
            @Doc(description = "Legal name.")
            String legalName,
            @Doc(description = "Display name.")
            String displayName,
            @Doc(enumClass = PlatformStatus.class, description = "Platform status.")
            PlatformStatus status,
            @Doc(description = "Support email address.")
            String supportEmail,
            @Doc(description = "Support phone number.")
            String supportPhone,
            @Doc(description = "Billing email address.")
            String billingEmail,
            @Doc(description = "Creation time.")
            Instant createdAt) {

        public static PlatformResponse from(Platform platform) {
            return new PlatformResponse(platform.getId(), platform.getPlatformCode(), platform.getLegalName(),
                    platform.getDisplayName(), platform.getStatus(), platform.getSupportEmail(),
                    platform.getSupportPhone(), platform.getBillingEmail(), platform.getCreatedAt());
        }
    }

    /** Documents the full {@code {payload, responseStatus}} envelope for single-platform endpoints; never constructed. */
    @Doc(name = "PlatformResponseEnvelope", description = "Envelope wrapping a PlatformResponse.")
    public record PlatformResponseEnvelope(
            @Doc(description = "The platform.")
            PlatformResponse payload,
            @Doc(description = "Outcome of the call.")
            ApiResponse.Status responseStatus) {
    }

    /** Documents the envelope the response advice builds for a page of platforms; never constructed. */
    @Doc(name = "PlatformListResponse", description = "A page of platforms.")
    public record PlatformListResponse(
            @Doc(description = "Platforms.")
            List<PlatformResponse> platform,
            @Doc(description = "Total number of platforms matching the request.")
            long totalCount) {
    }

    /** Documents the full {@code {payload, responseStatus}} envelope for the platform list endpoint; never constructed. */
    @Doc(name = "PlatformListEnvelope", description = "Envelope wrapping a page of platforms.")
    public record PlatformListEnvelope(
            @Doc(description = "Platforms and the total count.")
            PlatformListResponse payload,
            @Doc(description = "Outcome of the call.")
            ApiResponse.Status responseStatus) {
    }

    @Doc(name = "AddPlatformMemberRequest", description = "Person to add to a platform with at least one role.")
    public record AddPlatformMemberRequest(
            @Doc(required = true, nullable = false, lengthMax = 150, description = "Full name.", example = "Priya Platform")
            @NotBlank @Size(max = 150) String fullName,
            @Doc(required = true, nullable = false, lengthMax = 150, description = "Email address; used to sign in.", example = "priya@acme-oem.test")
            @NotBlank @Email @Size(max = 150) String email,
            @Doc(description = "Phone number, 7-15 digits with an optional leading +.")
            @Pattern(regexp = "^\\+?[0-9]{7,15}$", message = "must be 7-15 digits with an optional leading +") String phone,
            @Doc(lengthMin = 8, lengthMax = 72, description = "Initial password; omit to get a one-time temporary password.")
            @Size(min = 8, max = 72) String password,
            @Doc(lengthMax = 100, description = "Job title.")
            @Size(max = 100) String title,
            @Doc(required = true, nullable = false, enumClass = PlatformRole.class, description = "Roles granted inside the platform.")
            @NotEmpty Set<PlatformRole> roles) {
    }

    /** Null fields are left unchanged; roles, when present, replace the current set. */
    @Doc(name = "UpdatePlatformMemberRequest", description = "Platform member fields to change; omitted fields are left unchanged.")
    public record UpdatePlatformMemberRequest(
            @Doc(lengthMax = 100, description = "Job title.")
            @Size(max = 100) String title,
            @Doc(enumClass = PlatformMembershipStatus.class, description = "Membership status.")
            PlatformMembershipStatus status,
            @Doc(enumClass = PlatformRole.class, description = "Replaces the current set of roles when present.")
            Set<PlatformRole> roles) {
    }

    /** temporaryPassword is only populated when the server generated the password. */
    @Doc(name = "PlatformMemberResponse", description = "Member of a platform.")
    public record PlatformMemberResponse(
            @Doc(description = "Membership id.")
            UUID id,
            @Doc(description = "User account id.")
            UUID userId,
            @Doc(description = "Full name.")
            String fullName,
            @Doc(description = "Email address.")
            String email,
            @Doc(description = "Phone number.")
            String phone,
            @Doc(enumClass = PlatformMembershipStatus.class, description = "Membership status.")
            PlatformMembershipStatus status,
            @Doc(description = "Job title.")
            String title,
            @Doc(enumClass = PlatformRole.class, description = "Roles inside the platform.")
            Set<PlatformRole> roles,
            @Doc(description = "One-time temporary password; only returned when the server generated it.")
            String temporaryPassword) {

        public PlatformMemberResponse withTemporaryPassword(String password) {
            return new PlatformMemberResponse(id, userId, fullName, email, phone, status, title, roles, password);
        }
    }

    /** Documents the full {@code {payload, responseStatus}} envelope for single-platform-member endpoints; never constructed. */
    @Doc(name = "PlatformMemberResponseEnvelope", description = "Envelope wrapping a PlatformMemberResponse.")
    public record PlatformMemberResponseEnvelope(
            @Doc(description = "The platform member.")
            PlatformMemberResponse payload,
            @Doc(description = "Outcome of the call.")
            ApiResponse.Status responseStatus) {
    }

    /** Documents the envelope the response advice builds for a page of platform members; never constructed. */
    @Doc(name = "PlatformMemberListResponse", description = "A page of platform members.")
    public record PlatformMemberListResponse(
            @Doc(description = "Platform members.")
            List<PlatformMemberResponse> platformMember,
            @Doc(description = "Total number of platform members matching the request.")
            long totalCount) {
    }

    /** Documents the full {@code {payload, responseStatus}} envelope for the platform member list endpoint; never constructed. */
    @Doc(name = "PlatformMemberListEnvelope", description = "Envelope wrapping a page of platform members.")
    public record PlatformMemberListEnvelope(
            @Doc(description = "Platform members and the total count.")
            PlatformMemberListResponse payload,
            @Doc(description = "Outcome of the call.")
            ApiResponse.Status responseStatus) {
    }

    @Doc(name = "OnboardPlatformResponse", description = "Onboarded platform and its first admin.")
    public record OnboardPlatformResponse(
            @Doc(description = "The created platform.")
            PlatformResponse platform,
            @Doc(description = "The first ADMIN member.")
            PlatformMemberResponse admin) {
    }

    /** Documents the full {@code {payload, responseStatus}} envelope for the onboard-platform endpoint; never constructed. */
    @Doc(name = "OnboardPlatformResponseEnvelope", description = "Envelope wrapping an OnboardPlatformResponse.")
    public record OnboardPlatformResponseEnvelope(
            @Doc(description = "The onboarded platform and its first admin.")
            OnboardPlatformResponse payload,
            @Doc(description = "Outcome of the call.")
            ApiResponse.Status responseStatus) {
    }
}

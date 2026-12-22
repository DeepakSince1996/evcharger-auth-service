package evcharger.auth.web.dto;

import code.document.annotation.Doc;
import evcharger.enums.auth.OrgMembershipStatus;
import evcharger.enums.auth.OrgStatus;
import evcharger.enums.auth.UserRole;
import evcharger.model.auth.org.Organization;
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

public final class OrgDto {
    private OrgDto() {
    }

    public static final String PHONE_PATTERN = "^\\+?[0-9]{7,15}$";

    @Doc(name = "AccountRequest", description = "Person to create as a member of an organization.")
    public record AccountRequest(
            @Doc(required = true, nullable = false, lengthMax = 150, description = "Full name.", example = "Alice Admin")
            @NotBlank @Size(max = 150) String fullName,
            @Doc(required = true, nullable = false, lengthMax = 150, description = "Email address; used to sign in.", example = "alice@acme.test")
            @NotBlank @Email @Size(max = 150) String email,
            @Doc(pattern = PHONE_PATTERN, description = "Phone number, 7-15 digits with an optional leading +.", example = "+919876543210")
            @Pattern(regexp = PHONE_PATTERN, message = "must be 7-15 digits with an optional leading +") String phone,
            @Doc(lengthMin = 8, lengthMax = 72, description = "Initial password; omit to have a temporary password generated.")
            @Size(min = 8, max = 72) String password,
            @Doc(lengthMax = 100, description = "Job title.", example = "Operations Head")
            @Size(max = 100) String title) {
    }

    @Doc(name = "OnboardOrganizationRequest", description = "Organization to onboard together with its first admin.")
    public record OnboardOrganizationRequest(
            @Doc(required = true, nullable = false, lengthMin = 3, lengthMax = 30,
                    description = "Unique organization code: letters, digits, '-' or '_'.", example = "ACME")
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]{3,30}$", message = "3-30 letters, digits, '-' or '_'") String orgCode,
            @Doc(required = true, nullable = false, lengthMax = 200, description = "Legal name.", example = "Acme Energy Pvt Ltd")
            @NotBlank @Size(max = 200) String legalName,
            @Doc(required = true, nullable = false, lengthMax = 150, description = "Display name.", example = "Acme")
            @NotBlank @Size(max = 150) String displayName,
            @Doc(lengthMax = 150, description = "Support email address.")
            @Email @Size(max = 150) String supportEmail,
            @Doc(pattern = PHONE_PATTERN, description = "Support phone number, 7-15 digits with an optional leading +.")
            @Pattern(regexp = PHONE_PATTERN, message = "must be 7-15 digits with an optional leading +") String supportPhone,
            @Doc(lengthMax = 150, description = "Billing email address.")
            @Email @Size(max = 150) String billingEmail,
            @Doc(required = true, nullable = false, description = "First ADMIN member of the organization.")
            @NotNull @Valid AccountRequest admin) {
    }

    @Doc(name = "UpdateOrganizationRequest", description = "Organization fields to change; omitted fields are left unchanged.")
    public record UpdateOrganizationRequest(
            @Doc(lengthMin = 1, lengthMax = 200, description = "Legal name.")
            @Size(min = 1, max = 200) String legalName,
            @Doc(lengthMin = 1, lengthMax = 150, description = "Display name.")
            @Size(min = 1, max = 150) String displayName,
            @Doc(lengthMax = 150, description = "Support email address.")
            @Email @Size(max = 150) String supportEmail,
            @Doc(pattern = PHONE_PATTERN, description = "Support phone number, 7-15 digits with an optional leading +.")
            @Pattern(regexp = PHONE_PATTERN, message = "must be 7-15 digits with an optional leading +") String supportPhone,
            @Doc(lengthMax = 150, description = "Billing email address.")
            @Email @Size(max = 150) String billingEmail) {
    }

    @Doc(name = "OrganizationStatusRequest", description = "New status of an organization.")
    public record OrganizationStatusRequest(
            @Doc(required = true, nullable = false, enumClass = OrgStatus.class, description = "New status.")
            @NotNull OrgStatus status) {
    }

    @Doc(name = "OrganizationResponse", description = "Organization (tenant).")
    public record OrganizationResponse(
            @Doc(description = "Organization id.")
            UUID id,
            @Doc(description = "Unique organization code.")
            String orgCode,
            @Doc(description = "Legal name.")
            String legalName,
            @Doc(description = "Display name.")
            String displayName,
            @Doc(enumClass = OrgStatus.class, description = "Organization status.")
            OrgStatus status,
            @Doc(description = "Support email address.")
            String supportEmail,
            @Doc(description = "Support phone number.")
            String supportPhone,
            @Doc(description = "Billing email address.")
            String billingEmail,
            @Doc(description = "Creation time.")
            Instant createdAt) {

        public static OrganizationResponse from(Organization org) {
            return new OrganizationResponse(org.getId(), org.getOrgCode(), org.getLegalName(), org.getDisplayName(),
                    org.getStatus(), org.getSupportEmail(), org.getSupportPhone(), org.getBillingEmail(),
                    org.getCreatedAt());
        }
    }

    @Doc(name = "AddMemberRequest", description = "Person to add to an organization with at least one role.")
    public record AddMemberRequest(
            @Doc(required = true, nullable = false, lengthMax = 150, description = "Full name.", example = "Mohan Manager")
            @NotBlank @Size(max = 150) String fullName,
            @Doc(required = true, nullable = false, lengthMax = 150, description = "Email address; used to sign in.", example = "mohan@acme.test")
            @NotBlank @Email @Size(max = 150) String email,
            @Doc(pattern = PHONE_PATTERN, description = "Phone number, 7-15 digits with an optional leading +.")
            @Pattern(regexp = PHONE_PATTERN, message = "must be 7-15 digits with an optional leading +") String phone,
            @Doc(lengthMin = 8, lengthMax = 72, description = "Initial password; omit to get a one-time temporary password.")
            @Size(min = 8, max = 72) String password,
            @Doc(lengthMax = 100, description = "Job title.")
            @Size(max = 100) String title,
            @Doc(required = true, nullable = false, enumClass = UserRole.class, description = "Roles granted inside the organization.")
            @NotEmpty Set<UserRole> roles) {
    }

    /** Null fields are left unchanged; roles, when present, replace the current set. */
    @Doc(name = "UpdateMemberRequest", description = "Member fields to change; omitted fields are left unchanged.")
    public record UpdateMemberRequest(
            @Doc(lengthMax = 100, description = "Job title.")
            @Size(max = 100) String title,
            @Doc(enumClass = OrgMembershipStatus.class, description = "Membership status.")
            OrgMembershipStatus status,
            @Doc(enumClass = UserRole.class, description = "Replaces the current set of roles when present.")
            Set<UserRole> roles) {
    }

    /** temporaryPassword is only populated when the server generated the password. */
    @Doc(name = "MemberResponse", description = "Member of an organization.")
    public record MemberResponse(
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
            @Doc(enumClass = OrgMembershipStatus.class, description = "Membership status.")
            OrgMembershipStatus status,
            @Doc(description = "Job title.")
            String title,
            @Doc(enumClass = UserRole.class, description = "Roles inside the organization.")
            Set<UserRole> roles,
            @Doc(description = "One-time temporary password; only returned when the server generated it.")
            String temporaryPassword) {

        public MemberResponse withTemporaryPassword(String password) {
            return new MemberResponse(id, userId, fullName, email, phone, status, title, roles, password);
        }
    }

    @Doc(name = "OnboardResponse", description = "Onboarded organization and its first admin.")
    public record OnboardResponse(
            @Doc(description = "The created organization.")
            OrganizationResponse organization,
            @Doc(description = "The first ADMIN member.")
            MemberResponse admin) {
    }

    @Doc(name = "PageResponse", description = "One page of results.")
    public record PageResponse<T>(
            @Doc(description = "Items of this page.")
            List<T> content,
            @Doc(description = "Zero-based page index.")
            int page,
            @Doc(description = "Requested page size.")
            int size,
            @Doc(description = "Total number of items.")
            long totalElements,
            @Doc(description = "Total number of pages.")
            int totalPages) {
    }
}

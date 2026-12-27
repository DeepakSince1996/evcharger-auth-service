package evcharger.auth.web.dto;

import code.document.annotation.Doc;
import evcharger.auth.web.ApiResponse;
import evcharger.enums.auth.UserAccountStatus;
import evcharger.enums.common.CustomerSegment;
import evcharger.enums.common.RecordStatus;
import evcharger.model.auth.user.UserVehicle;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class UserDto {
    private UserDto() {
    }

    /**
     * Literal example for "List vehicles": the schema-reflection generator wraps a nested
     * record that itself has a List field (like VehicleListResponse) in an extra array when it
     * appears as another record's field (here, VehicleListEnvelope.payload); a literal example
     * takes priority over that and avoids it.
     */
    public static final String VEHICLE_LIST_EXAMPLE = """
            {
              "payload": {
                "vehicle": [
                  {
                    "id": "01a29d48-0778-7475-b5ae-8a8c0e9cb6e1",
                    "registrationNumber": "KA01AB1234",
                    "vin": "MA1ZZW12AZ1234567",
                    "make": "Tata",
                    "model": "Nexon EV",
                    "batteryCapacityKwh": 40.5,
                    "connectorTypeId": null,
                    "isDefault": true,
                    "status": "ACTIVE"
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

    @Doc(name = "RegisterRequest", description = "Driver self-registration.")
    public record RegisterRequest(
            @Doc(required = true, nullable = false, lengthMax = 150, description = "Full name.", example = "Dev Driver")
            @NotBlank @Size(max = 150) String fullName,
            @Doc(required = true, nullable = false, lengthMax = 150, description = "Email address; used to sign in.", example = "dev@example.test")
            @NotBlank @Email @Size(max = 150) String email,
            @Doc(pattern = OrgDto.PHONE_PATTERN, description = "Phone number, 7-15 digits with an optional leading +.", example = "+919876543210")
            @Pattern(regexp = OrgDto.PHONE_PATTERN, message = "must be 7-15 digits with an optional leading +") String phone,
            @Doc(required = true, nullable = false, lengthMin = 8, lengthMax = 72, description = "Password.")
            @NotBlank @Size(min = 8, max = 72) String password) {
    }

    @Doc(name = "UpdateProfileRequest", description = "Profile fields to change; omitted fields are left unchanged.")
    public record UpdateProfileRequest(
            @Doc(lengthMin = 1, lengthMax = 150, description = "Full name.")
            @Size(min = 1, max = 150) String fullName,
            @Doc(pattern = OrgDto.PHONE_PATTERN, description = "Phone number, 7-15 digits with an optional leading +.")
            @Pattern(regexp = OrgDto.PHONE_PATTERN, message = "must be 7-15 digits with an optional leading +") String phone) {
    }

    @Doc(name = "ChangePasswordRequest", description = "Password change for the signed-in user.")
    public record ChangePasswordRequest(
            @Doc(required = true, nullable = false, description = "Current password.")
            @NotBlank String currentPassword,
            @Doc(required = true, nullable = false, lengthMin = 8, lengthMax = 72, description = "New password.")
            @NotBlank @Size(min = 8, max = 72) String newPassword) {
    }

    @Doc(name = "UserResponse", description = "User account.")
    public record UserResponse(
            @Doc(description = "User id.")
            UUID id,
            @Doc(description = "Full name.")
            String fullName,
            @Doc(description = "Email address.")
            String email,
            @Doc(description = "Whether the email address is verified.")
            boolean emailVerified,
            @Doc(description = "Phone number.")
            String phone,
            @Doc(description = "Whether the phone number is verified.")
            boolean phoneVerified,
            @Doc(enumClass = UserAccountStatus.class, description = "Account status.")
            UserAccountStatus status,
            @Doc(enumClass = CustomerSegment.class, description = "Customer segment.")
            CustomerSegment customerSegment,
            @Doc(description = "Organization the user belongs to; absent for drivers.")
            UUID organizationId,
            @Doc(description = "Code of the organization the user belongs to.")
            String organizationCode,
            @Doc(description = "Roles held by the user.")
            Set<String> roles,
            @Doc(description = "Time of the last successful login.")
            Instant lastLoginAt) {
    }

    /** Documents the full {@code {payload, responseStatus}} envelope for this endpoint; never constructed. */
    @Doc(name = "UserResponseEnvelope", description = "Envelope wrapping a UserResponse.")
    public record UserResponseEnvelope(
            @Doc(description = "The user profile.")
            UserResponse payload,
            @Doc(description = "Outcome of the call.")
            ApiResponse.Status responseStatus) {
    }

    @Doc(name = "VehicleRequest", description = "Vehicle of the signed-in user.")
    public record VehicleRequest(
            @Doc(required = true, nullable = false, lengthMax = 20, description = "Registration number.", example = "KA01AB1234")
            @NotBlank @Size(max = 20) String registrationNumber,
            @Doc(lengthMax = 20, description = "Vehicle identification number.")
            @Size(max = 20) String vin,
            @Doc(required = true, nullable = false, lengthMax = 60, description = "Make.", example = "Tata")
            @NotBlank @Size(max = 60) String make,
            @Doc(required = true, nullable = false, lengthMax = 60, description = "Model.", example = "Nexon EV")
            @NotBlank @Size(max = 60) String model,
            @Doc(description = "Battery capacity in kWh; must be positive.", example = "40.5")
            @Positive BigDecimal batteryCapacityKwh,
            @Doc(description = "Preferred connector type id.")
            UUID connectorTypeId,
            @Doc(description = "Whether this is the default vehicle.")
            Boolean isDefault) {
    }

    @Doc(name = "VehicleResponse", description = "Vehicle of the signed-in user.")
    public record VehicleResponse(
            @Doc(description = "Vehicle id.")
            UUID id,
            @Doc(description = "Registration number.")
            String registrationNumber,
            @Doc(description = "Vehicle identification number.")
            String vin,
            @Doc(description = "Make.")
            String make,
            @Doc(description = "Model.")
            String model,
            @Doc(description = "Battery capacity in kWh.")
            BigDecimal batteryCapacityKwh,
            @Doc(description = "Preferred connector type id.")
            UUID connectorTypeId,
            @Doc(description = "Whether this is the default vehicle.")
            boolean isDefault,
            @Doc(enumClass = RecordStatus.class, description = "Vehicle status.")
            RecordStatus status) {

        public static VehicleResponse from(UserVehicle v) {
            return new VehicleResponse(v.getId(), v.getRegistrationNumber(), v.getVin(), v.getMake(), v.getModel(),
                    v.getBatteryCapacityKwh(), v.getConnectorTypeId(), Boolean.TRUE.equals(v.getIsDefault()),
                    v.getStatus());
        }
    }

    /** Documents the full {@code {payload, responseStatus}} envelope for single-vehicle endpoints; never constructed. */
    @Doc(name = "VehicleResponseEnvelope", description = "Envelope wrapping a VehicleResponse.")
    public record VehicleResponseEnvelope(
            @Doc(description = "The vehicle.")
            VehicleResponse payload,
            @Doc(description = "Outcome of the call.")
            ApiResponse.Status responseStatus) {
    }

    /** Documents the envelope the response advice builds for {@code List<VehicleResponse>}; never constructed. */
    @Doc(name = "VehicleListResponse", description = "The signed-in user's vehicles.")
    public record VehicleListResponse(
            @Doc(description = "Total number of vehicles.")
            long totalCount,
            @Doc(description = "Vehicles.")
            List<VehicleResponse> vehicle) {
    }

    /** Documents the full {@code {payload, responseStatus}} envelope for the vehicle list endpoint; never constructed. */
    @Doc(name = "VehicleListEnvelope", description = "Envelope wrapping the signed-in user's vehicles.")
    public record VehicleListEnvelope(
            @Doc(description = "Vehicles and the total count.")
            VehicleListResponse payload,
            @Doc(description = "Outcome of the call.")
            ApiResponse.Status responseStatus) {
    }
}

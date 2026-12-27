package evcharger.auth.web;

import code.document.annotation.APIDoc;
import code.document.annotation.Response;
import code.document.annotation.RestProp;
import evcharger.auth.security.CurrentUser;
import evcharger.auth.service.UserService;
import evcharger.auth.service.VehicleService;
import evcharger.auth.web.dto.UserDto.*;
import static evcharger.auth.web.dto.UserDto.VEHICLE_LIST_EXAMPLE;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Self-service endpoints for the signed-in user; they need a user token, not a service token. */
@RestController
@RequestMapping("/api/v1/users/me")
public class UserController {
    private final UserService users;
    private final VehicleService vehicles;

    public UserController(UserService users, VehicleService vehicles) {
        this.users = users;
        this.vehicles = vehicles;
    }

    @GetMapping
    @APIDoc(reqCode = "USER-001", name = "Get profile",
            description = "Returns the profile of the signed-in user. Needs a user token, not a service token.",
            defaultResponses = {401, 403}, since = "0.1.0",
            responses = @Response(code = 200, description = "The user profile.", schema = UserResponseEnvelope.class))
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return users.me(CurrentUser.from(jwt).requireUserId());
    }

    @PatchMapping
    @APIDoc(reqCode = "USER-002", name = "Update profile",
            description = "Updates the name and phone of the signed-in user; omitted fields are left unchanged.",
            request = UpdateProfileRequest.class, defaultResponses = {400, 401, 403}, since = "0.1.0",
            responses = @Response(code = 200, description = "The updated profile.", schema = UserResponseEnvelope.class))
    public UserResponse updateProfile(@Valid @RequestBody UpdateProfileRequest request, @AuthenticationPrincipal Jwt jwt) {
        return users.updateProfile(CurrentUser.from(jwt).requireUserId(), request);
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @APIDoc(reqCode = "USER-003", name = "Change password",
            description = "Changes the password of the signed-in user after checking the current one.",
            request = ChangePasswordRequest.class, defaultResponses = {400, 401, 403}, since = "0.1.0",
            responses = @Response(code = 204, description = "Password changed."))
    public void changePassword(@Valid @RequestBody ChangePasswordRequest request, @AuthenticationPrincipal Jwt jwt) {
        users.changePassword(CurrentUser.from(jwt).requireUserId(), request);
    }

    @GetMapping("/vehicles")
    @APIDoc(reqCode = "USER-004", name = "List vehicles",
            description = "Lists the vehicles of the signed-in user.",
            defaultResponses = {401, 403}, since = "0.1.0",
            responses = @Response(code = 200, description = "The user's vehicles.", schema = VehicleListEnvelope.class,
                    example = VEHICLE_LIST_EXAMPLE))
    public List<VehicleResponse> listVehicles(@AuthenticationPrincipal Jwt jwt) {
        return vehicles.list(CurrentUser.from(jwt).requireUserId());
    }

    @PostMapping("/vehicles")
    @ResponseStatus(HttpStatus.CREATED)
    @APIDoc(reqCode = "USER-005", name = "Add vehicle",
            description = "Adds a vehicle to the signed-in user.",
            request = VehicleRequest.class, defaultResponses = {400, 401, 403, 409}, since = "0.1.0",
            responses = @Response(code = 201, description = "Vehicle added.", schema = VehicleResponseEnvelope.class))
    public VehicleResponse addVehicle(@Valid @RequestBody VehicleRequest request, @AuthenticationPrincipal Jwt jwt) {
        return vehicles.create(CurrentUser.from(jwt).requireUserId(), request);
    }

    @GetMapping("/vehicles/{vehicleId}")
    @APIDoc(reqCode = "USER-006", name = "Get vehicle",
            description = "Returns a vehicle of the signed-in user.",
            pathVariables = @RestProp(name = "vehicleId", type = "UUID", description = "Vehicle id."),
            defaultResponses = {401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 200, description = "The vehicle.", schema = VehicleResponseEnvelope.class))
    public VehicleResponse getVehicle(@PathVariable UUID vehicleId, @AuthenticationPrincipal Jwt jwt) {
        return vehicles.get(CurrentUser.from(jwt).requireUserId(), vehicleId);
    }

    @PutMapping("/vehicles/{vehicleId}")
    @APIDoc(reqCode = "USER-007", name = "Update vehicle",
            description = "Replaces the details of a vehicle of the signed-in user.",
            request = VehicleRequest.class,
            pathVariables = @RestProp(name = "vehicleId", type = "UUID", description = "Vehicle id."),
            defaultResponses = {400, 401, 403, 404, 409}, since = "0.1.0",
            responses = @Response(code = 200, description = "The updated vehicle.", schema = VehicleResponseEnvelope.class))
    public VehicleResponse updateVehicle(@PathVariable UUID vehicleId, @Valid @RequestBody VehicleRequest request,
                                         @AuthenticationPrincipal Jwt jwt) {
        return vehicles.update(CurrentUser.from(jwt).requireUserId(), vehicleId, request);
    }

    @DeleteMapping("/vehicles/{vehicleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @APIDoc(reqCode = "USER-008", name = "Delete vehicle",
            description = "Deletes a vehicle of the signed-in user. The registration number cannot be reused afterwards.",
            pathVariables = @RestProp(name = "vehicleId", type = "UUID", description = "Vehicle id."),
            defaultResponses = {401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 204, description = "Vehicle deleted."))
    public void deleteVehicle(@PathVariable UUID vehicleId, @AuthenticationPrincipal Jwt jwt) {
        vehicles.delete(CurrentUser.from(jwt).requireUserId(), vehicleId);
    }
}

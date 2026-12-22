package evcharger.auth.service;

import evcharger.auth.exception.ApiException;
import evcharger.auth.repository.UserAccountRepository;
import evcharger.auth.repository.UserVehicleRepository;
import evcharger.auth.web.dto.UserDto.VehicleRequest;
import evcharger.auth.web.dto.UserDto.VehicleResponse;
import evcharger.enums.common.RecordStatus;
import evcharger.model.auth.user.UserAccount;
import evcharger.model.auth.user.UserVehicle;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class VehicleService {
    private final UserVehicleRepository vehicles;
    private final UserAccountRepository users;

    public VehicleService(UserVehicleRepository vehicles, UserAccountRepository users) {
        this.vehicles = vehicles;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public List<VehicleResponse> list(UUID userId) {
        return vehicles.findByUserIdOrderByCreatedAtAsc(userId).stream().map(VehicleResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public VehicleResponse get(UUID userId, UUID vehicleId) {
        return VehicleResponse.from(find(userId, vehicleId));
    }

    @Transactional
    public VehicleResponse create(UUID userId, VehicleRequest request) {
        UserAccount user = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        String registration = normalizeRegistration(request.registrationNumber());
        String vin = normalizeVin(request.vin());
        if (vehicles.existsByRegistrationNumber(registration)) {
            throw ApiException.conflict("REGISTRATION_IN_USE", "A vehicle with this registration number already exists");
        }
        if (vin != null && vehicles.existsByVin(vin)) {
            throw ApiException.conflict("VIN_IN_USE", "A vehicle with this VIN already exists");
        }
        boolean first = vehicles.findByUserIdOrderByCreatedAtAsc(userId).isEmpty();
        UserVehicle vehicle = new UserVehicle();
        vehicle.setUser(user);
        vehicle.setRegistrationNumber(registration);
        vehicle.setVin(vin);
        apply(vehicle, request);
        vehicle.setStatus(RecordStatus.ACTIVE);
        vehicle.setIsDefault(first || Boolean.TRUE.equals(request.isDefault()));
        vehicle.setCreatedBy(userId);
        if (vehicle.getIsDefault()) {
            clearDefault(userId, null);
        }
        return VehicleResponse.from(vehicles.save(vehicle));
    }

    @Transactional
    public VehicleResponse update(UUID userId, UUID vehicleId, VehicleRequest request) {
        UserVehicle vehicle = find(userId, vehicleId);
        String registration = normalizeRegistration(request.registrationNumber());
        String vin = normalizeVin(request.vin());
        if (!registration.equals(vehicle.getRegistrationNumber()) && vehicles.existsByRegistrationNumber(registration)) {
            throw ApiException.conflict("REGISTRATION_IN_USE", "A vehicle with this registration number already exists");
        }
        if (vin != null && !vin.equals(vehicle.getVin()) && vehicles.existsByVin(vin)) {
            throw ApiException.conflict("VIN_IN_USE", "A vehicle with this VIN already exists");
        }
        vehicle.setRegistrationNumber(registration);
        vehicle.setVin(vin);
        apply(vehicle, request);
        if (Boolean.TRUE.equals(request.isDefault()) && !Boolean.TRUE.equals(vehicle.getIsDefault())) {
            clearDefault(userId, vehicleId);
            vehicle.setIsDefault(true);
        }
        vehicle.setUpdatedBy(userId);
        return VehicleResponse.from(vehicle);
    }

    /** Soft-deletes the vehicle; if it was the default, the oldest remaining vehicle becomes the default. */
    @Transactional
    public void delete(UUID userId, UUID vehicleId) {
        UserVehicle vehicle = find(userId, vehicleId);
        boolean wasDefault = Boolean.TRUE.equals(vehicle.getIsDefault());
        vehicle.setDeletedAt(Instant.now());
        vehicle.setIsDefault(false);
        vehicle.setStatus(RecordStatus.INACTIVE);
        vehicle.setUpdatedBy(userId);
        vehicles.flush();
        if (wasDefault) {
            vehicles.findByUserIdOrderByCreatedAtAsc(userId).stream().findFirst()
                    .ifPresent(next -> next.setIsDefault(true));
        }
    }

    private void apply(UserVehicle vehicle, VehicleRequest request) {
        vehicle.setMake(request.make().trim());
        vehicle.setModel(request.model().trim());
        vehicle.setBatteryCapacityKwh(request.batteryCapacityKwh());
        vehicle.setConnectorTypeId(request.connectorTypeId());
    }

    private void clearDefault(UUID userId, UUID exceptVehicleId) {
        vehicles.findByUserIdOrderByCreatedAtAsc(userId).stream()
                .filter(v -> !v.getId().equals(exceptVehicleId) && Boolean.TRUE.equals(v.getIsDefault()))
                .forEach(v -> v.setIsDefault(false));
    }

    private UserVehicle find(UUID userId, UUID vehicleId) {
        return vehicles.findByIdAndUserId(vehicleId, userId).orElseThrow(() -> ApiException.notFound("Vehicle"));
    }

    private static String normalizeRegistration(String value) {
        return value.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }

    private static String normalizeVin(String value) {
        return value == null || value.isBlank() ? null : value.trim().toUpperCase(Locale.ROOT);
    }
}

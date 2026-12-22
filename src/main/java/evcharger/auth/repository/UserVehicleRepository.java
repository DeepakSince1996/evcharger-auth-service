package evcharger.auth.repository;

import evcharger.model.auth.user.UserVehicle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserVehicleRepository extends JpaRepository<UserVehicle, UUID> {
    List<UserVehicle> findByUserIdOrderByCreatedAtAsc(UUID userId);

    Optional<UserVehicle> findByIdAndUserId(UUID id, UUID userId);

    boolean existsByRegistrationNumber(String registrationNumber);

    boolean existsByVin(String vin);
}

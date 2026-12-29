package evcharger.auth.repository;

import evcharger.model.auth.platform.Platform;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PlatformRepository extends JpaRepository<Platform, UUID> {
    Optional<Platform> findByPlatformCode(String platformCode);

    boolean existsByPlatformCode(String platformCode);
}

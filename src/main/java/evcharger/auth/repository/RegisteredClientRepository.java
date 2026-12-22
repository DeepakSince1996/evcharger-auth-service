package evcharger.auth.repository;

import evcharger.auth.domain.RegisteredClient;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface RegisteredClientRepository extends JpaRepository<RegisteredClient, UUID> {
    Optional<RegisteredClient> findByClientId(String clientId);

    boolean existsByClientId(String clientId);
}

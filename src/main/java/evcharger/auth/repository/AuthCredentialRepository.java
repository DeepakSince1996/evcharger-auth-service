package evcharger.auth.repository;

import evcharger.enums.auth.CredentialType;
import evcharger.model.auth.user.AuthCredential;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AuthCredentialRepository extends JpaRepository<AuthCredential, UUID> {
    Optional<AuthCredential> findByUserIdAndCredentialType(UUID userId, CredentialType credentialType);
}

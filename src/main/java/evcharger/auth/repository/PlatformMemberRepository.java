package evcharger.auth.repository;

import evcharger.enums.auth.PlatformMembershipStatus;
import evcharger.model.auth.platform.PlatformMember;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;
import java.util.UUID;

public interface PlatformMemberRepository extends JpaRepository<PlatformMember, UUID> {
    @Query("select m from PlatformMember m join fetch m.platform where m.user.id = :userId")
    Optional<PlatformMember> findByUserId(UUID userId);

    @Query("select m from PlatformMember m join fetch m.user where m.id = :id and m.platform.id = :platformId")
    Optional<PlatformMember> findByIdAndPlatformId(UUID id, UUID platformId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from PlatformMember m where m.id = :id and m.platform.id = :platformId")
    Optional<PlatformMember> findForUpdate(UUID id, UUID platformId);

    @Query(value = "select m from PlatformMember m join fetch m.user where m.platform.id = :platformId and m.status <> :excluded",
            countQuery = "select count(m) from PlatformMember m where m.platform.id = :platformId and m.status <> :excluded")
    Page<PlatformMember> findByPlatform(UUID platformId, PlatformMembershipStatus excluded, Pageable pageable);
}

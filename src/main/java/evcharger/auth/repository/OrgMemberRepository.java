package evcharger.auth.repository;

import evcharger.enums.auth.OrgMembershipStatus;
import evcharger.model.auth.org.OrgMember;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;
import java.util.UUID;

public interface OrgMemberRepository extends JpaRepository<OrgMember, UUID> {
    @Query("select m from OrgMember m join fetch m.organization where m.user.id = :userId")
    Optional<OrgMember> findByUserId(UUID userId);

    @Query("select m from OrgMember m join fetch m.user where m.id = :id and m.organization.id = :orgId")
    Optional<OrgMember> findByIdAndOrganizationId(UUID id, UUID orgId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from OrgMember m where m.id = :id and m.organization.id = :orgId")
    Optional<OrgMember> findForUpdate(UUID id, UUID orgId);

    @Query(value = "select m from OrgMember m join fetch m.user where m.organization.id = :orgId and m.status <> :excluded",
            countQuery = "select count(m) from OrgMember m where m.organization.id = :orgId and m.status <> :excluded")
    Page<OrgMember> findByOrganization(UUID orgId, OrgMembershipStatus excluded, Pageable pageable);
}

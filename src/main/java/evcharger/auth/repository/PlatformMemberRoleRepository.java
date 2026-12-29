package evcharger.auth.repository;

import evcharger.enums.auth.PlatformMembershipStatus;
import evcharger.enums.auth.PlatformRole;
import evcharger.model.auth.platform.PlatformMemberRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface PlatformMemberRoleRepository extends JpaRepository<PlatformMemberRole, UUID> {
    @Query("select r from PlatformMemberRole r where r.platformMember.id = :memberId")
    List<PlatformMemberRole> findByMemberId(UUID memberId);

    @Query("select r from PlatformMemberRole r where r.platformMember.id in :memberIds")
    List<PlatformMemberRole> findByMemberIds(Collection<UUID> memberIds);

    @Query("""
            select count(r) from PlatformMemberRole r
            where r.platformMember.platform.id = :platformId and r.role = :role and r.platformMember.status = :status
            """)
    long countByPlatformAndRoleAndMemberStatus(UUID platformId, PlatformRole role, PlatformMembershipStatus status);
}

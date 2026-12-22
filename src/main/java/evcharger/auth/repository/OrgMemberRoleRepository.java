package evcharger.auth.repository;

import evcharger.enums.auth.OrgMembershipStatus;
import evcharger.enums.auth.UserRole;
import evcharger.model.auth.org.OrgMemberRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface OrgMemberRoleRepository extends JpaRepository<OrgMemberRole, UUID> {
    @Query("select r from OrgMemberRole r where r.orgMember.id = :memberId")
    List<OrgMemberRole> findByMemberId(UUID memberId);

    @Query("select r from OrgMemberRole r where r.orgMember.id in :memberIds")
    List<OrgMemberRole> findByMemberIds(Collection<UUID> memberIds);

    @Query("""
            select count(r) from OrgMemberRole r
            where r.orgMember.organization.id = :orgId and r.role = :role and r.orgMember.status = :status
            """)
    long countByOrganizationAndRoleAndMemberStatus(UUID orgId, UserRole role, OrgMembershipStatus status);
}

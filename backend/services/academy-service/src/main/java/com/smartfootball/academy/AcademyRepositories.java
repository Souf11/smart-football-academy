package com.smartfootball.academy;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.UUID;

interface BranchRepository extends JpaRepository<Branch, UUID> {}
interface FacilityRepository extends JpaRepository<Facility, UUID> {
    Page<Facility> findByBranchId(UUID branchId, Pageable pageable);
    boolean existsByBranchId(UUID branchId);
}
interface CoachRepository extends JpaRepository<Coach, UUID> {
    Page<Coach> findByBranchId(UUID branchId, Pageable pageable);
    boolean existsByBranchId(UUID branchId);
}
interface TeamRepository extends JpaRepository<Team, UUID> {
    Page<Team> findByBranchId(UUID branchId, Pageable pageable);
    Page<Team> findByIdIn(Collection<UUID> ids, Pageable pageable);
    Page<Team> findByBranchIdAndIdIn(UUID branchId, Collection<UUID> ids, Pageable pageable);
    boolean existsByBranchId(UUID branchId);
    boolean existsByCoachId(UUID coachId);
}

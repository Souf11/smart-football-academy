package com.smartfootball.academy;

import java.util.Collection;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface TeamRepository extends JpaRepository<Team, UUID> {
    Page<Team> findByArchivedFalse(Pageable pageable);
    Page<Team> findByAcademyIdAndArchivedFalse(UUID academyId, Pageable pageable);
    Page<Team> findByIdInAndArchivedFalse(Collection<UUID> ids, Pageable pageable);
    Page<Team> findByAcademyIdAndIdInAndArchivedFalse(UUID academyId, Collection<UUID> ids, Pageable pageable);
    Page<Team> findByAcademyId(UUID academyId, Pageable pageable);
    Page<Team> findByIdIn(Collection<UUID> ids, Pageable pageable);
    Page<Team> findByAcademyIdAndIdIn(UUID academyId, Collection<UUID> ids, Pageable pageable);
    boolean existsByAcademyId(UUID academyId);
    boolean existsByAcademyIdAndArchivedFalse(UUID academyId);
    boolean existsByAcademyIdAndIdIn(UUID academyId, Collection<UUID> ids);
}

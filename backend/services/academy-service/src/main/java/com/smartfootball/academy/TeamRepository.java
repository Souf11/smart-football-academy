package com.smartfootball.academy;

import java.util.Collection;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface TeamRepository extends JpaRepository<Team, UUID> {
    Page<Team> findByAcademyId(UUID academyId, Pageable pageable);
    Page<Team> findByIdIn(Collection<UUID> ids, Pageable pageable);
    Page<Team> findByAcademyIdAndIdIn(UUID academyId, Collection<UUID> ids, Pageable pageable);
    boolean existsByAcademyId(UUID academyId);
    boolean existsByAcademyIdAndIdIn(UUID academyId, Collection<UUID> ids);
}

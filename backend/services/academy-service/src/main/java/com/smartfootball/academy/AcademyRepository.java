package com.smartfootball.academy;

import java.util.UUID;
import java.util.Collection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface AcademyRepository extends JpaRepository<Academy, UUID> {
    Page<Academy> findByArchivedFalse(Pageable pageable);

    @Query("select a from Academy a where (:includeArchived = true or a.archived = false) and exists "
            + "(select t.id from Team t where t.academyId = a.id and t.id in :teamIds)")
    Page<Academy> findAssigned(Collection<UUID> teamIds, boolean includeArchived, Pageable pageable);
}

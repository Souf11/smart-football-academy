package com.smartfootball.player;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface PlayerRepository extends JpaRepository<Player, UUID> {
    Page<Player> findByTeamId(UUID teamId, Pageable pageable);
    Page<Player> findByArchivedFalse(Pageable pageable);
    Page<Player> findByTeamIdAndArchivedFalse(UUID teamId, Pageable pageable);
}

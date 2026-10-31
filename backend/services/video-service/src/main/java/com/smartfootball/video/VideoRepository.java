package com.smartfootball.video;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface VideoRepository extends JpaRepository<VideoMetadata, UUID> {
    Page<VideoMetadata> findByTeamId(UUID teamId, Pageable pageable);
}

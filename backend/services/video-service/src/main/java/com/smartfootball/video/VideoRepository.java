package com.smartfootball.video;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

interface VideoRepository extends JpaRepository<VideoAsset, UUID> {
    Page<VideoAsset> findByTeamIdAndState(UUID teamId, VideoAsset.State state, Pageable pageable);
    List<VideoAsset> findByStateNotAndExpiresAtBefore(VideoAsset.State state, Instant expiresAt, Pageable page);
    @Query("select v from VideoAsset v where (v.state = :ready and v.createdAt < :cutoff) or (v.state = :uploading and v.expiresAt < :now)")
    List<VideoAsset> findRetentionCandidates(@Param("ready") VideoAsset.State ready,
            @Param("uploading") VideoAsset.State uploading, @Param("cutoff") Instant cutoff, @Param("now") Instant now, Pageable page);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from VideoAsset v where v.id = :id")
    Optional<VideoAsset> lockById(@Param("id") UUID id);
}

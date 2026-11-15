package com.smartfootball.administration;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
interface AcademySettingsRepository extends JpaRepository<AcademySettings, UUID> {
    Optional<AcademySettings> findFirstByOrderByCreatedAtAsc();
}

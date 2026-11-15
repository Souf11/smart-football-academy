package com.smartfootball.administration;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
interface ProfilePreferenceRepository extends JpaRepository<ProfilePreference, UUID> {
    Optional<ProfilePreference> findBySubject(String subject);
}

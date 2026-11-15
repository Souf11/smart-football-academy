package com.smartfootball.administration;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
interface SeasonRepository extends JpaRepository<Season, UUID> {}

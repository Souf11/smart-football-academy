package com.smartfootball.academy;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface AcademyRepository extends JpaRepository<Academy, UUID> {}

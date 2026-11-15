package com.smartfootball.academy;

import jakarta.persistence.MappedSuperclass;
import com.smartfootball.common.persistence.TenantEntity;

@MappedSuperclass
abstract class AcademyEntity extends TenantEntity {}

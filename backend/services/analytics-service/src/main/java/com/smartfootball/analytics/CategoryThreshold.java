package com.smartfootball.analytics;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

@Entity
@Table(name = "category_threshold", uniqueConstraints = @UniqueConstraint(columnNames = {"academy_id", "category"}))
class CategoryThreshold extends TenantEntity {
    @Column(nullable = false, length = 30) String category;
    @Column(nullable = false) double sprintKmh;
    @Column(nullable = false) double highIntensityKmh;
    protected CategoryThreshold() {}
}
interface CategoryThresholdRepository extends JpaRepository<CategoryThreshold, UUID> {
    Optional<CategoryThreshold> findByCategory(String category);
}

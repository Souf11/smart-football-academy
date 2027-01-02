package com.smartfootball.common.persistence;

import com.smartfootball.common.tenant.TenantContext;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TenantEntityTest {
    static class Sample extends TenantEntity {
        void persist() { initializeTenantEntity(); }
        void update() { updateTenantEntity(); }
    }

    @Test void initializesTimestampsAndBindsToCurrentAcademy() {
        UUID tenant = UUID.randomUUID();
        Sample entity = new Sample();
        TenantContext.runAs(tenant, entity::persist);
        assertThat(entity.getId()).isNotNull();
        assertThat(entity.getAcademyId()).isEqualTo(tenant);
        assertThat(entity.getCreatedAt()).isNotNull().isEqualTo(entity.getUpdatedAt());
        assertThat(entity.getCreatedAt().getNano() % 1000).isZero();
        assertThat(entity.getVersion()).isNull();
    }

    @Test void deniesCrossAcademyWrite() {
        Sample entity = new Sample();
        entity.academyId = UUID.randomUUID();
        TenantContext.runAs(UUID.randomUUID(), () -> assertThatThrownBy(entity::persist)
                .isInstanceOf(IllegalStateException.class).hasMessage("Cross-academy write denied."));
        assertThat(entity.getCreatedAt()).isNull();
    }

    @Test void preUpdateRefreshesOnlyUpdatedAt() {
        Sample entity = new Sample();
        TenantContext.runAs(UUID.randomUUID(), entity::persist);
        Instant created = entity.getCreatedAt();
        entity.updatedAt = Instant.parse("2020-01-01T00:00:00Z");
        TenantContext.runAs(entity.getAcademyId(), entity::update);
        assertThat(entity.getCreatedAt()).isEqualTo(created);
        assertThat(entity.getUpdatedAt()).isAfterOrEqualTo(created);
        assertThat(entity.getUpdatedAt().getNano() % 1000).isZero();
    }
}

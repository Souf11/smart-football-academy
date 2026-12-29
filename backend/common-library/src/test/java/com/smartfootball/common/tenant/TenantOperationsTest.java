package com.smartfootball.common.tenant;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class TenantOperationsTest {
    @Test void failureInOneAcademyDoesNotStopTheOthers() {
        UUID failing = UUID.randomUUID(), healthy = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(RowMapper.class))).thenReturn(List.of(failing, healthy));
        List<UUID> completed = new ArrayList<>();
        new TenantOperations(jdbc).forEachTenant(tenant -> {
            assertThat(TenantContext.requireAcademyId()).isEqualTo(tenant);
            if (tenant.equals(failing)) throw new IllegalStateException("storage unavailable");
            completed.add(tenant);
        });
        assertThat(completed).containsExactly(healthy);
        assertThat(TenantContext.currentAcademyId()).isEqualTo(TenantContext.SYSTEM);
    }
}

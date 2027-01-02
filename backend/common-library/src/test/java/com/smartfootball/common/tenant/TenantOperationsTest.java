package com.smartfootball.common.tenant;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
    @Test void registerInsertsOnlyUnknownTenantsAndIgnoresConcurrentInsert() {
        UUID fresh = UUID.randomUUID(), existing = UUID.randomUUID(), racing = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), any(UUID.class))).thenReturn(0, 1, 0, null);
        when(jdbc.update(anyString(), any(UUID.class))).thenReturn(1);
        doThrow(new DuplicateKeyException("already inserted")).when(jdbc)
                .update("insert into tenant_registry(academy_id) values (?)", racing);
        TenantOperations operations = new TenantOperations(jdbc);
        operations.register(fresh);
        operations.register(existing);
        operations.register(racing);
        operations.register(UUID.randomUUID());
        verify(jdbc).update("insert into tenant_registry(academy_id) values (?)", fresh);
        verify(jdbc).update("insert into tenant_registry(academy_id) values (?)", racing);
        verify(jdbc, times(2)).update(anyString(), any(UUID.class));
    }
    @Test void lockCurrentTenantRequiresRegisteredAcademyContext() {
        UUID registered = UUID.randomUUID(), missing = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), eq(UUID.class), any(UUID.class)))
                .thenReturn(List.of(), List.of(registered));
        TenantOperations operations = new TenantOperations(jdbc);
        assertThatThrownBy(operations::lockCurrentTenant).isInstanceOf(IllegalStateException.class)
                .hasMessage("An academy context is required.");
        TenantContext.runAs(missing, () -> assertThatThrownBy(operations::lockCurrentTenant)
                .isInstanceOf(IllegalStateException.class).hasMessage("The academy is not registered."));
        TenantContext.runAs(registered, operations::lockCurrentTenant);
        assertThat(TenantContext.currentAcademyId()).isEqualTo(TenantContext.SYSTEM);
    }
}

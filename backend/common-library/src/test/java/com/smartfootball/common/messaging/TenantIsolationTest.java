package com.smartfootball.common.messaging;

import com.smartfootball.common.tenant.TenantContext;
import com.smartfootball.common.tenant.TenantPersistenceConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

@DataJpaTest(properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false"})
@ContextConfiguration(classes = TenantIsolationTest.TestApplication.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class TenantIsolationTest {
    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import(TenantPersistenceConfiguration.class)
    static class TestApplication {}

    @Autowired OutboxRepository outbox;

    @Test void bothQueriesAndPrimaryKeyLookupsRespectAcademyBoundaries() {
        UUID first = UUID.randomUUID(), second = UUID.randomUUID();
        var saved = TenantContext.withTenant(first, () -> outbox.saveAndFlush(new OutboxEvent("player.created", "{}")));
        TenantContext.runAs(second, () -> {
            assertThat(outbox.findAll()).isEmpty();
            assertThat(outbox.findById(saved.getId())).isEmpty();
        });
        TenantContext.runAs(first, () -> assertThat(outbox.findById(saved.getId())).isPresent());
    }

    @Test void tenantContextIsRestoredAfterNestedCallsAndFailures() {
        UUID first = UUID.randomUUID();
        TenantContext.runAs(first, () -> {
            assertThatThrownBy(() -> TenantContext.runAs(UUID.randomUUID(), () -> { throw new IllegalStateException("failure"); }))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(TenantContext.requireAcademyId()).isEqualTo(first);
        });
        assertThat(TenantContext.currentAcademyId()).isEqualTo(TenantContext.SYSTEM);
        assertThatThrownBy(TenantContext::requireAcademyId).isInstanceOf(IllegalStateException.class);
    }
}

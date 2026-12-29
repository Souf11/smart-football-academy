package com.smartfootball.common.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartfootball.common.tenant.TenantContext;
import com.smartfootball.common.tenant.TenantOperations;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@DataJpaTest(properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false"})
@ContextConfiguration(classes = TenantIsolationTest.TestApplication.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OutboxDispatcherTest {
    @Autowired OutboxRepository outbox;
    @Autowired PlatformTransactionManager transactions;
    @Autowired JdbcTemplate jdbc;
    private final UUID academy = UUID.randomUUID();
    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    private OutboxDispatcher dispatcher;

    @BeforeEach void createDispatcher() {
        TenantOperations tenants = mock(TenantOperations.class);
        doAnswer(call -> {
            Consumer<UUID> work = call.getArgument(0);
            TenantContext.runAs(academy, () -> work.accept(academy));
            return null;
        }).when(tenants).forEachTenant(any());
        dispatcher = new OutboxDispatcher(tenants, outbox, rabbit, new ObjectMapper().findAndRegisterModules(), transactions, true);
    }

    @Test void routedEventIsPublishedOnce() {
        broker(true, true);
        UUID id = save();
        dispatch(3);
        assertThat(load(id).publishedAt).isNotNull();
        verify(rabbit, times(1)).convertAndSend(anyString(), anyString(), any(Object.class), any(CorrelationData.class));
    }

    @Test void eventWithoutSubscriberIsRetriedForALimitedTime() {
        broker(true, false);
        UUID id = save();
        dispatch(1);
        assertThat(load(id).publishedAt).as("a consumer may still be starting").isNull();
        dispatch(20);
        assertThat(load(id).publishedAt).isNotNull();
        verify(rabbit, times(OutboxDispatcher.MAX_UNROUTED_ATTEMPTS)).convertAndSend(anyString(), anyString(), any(Object.class), any(CorrelationData.class));
    }

    @Test void eventRejectedByTheBrokerIsNeverDropped() {
        broker(false, true);
        UUID id = save();
        dispatch(20);
        assertThat(load(id).publishedAt).isNull();
        assertThat(load(id).attempts).isEqualTo(20);
    }

    private void broker(boolean ack, boolean routed) {
        doAnswer(call -> {
            CorrelationData correlation = call.getArgument(3);
            if (!routed) correlation.setReturned(new ReturnedMessage(new Message(new byte[0], new MessageProperties()), 312, "NO_ROUTE", "exchange", "key"));
            correlation.getFuture().complete(new CorrelationData.Confirm(ack, null));
            return null;
        }).when(rabbit).convertAndSend(anyString(), anyString(), any(Object.class), any(CorrelationData.class));
    }
    private UUID save() { return TenantContext.withTenant(academy, () -> outbox.saveAndFlush(new OutboxEvent("player.updated", "{}")).getId()); }
    private OutboxEvent load(UUID id) { return TenantContext.withTenant(academy, () -> outbox.findById(id).orElseThrow()); }
    private void dispatch(int times) {
        for (int i = 0; i < times; i++) {
            jdbc.update("update domain_outbox set available_at = ? where academy_id = ?", Timestamp.from(Instant.now().minusSeconds(1)), academy);
            dispatcher.dispatch();
        }
    }
}

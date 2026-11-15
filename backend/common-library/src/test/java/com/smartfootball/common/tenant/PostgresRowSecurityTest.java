package com.smartfootball.common.tenant;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import java.sql.*;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
class PostgresRowSecurityTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @BeforeAll static void migrateAndCreateRestrictedRuntimeLogin() throws Exception {
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/common", "classpath:db/tenant/postgresql").load().migrate();
        try (Connection admin = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()); var sql = admin.createStatement()) {
            sql.execute("CREATE ROLE tenant_runtime LOGIN PASSWORD 'synthetic-test-only' NOSUPERUSER NOBYPASSRLS");
            sql.execute("GRANT USAGE ON SCHEMA public TO tenant_runtime");
            sql.execute("GRANT SELECT, INSERT, UPDATE, DELETE ON domain_outbox TO tenant_runtime");
        }
    }
    private Connection tenant(UUID academy) throws Exception {
        Connection connection = DriverManager.getConnection(POSTGRES.getJdbcUrl(), "tenant_runtime", "synthetic-test-only");
        try (var set = connection.prepareStatement("select set_config('app.academy_id', ?, false)")) {
            set.setString(1, academy.toString()); set.execute();
        }
        return connection;
    }
    @Test void rowSecurityBlocksEvenNativePrimaryKeyLookupsAndCrossAcademyWrites() throws Exception {
        UUID first = UUID.randomUUID(), second = UUID.randomUUID(), record = UUID.randomUUID();
        try (Connection connection = tenant(first); var insert = connection.prepareStatement("insert into domain_outbox(id, academy_id, version, created_at, updated_at, event_type, payload, attempts, available_at) values (?, ?, 0, now(), now(), 'player.created', '{}', 0, now())")) {
            insert.setObject(1, record); insert.setObject(2, first); assertThat(insert.executeUpdate()).isOne();
        }
        try (Connection connection = tenant(second); var query = connection.prepareStatement("select count(*) from domain_outbox where id = ?")) {
            query.setObject(1, record);
            try (var result = query.executeQuery()) { result.next(); assertThat(result.getInt(1)).isZero(); }
            try (var update = connection.prepareStatement("update domain_outbox set payload = '{\"changed\":true}' where id = ?")) {
                update.setObject(1, record); assertThat(update.executeUpdate()).isZero();
            }
            try (var insert = connection.prepareStatement("insert into domain_outbox(id, academy_id, version, created_at, updated_at, event_type, payload, attempts, available_at) values (?, ?, 0, now(), now(), 'player.created', '{}', 0, now())")) {
                insert.setObject(1, UUID.randomUUID()); insert.setObject(2, first);
                assertThatThrownBy(insert::executeUpdate).isInstanceOf(SQLException.class).extracting("SQLState").isEqualTo("42501");
            }
        }
        try (Connection connection = tenant(first); var query = connection.prepareStatement("select count(*) from domain_outbox where id = ?")) {
            query.setObject(1, record);
            try (var result = query.executeQuery()) { result.next(); assertThat(result.getInt(1)).isOne(); }
        }
    }
}

package com.smartfootball.player;

import com.smartfootball.common.api.NotFoundException;
import com.smartfootball.common.security.AccessControl;
import com.smartfootball.common.tenant.TenantContext;
import com.sun.net.httpserver.HttpServer;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.support.TransactionTemplate;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.*;
import static org.assertj.core.api.Assertions.*;

class PlayerTeamClientTest {
    private HikariDataSource source;
    private JdbcTemplate jdbc;
    private final UUID academy = UUID.randomUUID();
    private final UUID team = UUID.randomUUID();

    @BeforeEach void database() {
        source = new HikariDataSource();
        source.setJdbcUrl("jdbc:h2:mem:player-team-client-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        source.setUsername("sa"); source.setPassword("");
        source.setMaximumPoolSize(1); source.setMinimumIdle(0); source.setConnectionTimeout(250);
        jdbc = new JdbcTemplate(source);
        jdbc.execute("create table teams(id uuid primary key, academy_id uuid not null)");
        jdbc.update("insert into teams(id, academy_id) values (?, ?)", team, academy);
    }
    @AfterEach void close() { SecurityContextHolder.clearContext(); source.close(); }
    private void actor(String role, List<UUID> teams) {
        Jwt token = Jwt.withTokenValue("synthetic-team-token").header("alg", "RS256").subject("synthetic-account")
                .claim("academy_id", academy.toString()).claim("team_ids", teams.stream().map(UUID::toString).toList()).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token,
                List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }
    private PlayerTeamClient embedded() { return new PlayerTeamClient("http://127.0.0.1:1", true, jdbc, new AccessControl()); }

    @Test void embeddedLookupReusesTheOnlyConnectionHeldByTheCallingTransaction() {
        actor("ADMIN", List.of());
        var transaction = new TransactionTemplate(new DataSourceTransactionManager(source));
        var client = embedded();
        TenantContext.runAs(academy, () -> transaction.executeWithoutResult(status -> {
            assertThat(source.getHikariPoolMXBean().getActiveConnections()).isOne();
            client.requireTeam(team);
            assertThat(source.getHikariPoolMXBean().getActiveConnections()).isOne();
        }));
    }
    @Test void sameIdentifierInAnotherAcademyAndUnknownIdentifiersAreNotFound() {
        actor("ADMIN", List.of());
        var client = embedded();
        TenantContext.runAs(UUID.randomUUID(), () -> assertThatThrownBy(() -> client.requireTeam(team)).isInstanceOf(NotFoundException.class));
        TenantContext.runAs(academy, () -> assertThatThrownBy(() -> client.requireTeam(UUID.randomUUID())).isInstanceOf(NotFoundException.class));
    }
    @Test void embeddedLookupPreservesAssignedTeamPermissionsAndRequiresAnAcademy() {
        var client = embedded();
        actor("COACH", List.of());
        TenantContext.runAs(academy, () -> assertThatThrownBy(() -> client.requireTeam(team)).isInstanceOf(AccessDeniedException.class));
        actor("COACH", List.of(team));
        TenantContext.runAs(academy, () -> client.requireTeam(team));
        assertThatThrownBy(() -> client.requireTeam(team)).isInstanceOf(IllegalStateException.class);
        SecurityContextHolder.clearContext();
        TenantContext.runAs(academy, () -> assertThatThrownBy(() -> client.requireTeam(team)).isInstanceOf(AccessDeniedException.class));
    }
    @Test void standaloneLookupStillUsesBearerAuthenticatedAcademyApiAndPreservesErrors() throws Exception {
        AtomicInteger responseStatus = new AtomicInteger(200);
        AtomicReference<String> authorization = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/teams/" + team, exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] body = ("{\"id\":\"" + team + "\"}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(responseStatus.get(), body.length);
            try (var output = exchange.getResponseBody()) { output.write(body); }
        });
        server.start();
        try {
            actor("ADMIN", List.of());
            var client = new PlayerTeamClient("http://127.0.0.1:" + server.getAddress().getPort(), false, jdbc, new AccessControl());
            // No tenant context: the independent service owns tenant validation for this mode.
            client.requireTeam(team);
            assertThat(authorization.get()).isEqualTo("Bearer synthetic-team-token");
            responseStatus.set(404);
            assertThatThrownBy(() -> client.requireTeam(team)).isInstanceOf(NotFoundException.class);
            responseStatus.set(403);
            assertThatThrownBy(() -> client.requireTeam(team)).isInstanceOf(AccessDeniedException.class);
        } finally { server.stop(0); }
    }
}

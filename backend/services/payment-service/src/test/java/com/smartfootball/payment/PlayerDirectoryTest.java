package com.smartfootball.payment;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class PlayerDirectoryTest {
    private final UUID player = UUID.fromString("e739d3d9-5be2-4665-8880-e20ef3ad622a");
    private final UUID team = UUID.fromString("533c5233-37d2-49af-ac6b-2d3976ba8d44");
    private MockRestServiceServer server;
    private PlayerDirectory directory;
    private final Jwt jwt = Jwt.withTokenValue("verified-token").header("alg", "RS256").subject("staff").build();

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://players.example");
        server = MockRestServiceServer.bindTo(builder).build();
        directory = new PlayerDirectory(builder.build());
    }

    @Test
    void verifiesIdentityAndTeamWhileForwardingOriginalBearer() {
        server.expect(requestTo("http://players.example/api/v1/players/" + player))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer verified-token"))
                .andRespond(withSuccess(body(player, team, "false"), MediaType.APPLICATION_JSON));
        directory.requirePlayer(player, team, jwt);
        server.verify();
    }

    @ParameterizedTest
    @CsvSource({"404,400", "401,403", "403,403", "302,503", "500,503", "204,503"})
    void rejectsDownstreamFailuresRedirectsAndEmptyResponses(int responseStatus, int expectedStatus) {
        server.expect(requestTo("http://players.example/api/v1/players/" + player))
                .andRespond(withStatus(HttpStatus.valueOf(responseStatus)));
        assertStatus(expectedStatus);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "[]", "not-json",
            "{\"id\":\"not-a-uuid\",\"teamId\":\"wrong\",\"archived\":false}",
            "{\"id\":\"e739d3d9-5be2-4665-8880-e20ef3ad622a\",\"teamId\":\"533c5233-37d2-49af-ac6b-2d3976ba8d44\"}"})
    void malformedOrIncompleteIdentityResponseFailsClosed(String response) {
        server.expect(requestTo("http://players.example/api/v1/players/" + player))
                .andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
        assertStatus(503);
    }

    @Test
    void rejectsMismatchedReturnedPlayerIdentity() {
        server.expect(requestTo("http://players.example/api/v1/players/" + player))
                .andRespond(withSuccess(body(UUID.randomUUID(), team, "false"), MediaType.APPLICATION_JSON));
        assertStatus(503);
    }

    @Test
    void playerCannotBeAttachedToTheWrongTeam() {
        server.expect(requestTo("http://players.example/api/v1/players/" + player))
                .andRespond(withSuccess(body(player, UUID.randomUUID(), "false"), MediaType.APPLICATION_JSON));
        assertStatus(400);
    }

    @Test
    void archivedPlayerCannotReceiveNewRecords() {
        server.expect(requestTo("http://players.example/api/v1/players/" + player))
                .andRespond(withSuccess(body(player, team, "true"), MediaType.APPLICATION_JSON));
        assertStatus(409);
    }

    private String body(UUID playerId, UUID teamId, String archived) {
        return "{\"id\":\"" + playerId + "\",\"teamId\":\"" + teamId + "\",\"archived\":" + archived + "}";
    }

    private void assertStatus(int expected) {
        assertThatThrownBy(() -> directory.requirePlayer(player, team, jwt))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(expected));
    }
}

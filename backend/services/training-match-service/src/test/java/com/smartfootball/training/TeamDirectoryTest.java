package com.smartfootball.training;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class TeamDirectoryTest {
    private MockRestServiceServer server;
    private TeamDirectory directory;
    private final UUID team = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        RestClient.Builder mockedBuilder = RestClient.builder().baseUrl("http://academy.example");
        server = MockRestServiceServer.bindTo(mockedBuilder).build();
        directory = new TeamDirectory(mockedBuilder.build());
    }

    @Test
    void forwardsCallerBearerTokenForTeamValidation() {
        server.expect(requestTo("http://academy.example/api/v1/teams/" + team))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer test-token"))
                .andRespond(withStatus(HttpStatus.OK).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"id\":\"" + team + "\",\"archived\":false}"));

        directory.requireExists(team, ScheduleServiceTest.jwt("COACH", team));
        server.verify();
    }

    @Test
    void archivedTeamCannotReceiveNewSchedules() {
        server.expect(requestTo("http://academy.example/api/v1/teams/" + team))
                .andRespond(withStatus(HttpStatus.OK).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"id\":\"" + team + "\",\"archived\":true}"));
        assertThatThrownBy(() -> directory.requireActiveExists(team, ScheduleServiceTest.jwt("ADMIN")))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
    }

    @ParameterizedTest
    @ValueSource(ints = {301, 302, 307, 308})
    void redirectsDoNotProveAValidReference(int status) {
        server.expect(requestTo("http://academy.example/api/v1/teams/" + team))
                .andRespond(withStatus(HttpStatus.valueOf(status)));
        assertThatThrownBy(() -> directory.requireActiveExists(team, ScheduleServiceTest.jwt("ADMIN")))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("503");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{}", "invalid", "[]", "{\"id\":null,\"archived\":false}",
            "{\"id\":\"00000000-0000-0000-0000-000000000001\",\"archived\":false}"})
    void emptyMalformedOrMismatchedBodiesFailClosed(String body) {
        server.expect(requestTo("http://academy.example/api/v1/teams/" + team))
                .andRespond(withStatus(HttpStatus.OK).contentType(MediaType.APPLICATION_JSON).body(body));
        assertThatThrownBy(() -> directory.requireActiveExists(team, ScheduleServiceTest.jwt("ADMIN")))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("503");
    }

    @Test
    void absentArchiveFlagFailsClosed() {
        server.expect(requestTo("http://academy.example/api/v1/teams/" + team))
                .andRespond(withStatus(HttpStatus.OK).contentType(MediaType.APPLICATION_JSON).body("{\"id\":\"" + team + "\"}"));
        assertThatThrownBy(() -> directory.requireActiveExists(team, ScheduleServiceTest.jwt("ADMIN")))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("503");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"false\"", "0", "null", "{}", "[]"})
    void archiveFlagCannotBeCoercedFromOtherJsonTypes(String archiveValue) {
        server.expect(requestTo("http://academy.example/api/v1/teams/" + team))
                .andRespond(withStatus(HttpStatus.OK).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"id\":\"" + team + "\",\"archived\":" + archiveValue + "}"));
        assertThatThrownBy(() -> directory.requireActiveExists(team, ScheduleServiceTest.jwt("ADMIN")))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("503");
    }

    @Test
    void missingTeamIsAnInvalidRequest() {
        server.expect(requestTo("http://academy.example/api/v1/teams/" + team)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> directory.requireExists(team, ScheduleServiceTest.jwt("ADMIN")))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("400");
    }

    @Test
    void dependencyFailureDoesNotLeakInternalResponse() {
        server.expect(requestTo("http://academy.example/api/v1/teams/" + team)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        assertThatThrownBy(() -> directory.requireExists(team, ScheduleServiceTest.jwt("ADMIN")))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("503");
    }

    @Test
    void rejectedTeamAccessIsForbidden() {
        server.expect(requestTo("http://academy.example/api/v1/teams/" + team)).andRespond(withStatus(HttpStatus.FORBIDDEN));
        assertThatThrownBy(() -> directory.requireExists(team, ScheduleServiceTest.jwt("COACH", team)))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
    }
}

package com.smartfootball.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PaymentController.class)
@Import(PaymentService.class)
class PaymentHttpTest {
    private static final UUID PLAYER = UUID.fromString("e739d3d9-5be2-4665-8880-e20ef3ad622a");
    private static final UUID TEAM = UUID.fromString("533c5233-37d2-49af-ac6b-2d3976ba8d44");
    @Autowired MockMvc http;
    @Autowired ObjectMapper json;
    @MockitoBean PaymentRepository repository;
    @MockitoBean PlayerDirectory directory;
    @MockitoBean JwtDecoder decoder;

    @Test
    void anonymousRequestsAreRejected() throws Exception {
        http.perform(get("/api/v1/payments").param("playerId", PLAYER.toString()).param("teamId", TEAM.toString()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(repository, directory);
    }

    @Test
    void adminCreatesPendingMadRecordAndCanManuallyMarkItPaid() throws Exception {
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
        http.perform(post("/api/v1/payments").with(actor("ADMIN", null))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(request("250"))))
                .andExpect(status().isCreated()).andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("PENDING")).andExpect(jsonPath("$.currency").value("MAD"))
                .andExpect(jsonPath("$.amount").value(250));
        verify(directory).requirePlayer(eq(PLAYER), eq(TEAM), any());
        Payment payment = new Payment(request("250"));
        when(repository.findById(payment.id)).thenReturn(Optional.of(payment));
        http.perform(patch("/api/v1/payments/" + payment.id + "/status").with(actor("ADMIN", null))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PAID\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAID"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"COACH", "PARENT", "PLAYER"})
    void nonAdministratorsCannotCreateOrChangePaymentRecords(String role) throws Exception {
        http.perform(post("/api/v1/payments").with(actor(role, PLAYER))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(request("250.00"))))
                .andExpect(status().isForbidden());
        http.perform(patch("/api/v1/payments/" + UUID.randomUUID() + "/status").with(actor(role, PLAYER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PAID\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(repository, directory);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PLAYER", "PARENT"})
    void familyCanReadOwnPaymentsButNeverAnotherPlayersRecords(String role) throws Exception {
        Payment payment = new Payment(request("250.00"));
        when(repository.findById(payment.id)).thenReturn(Optional.of(payment));
        when(repository.findByPlayerIdAndTeamId(eq(PLAYER), eq(TEAM), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(payment), PageRequest.of(0, 20), 1));
        http.perform(get("/api/v1/payments/" + payment.id).with(actor(role, PLAYER))).andExpect(status().isOk());
        http.perform(get("/api/v1/payments").with(actor(role, PLAYER))
                        .param("playerId", PLAYER.toString()).param("teamId", TEAM.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].currency").value("MAD"));
        http.perform(get("/api/v1/payments/" + payment.id).with(actor(role, UUID.randomUUID())))
                .andExpect(status().isForbidden());
    }

    @Test
    void coachCannotReadPaymentsEvenWithAPlayerClaim() throws Exception {
        http.perform(get("/api/v1/payments").with(actor("COACH", PLAYER))
                        .param("playerId", PLAYER.toString()).param("teamId", TEAM.toString()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1.001", "100000000.00"})
    void invalidAmountIsRejectedBeforeWriting(String amount) throws Exception {
        http.perform(post("/api/v1/payments").with(actor("ADMIN", null))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(request(amount))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.amount").exists());
        verifyNoInteractions(repository, directory);
    }

    @Test
    void unknownAndMissingStatusAreRejected() throws Exception {
        String path = "/api/v1/payments/" + UUID.randomUUID() + "/status";
        http.perform(patch(path).with(actor("ADMIN", null)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"REFUNDED\"}")).andExpect(status().isBadRequest());
        http.perform(patch(path).with(actor("ADMIN", null)).contentType(MediaType.APPLICATION_JSON)
                        .content("{}")).andExpect(status().isBadRequest());
        verifyNoInteractions(repository);
    }

    @Test
    void excessivePageOffsetIsAClientError() throws Exception {
        http.perform(get("/api/v1/payments").with(actor("ADMIN", null))
                        .param("playerId", PLAYER.toString()).param("teamId", TEAM.toString())
                        .param("page", "2147483647").param("size", "100"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(repository);
    }

    private CreatePayment request(String amount) {
        return new CreatePayment(PLAYER, TEAM, new BigDecimal(amount), LocalDate.of(2026, 11, 30));
    }

    private JwtRequestPostProcessor actor(String role, UUID player) {
        return jwt().jwt(token -> token.subject("actor").claim("realm_access", Map.of("roles", List.of(role)))
                .claim("player_ids", player == null ? List.of() : List.of(player.toString())));
    }
}

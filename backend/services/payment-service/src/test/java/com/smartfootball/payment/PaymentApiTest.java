package com.smartfootball.payment;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.smartfootball.common.tenant.TenantContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(classes = PaymentApplication.class) @AutoConfigureMockMvc @ActiveProfiles("test")
class PaymentApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired ReminderBatch reminders;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean PaymentPlayerClient players;
    @MockitoSpyBean YouCanPayClient provider;
    UUID academy, player;
    @BeforeEach void setup() { academy = UUID.randomUUID(); player = UUID.randomUUID(); }
    RequestPostProcessor as(String role) { return as(role, List.of()); }
    RequestPostProcessor as(String role, List<UUID> family) {
        return jwt().jwt(j -> j.subject("test-" + role).claim("academy_id", academy.toString()).claim("player_ids", family.stream().map(UUID::toString).toList()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
    String invoice(String reference, String due) { return "{\"playerId\":\"" + player + "\",\"clientReference\":\"" + reference + "\",\"planLabel\":\"Cotisation\",\"amount\":500.00,\"dueDate\":\"" + due + "\",\"recipientEmail\":\"parent@example.test\"}"; }
    JsonNode create(String reference, String due) throws Exception {
        return mapper.readTree(mvc.perform(post("/api/v1/payments").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON).content(invoice(reference, due)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }
    JsonNode create() throws Exception { return create(UUID.randomUUID().toString(), LocalDate.now().toString()); }
    @Test void settlesCashIdempotentlyAndProducesAPdfReceipt() throws Exception {
        String id = create().path("id").asString(""); String settle = "/api/v1/payments/" + id + "/settle";
        String body = "{\"mode\":\"CASH\",\"reference\":\"cash-receipt-1\",\"version\":0}";
        mvc.perform(post(settle).with(as("ADMIN")).header("Idempotency-Key", "cash-1").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAID")).andExpect(jsonPath("$.amount").value(500.0));
        mvc.perform(post(settle).with(as("ADMIN")).header("Idempotency-Key", "cash-1").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
        mvc.perform(post(settle).with(as("ADMIN")).header("Idempotency-Key", "cash-1").contentType(MediaType.APPLICATION_JSON).content(body.replace("cash-receipt-1", "different"))).andExpect(status().isConflict());
        byte[] receipt = mvc.perform(get("/api/v1/payments/" + id + "/receipt").with(as("PARENT", List.of(player)))).andExpect(status().isOk()).andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(receipt, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        assertThat(jdbc.queryForObject("select count(*) from domain_outbox where academy_id = ? and event_type = 'payment.received'", Integer.class, academy)).isEqualTo(1);
    }
    @Test void pagesAndExportsInvoicesSharingADueDateWithoutLossOrRepetition() throws Exception {
        var created = new java.util.HashSet<String>();
        for (int i = 0; i < 6; i++) created.add(create("same-day-" + i, "2026-09-01").path("id").asString(""));
        var listed = new java.util.ArrayList<String>();
        for (int page = 0; page < 3; page++)
            mapper.readTree(mvc.perform(get("/api/v1/payments?size=2&page=" + page).with(as("ADMIN"))).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString()).path("content").forEach(p -> listed.add(p.path("id").asString("")));
        assertThat(listed).isSorted().containsExactlyInAnyOrderElementsOf(created);
        byte[] sheet = mvc.perform(get("/api/v1/payments/export").with(as("ADMIN"))).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (var book = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(sheet))) {
            var exported = new java.util.ArrayList<String>();
            book.getSheetAt(0).forEach(row -> { if (row.getCell(0) != null && created.contains(row.getCell(0).toString())) exported.add(row.getCell(0).toString()); });
            assertThat(exported).containsExactlyElementsOf(listed);
        }
    }
    @Test void limitsPaymentVisibilityToAdministratorsAndTheCorrectFamily() throws Exception {
        String id = create().path("id").asString("");
        for (String role : List.of("COACH", "MEDICAL", "TECHNICAL_DIRECTOR", "PLAYER", "PARENT"))
            mvc.perform(get("/api/v1/payments/" + id).with(as(role))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/payments/" + id).with(as("PARENT", List.of(player)))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/payments").with(as("PARENT", List.of(player)))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/payments").param("playerId", player.toString()).with(as("PARENT", List.of(player)))).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        academy = UUID.randomUUID();
        mvc.perform(get("/api/v1/payments/" + id).with(as("ADMIN"))).andExpect(status().isNotFound());
    }
    @Test void generatesMonthlySchedulesAndAccurateMadSummaries() throws Exception {
        String plan = "{\"playerId\":\"" + player + "\",\"clientReference\":\"annual-plan\",\"planLabel\":\"Training\",\"installmentAmount\":100,\"firstDueDate\":\"2026-01-31\",\"frequency\":\"MONTHLY\",\"installments\":3}";
        mvc.perform(post("/api/v1/payment-plans").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON).content(plan))
                .andExpect(status().isCreated()).andExpect(jsonPath("$[1].dueDate").value("2026-02-28")).andExpect(jsonPath("$[2].dueDate").value("2026-03-31"));
        verify(players, times(1)).requirePlayer(player);
        mvc.perform(get("/api/v1/payments/summary").with(as("ADMIN"))).andExpect(status().isOk()).andExpect(jsonPath("$.currency").value("MAD"))
                .andExpect(jsonPath("$.collected").value(0)).andExpect(jsonPath("$.overdue").value(300));
        mvc.perform(post("/api/v1/payment-plans").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON).content(plan)).andExpect(status().isConflict());
    }
    @Test void rejectsMissingOrForeignAcademyPlayerBeforeCreatingAnInvoice() throws Exception {
        doThrow(new com.smartfootball.common.api.NotFoundException("Player not found in this academy")).when(players).requirePlayer(player);
        mvc.perform(post("/api/v1/payments").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                .content(invoice("missing-player", LocalDate.now().toString()))).andExpect(status().isNotFound());
        academy = UUID.randomUUID();
        mvc.perform(post("/api/v1/payments").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                .content(invoice("foreign-player", LocalDate.now().toString()))).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("select count(*) from payments where player_id = ?", Integer.class, player)).isZero();
    }
    @Test void rejectsInaccessiblePlayerBeforeCreatingAnInstallmentPlan() throws Exception {
        doThrow(new org.springframework.security.access.AccessDeniedException("Player access denied")).when(players).requirePlayer(player);
        String plan = "{\"playerId\":\"" + player + "\",\"clientReference\":\"denied-plan\",\"planLabel\":\"Training\",\"installmentAmount\":100,\"firstDueDate\":\"2026-01-31\",\"frequency\":\"MONTHLY\",\"installments\":24}";
        mvc.perform(post("/api/v1/payment-plans").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON).content(plan)).andExpect(status().isForbidden());
        verify(players, times(1)).requirePlayer(player);
        assertThat(jdbc.queryForObject("select count(*) from payments where academy_id = ?", Integer.class, academy)).isZero();
    }
    @Test void playerVerificationOutageLeavesNoInvoiceOrInstallments() throws Exception {
        doThrow(new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "Player verification unavailable"))
                .when(players).requirePlayer(player);
        mvc.perform(post("/api/v1/payments").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                .content(invoice("unavailable-player", LocalDate.now().toString()))).andExpect(status().isServiceUnavailable());
        assertThat(jdbc.queryForObject("select count(*) from payments where academy_id = ?", Integer.class, academy)).isZero();
    }
    @Test void parentCannotUseInvoiceCreationToProbePlayerReferences() throws Exception {
        mvc.perform(post("/api/v1/payments").with(as("PARENT", List.of(player))).contentType(MediaType.APPLICATION_JSON)
                .content(invoice("parent-create", LocalDate.now().toString()))).andExpect(status().isForbidden());
        verifyNoInteractions(players);
    }
    @Test void remindersUseTheTransactionalOutboxAndRunAtMostOncePerDay() throws Exception {
        create("overdue", LocalDate.now().minusDays(2).toString());
        assertThat(TenantContext.withTenant(academy, reminders::publish)).isEqualTo(1);
        assertThat(TenantContext.withTenant(academy, reminders::publish)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from domain_outbox where academy_id = ? and event_type = 'payment.overdue'", Integer.class, academy)).isEqualTo(1);
    }
    @Test void doesNotIssueReceiptsForUnpaidOrCancelledInvoices() throws Exception {
        String id = create().path("id").asString("");
        mvc.perform(get("/api/v1/payments/" + id + "/receipt").with(as("ADMIN"))).andExpect(status().isConflict());
        mvc.perform(delete("/api/v1/payments/" + id).with(as("ADMIN"))).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/payments/" + id).with(as("ADMIN"))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
    }
    @Test void verifiesSignedCardCallbacksAgainstTheProviderBeforeSettlement() throws Exception {
        UUID id = UUID.fromString(create().path("id").asString("")); UUID transaction = UUID.randomUUID();
        doReturn(new YouCanPayClient.Token(transaction.toString(), "token_verified", "pub_test_key", false)).when(provider).tokenize(any());
        mvc.perform(post("/api/v1/payments/" + id + "/checkout").with(as("PARENT", List.of(player))).header("Idempotency-Key", "card-1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").value("token_verified"));
        JsonNode verified = mapper.valueToTree(Map.of("id", transaction, "order_id", id, "is_live_mode", true, "status", "paid", "amount", Map.of("amount", "500.00", "currency", "MAD")));
        doReturn(verified).when(provider).transaction(transaction);
        byte[] body = webhookBody(id, transaction, "provider-event-1");
        for (int i = 0; i < 2; i++) mvc.perform(post("/api/v1/payment-webhooks/youcanpay/" + academy).header("X-YOUCANPAY-SIGNATURE", sign(body)).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/payments/" + id).with(as("ADMIN"))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAID")).andExpect(jsonPath("$.mode").value("YOUCANPAY"));
        verify(provider, times(1)).transaction(transaction);
    }
    @Test void rejectsForgedSignaturesAndProviderAmountMismatches() throws Exception {
        UUID id = UUID.fromString(create().path("id").asString("")); UUID transaction = UUID.randomUUID();
        byte[] body = webhookBody(id, transaction, "provider-event-invalid");
        mvc.perform(post("/api/v1/payment-webhooks/youcanpay/" + academy).header("X-YOUCANPAY-SIGNATURE", "0".repeat(64)).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        doReturn(new YouCanPayClient.Token(transaction.toString(), "token_mismatch", "pub_test_key", false)).when(provider).tokenize(any());
        mvc.perform(post("/api/v1/payments/" + id + "/checkout").with(as("PARENT", List.of(player))).header("Idempotency-Key", "mismatch")).andExpect(status().isOk());
        doReturn(mapper.valueToTree(Map.of("id", transaction, "order_id", id, "is_live_mode", true, "status", "paid", "amount", Map.of("amount", "0.01", "currency", "MAD")))).when(provider).transaction(transaction);
        mvc.perform(post("/api/v1/payment-webhooks/youcanpay/" + academy).header("X-YOUCANPAY-SIGNATURE", sign(body)).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/payments/" + id).with(as("ADMIN"))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"));
        mvc.perform(delete("/api/v1/payments/" + id).with(as("ADMIN"))).andExpect(status().isConflict());
    }
    byte[] webhookBody(UUID id, UUID transaction, String event) throws Exception {
        return mapper.writeValueAsBytes(Map.of("id", event, "event_name", "transaction.paid", "sandbox", false,
                "payload", Map.of("metadata", Map.of("academy_id", academy), "transaction", Map.of("id", transaction, "order_id", id))));
    }
    String sign(byte[] body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec("pri_test_key".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(body));
    }
}

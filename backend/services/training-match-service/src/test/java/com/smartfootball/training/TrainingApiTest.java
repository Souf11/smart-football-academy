package com.smartfootball.training;

import tools.jackson.databind.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:training;MODE=PostgreSQL;DB_CLOSE_DELAY=-1","spring.datasource.username=sa","spring.datasource.password=","spring.jpa.hibernate.ddl-auto=validate","sfa.security.require-staff-mfa=false","sfa.messaging.dispatch-enabled=false","spring.rabbitmq.listener.simple.auto-startup=false"})
@AutoConfigureMockMvc
class TrainingApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean TrainingDirectoryClient directory;
    private final UUID tenant=UUID.randomUUID();
    private final UUID team=UUID.randomUUID();
    private RequestPostProcessor user(String role,UUID academy,UUID teamId) {
        return jwt().jwt(j->j.subject("account-"+role).claim("academy_id",academy.toString()).claim("team_ids",List.of(teamId.toString())))
                .authorities(new SimpleGrantedAuthority("ROLE_"+role));
    }
    private RequestPostProcessor coach() { return user("COACH",tenant,team); }
    private JsonNode createSession() throws Exception {
        return createSession("2026-11-20T15:00:00Z","2026-11-20T16:30:00Z");
    }
    private JsonNode createSession(String startsAt,String endsAt) throws Exception {
        return json.readTree(mvc.perform(post("/api/v1/trainings").with(coach()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("teamId",team,"title","Passing","location","Pitch A","startsAt",startsAt,"endsAt",endsAt))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }
    @Test void recordsFourStateAttendanceWithOfflineReplayAndConflictDetection() throws Exception {
        String id=createSession().get("id").asString(""); UUID player=UUID.randomUUID(); UUID operation=UUID.randomUUID();
        String endpoint="/api/v1/trainings/"+id+"/attendance/"+player;
        String first=json.writeValueAsString(Map.of("operationId",operation,"expectedVersion",0,"status","PRESENT"));
        mvc.perform(put(endpoint).with(coach()).contentType(MediaType.APPLICATION_JSON).content(first)).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0));
        mvc.perform(put(endpoint).with(coach()).contentType(MediaType.APPLICATION_JSON).content(first)).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0));
        mvc.perform(put(endpoint).with(coach()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("operationId",UUID.randomUUID(),"expectedVersion",0,"status","LATE"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1)).andExpect(jsonPath("$.status").value("LATE"));
        mvc.perform(put(endpoint).with(coach()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("operationId",UUID.randomUUID(),"expectedVersion",0,"status","ABSENT"))))
                .andExpect(status().isConflict());
        mvc.perform(put(endpoint).with(coach()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("operationId",operation,"expectedVersion",0,"status","INJURED"))))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/v1/trainings/"+id+"/attendance").with(coach())).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
    }
    @Test void enforcesTeamScopeAndReadOnlyAdministration() throws Exception {
        String id=createSession().get("id").asString("");
        mvc.perform(get("/api/v1/trainings/"+id).with(user("COACH",tenant,UUID.randomUUID()))).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/trainings/"+id+"/status/COMPLETED").with(user("ADMIN",tenant,team))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/trainings/"+id).with(user("ADMIN",tenant,team))).andExpect(status().isOk());
        mvc.perform(post("/api/v1/trainings/"+id+"/status/COMPLETED").with(user("TECHNICAL_DIRECTOR",tenant,UUID.randomUUID()))).andExpect(status().isOk());
        mvc.perform(post("/api/v1/trainings/"+id+"/status/CANCELLED").with(coach())).andExpect(status().isConflict());
    }
    @Test void refusesOverlappingOrInvalidSessionsAndBoundsPagination() throws Exception {
        createSession();
        String request=json.writeValueAsString(Map.of("teamId",team,"title","Duplicate","location","Pitch A","startsAt","2026-11-20T15:30:00Z","endsAt","2026-11-20T16:30:00Z"));
        mvc.perform(post("/api/v1/trainings").with(coach()).contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isConflict());
        mvc.perform(post("/api/v1/trainings").with(coach()).contentType(MediaType.APPLICATION_JSON).content(request.replace("2026-11-20T16:30:00Z","2026-11-20T14:30:00Z"))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/trainings").with(coach()).param("teamId",team.toString()).param("from","2026-11-01T00:00:00Z").param("until","2026-12-01T00:00:00Z").param("size","1000")).andExpect(status().isBadRequest());
    }
    @Test void matchWorkflowProtectsPublishedRosterAndChecksLineupsAndScorers() throws Exception {
        UUID player=UUID.randomUUID();
        String response=mvc.perform(post("/api/v1/matches").with(coach()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("teamId",team,"competition","League","homeTeam","Academy","awayTeam","Atlas","venue","Pitch A","home",true,"startsAt","2026-11-21T14:00:00Z","endsAt","2026-11-21T15:30:00Z"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String endpoint="/api/v1/matches/"+json.readTree(response).get("id").asString("");
        mvc.perform(post(endpoint+"/convocations/publish").with(coach())).andExpect(status().isConflict());
        mvc.perform(put(endpoint+"/convocations").with(coach()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("playerIds",List.of(player))))).andExpect(status().isOk());
        mvc.perform(post(endpoint+"/convocations/publish").with(coach())).andExpect(status().isOk());
        mvc.perform(put(endpoint+"/convocations").with(coach()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("playerIds",List.of(player))))).andExpect(status().isConflict());
        var parent=jwt().jwt(j->j.subject("parent").claim("academy_id",tenant.toString()).claim("team_ids",List.of(team.toString())).claim("player_ids",List.of(player.toString())))
                .authorities(new SimpleGrantedAuthority("ROLE_PARENT"));
        mvc.perform(put(endpoint+"/convocations/"+player+"/response").with(parent).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CONFIRMED\"}")).andExpect(status().isOk());
        mvc.perform(put(endpoint+"/formation").with(coach()).contentType(MediaType.APPLICATION_JSON).content("{\"formation\":\"4-3-3\"}")).andExpect(status().isOk());
        mvc.perform(put(endpoint+"/lineup").with(coach()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(List.of(Map.of("playerId",player,"jerseyNumber",9,"x",50,"y",20,"captain",true,"goalkeeper",false)))))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].jerseyNumber").value(9));
        mvc.perform(put(endpoint+"/performances").with(coach()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(List.of(Map.of("playerId",player,"goals",2,"minutesPlayed",120)))))
                .andExpect(status().isBadRequest());
        mvc.perform(put(endpoint+"/result").with(coach()).contentType(MediaType.APPLICATION_JSON).content("{\"scoreHome\":2,\"scoreAway\":1}")).andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("win"));
        mvc.perform(put(endpoint+"/performances").with(coach()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(List.of(Map.of("playerId",player,"goals",3,"minutesPlayed",90)))))
                .andExpect(status().isBadRequest());
        mvc.perform(post(endpoint+"/cancel").with(coach())).andExpect(status().isConflict());
    }
    @Test void isolatesAcademiesForIdentifierReads() throws Exception {
        String id=createSession().get("id").asString("");
        mvc.perform(get("/api/v1/trainings/"+id).with(user("ADMIN",UUID.randomUUID(),team))).andExpect(status().isNotFound());
    }
    @Test void anonymousRequestsAreRejected() throws Exception { mvc.perform(get("/api/v1/trainings")).andExpect(status().isUnauthorized()); }
    @Test void rejectsNonTeamAttendanceWithoutPersistingPartialRows() throws Exception {
        String id=createSession().get("id").asString(""); UUID player=UUID.randomUUID();
        org.mockito.Mockito.doThrow(new IllegalArgumentException("Player is not a team member")).when(directory).assertPlayers(team,List.of(player));
        mvc.perform(put("/api/v1/trainings/"+id+"/attendance/"+player).with(coach()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("operationId",UUID.randomUUID(),"expectedVersion",0,"status","PRESENT")))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/trainings/"+id+"/attendance").with(coach())).andExpect(jsonPath("$.length()").value(0));
    }
    @Test void reschedulesSessionsWithOptimisticConflictDetection() throws Exception {
        String id=createSession().get("id").asString("");
        String updated=json.writeValueAsString(Map.of("teamId",team,"title","New theme","location","Pitch B","startsAt","2026-11-20T16:00:00Z","endsAt","2026-11-20T17:30:00Z"));
        mvc.perform(put("/api/v1/trainings/"+id).param("version","0").with(coach()).contentType(MediaType.APPLICATION_JSON).content(updated)).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        mvc.perform(put("/api/v1/trainings/"+id).param("version","0").with(coach()).contentType(MediaType.APPLICATION_JSON).content(updated)).andExpect(status().isConflict());
    }
    @Test void exportsRealPdfAndXlsxAttendanceWithoutPrivateNotes() throws Exception {
        String id=createSession().get("id").asString(""); UUID player=UUID.randomUUID();
        mvc.perform(put("/api/v1/trainings/"+id+"/attendance/"+player).with(coach()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("operationId",UUID.randomUUID(),"expectedVersion",0,"status","LATE","note","Confidential medical details must stay private"))))
                .andExpect(status().isOk());
        byte[] xlsx=mvc.perform(get("/api/v1/trainings/"+id+"/attendance/export").param("format","xlsx").with(coach()))
                .andExpect(status().isOk()).andExpect(content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andExpect(header().string("Cache-Control","no-store")).andReturn().getResponse().getContentAsByteArray();
        try(var workbook=new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(xlsx))) {
            var row=workbook.getSheetAt(0).getRow(1);
            assertThat(row.getCell(0).getStringCellValue()).isEqualTo("Passing");
            assertThat(row.getCell(3).getStringCellValue()).isEqualTo(player.toString());
            assertThat(row.getCell(4).getStringCellValue()).isEqualTo("LATE");
            assertThat(row.getLastCellNum()).isEqualTo((short)6);
            assertThat(row.getCell(0).getCellType()).isEqualTo(org.apache.poi.ss.usermodel.CellType.STRING);
        }
        byte[] pdf=mvc.perform(get("/api/v1/trainings/"+id+"/attendance/export").param("format","pdf").with(user("ADMIN",tenant,team)))
                .andExpect(status().isOk()).andExpect(content().contentType("application/pdf")).andReturn().getResponse().getContentAsByteArray();
        try(var document=org.apache.pdfbox.Loader.loadPDF(pdf)) {
            String text=new org.apache.pdfbox.text.PDFTextStripper().getText(document);
            assertThat(text).contains(player.toString(),"LATE","Passing").doesNotContain("Confidential","medical details","account-COACH");
        }
    }
    @Test void exportsRequireStaffReadScopeAndValidFormat() throws Exception {
        String id=createSession().get("id").asString(""); String path="/api/v1/trainings/"+id+"/attendance/export";
        mvc.perform(get(path).with(user("COACH",tenant,UUID.randomUUID()))).andExpect(status().isForbidden());
        mvc.perform(get(path).with(user("PARENT",tenant,team))).andExpect(status().isForbidden());
        mvc.perform(get(path).with(user("ADMIN",UUID.randomUUID(),team))).andExpect(status().isNotFound());
        mvc.perform(get(path).param("format","csv").with(coach())).andExpect(status().isBadRequest());
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
    }
    @Test void summaryAggregatesRealMarksAndExcludesUnmarkedAndCancelledSessions() throws Exception {
        String complete=createSession().get("id").asString("");
        createSession("2026-11-21T15:00:00Z","2026-11-21T16:30:00Z");
        String cancelled=createSession("2026-11-22T15:00:00Z","2026-11-22T16:30:00Z").get("id").asString("");
        for(String mark:List.of("PRESENT","ABSENT","LATE","INJURED")) {
            mvc.perform(put("/api/v1/trainings/"+complete+"/attendance/"+UUID.randomUUID()).with(coach()).contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(Map.of("operationId",UUID.randomUUID(),"expectedVersion",0,"status",mark)))).andExpect(status().isOk());
        }
        mvc.perform(put("/api/v1/trainings/"+cancelled+"/attendance/"+UUID.randomUUID()).with(coach()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("operationId",UUID.randomUUID(),"expectedVersion",0,"status","PRESENT")))).andExpect(status().isOk());
        mvc.perform(post("/api/v1/trainings/"+complete+"/status/COMPLETED").with(coach())).andExpect(status().isOk());
        mvc.perform(post("/api/v1/trainings/"+cancelled+"/status/CANCELLED").with(coach())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/trainings/summary").param("teamId",team.toString()).with(coach())).andExpect(status().isOk())
                .andExpect(jsonPath("$.scheduledSessions").value(1)).andExpect(jsonPath("$.completedSessions").value(1)).andExpect(jsonPath("$.cancelledSessions").value(1))
                .andExpect(jsonPath("$.markedAttendanceCount").value(4)).andExpect(jsonPath("$.presentCount").value(1)).andExpect(jsonPath("$.absentCount").value(1))
                .andExpect(jsonPath("$.lateCount").value(1)).andExpect(jsonPath("$.injuredCount").value(1)).andExpect(jsonPath("$.attendanceRatePct").value(50.0));
        mvc.perform(get("/api/v1/trainings/summary").param("teamId",team.toString()).with(user("COACH",tenant,UUID.randomUUID()))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/trainings/summary").param("teamId",team.toString()).with(user("PLAYER",tenant,team))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/trainings/summary").param("teamId",team.toString()).with(user("ADMIN",UUID.randomUUID(),team)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.markedAttendanceCount").value(0)).andExpect(jsonPath("$.attendanceRatePct").doesNotExist());
    }
    @Test void libraryExerciseCannotBeRemovedThroughASession() throws Exception {
        String session=createSession().get("id").asString("");
        String exercise=json.readTree(mvc.perform(post("/api/v1/exercises").with(coach()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Rondo\",\"instructions\":\"Keep the ball\",\"durationMinutes\":10,\"sequence\":0}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asString("");
        mvc.perform(delete("/api/v1/trainings/"+session+"/drills/"+exercise).with(coach())).andExpect(status().isNotFound());
    }
    @Test void simultaneousRequestsCannotDoubleBookATeam() throws Exception {
        for(int round=0;round<10;round++) {
            UUID bookedTeam=UUID.randomUUID();
            var together=new java.util.concurrent.CyclicBarrier(4);
            org.mockito.Mockito.doAnswer(call->together.await(10,java.util.concurrent.TimeUnit.SECONDS)).when(directory).assertTeam(bookedTeam);
            String session=json.writeValueAsString(Map.of("teamId",bookedTeam,"title","Passing","location","Pitch A","startsAt","2026-11-20T15:00:00Z","endsAt","2026-11-20T16:30:00Z"));
            String match=json.writeValueAsString(Map.of("teamId",bookedTeam,"competition","League","homeTeam","A","awayTeam","B","venue","Pitch A","home",true,"startsAt","2026-11-20T15:00:00Z","endsAt","2026-11-20T16:30:00Z"));
            var pool=java.util.concurrent.Executors.newFixedThreadPool(4);
            try {
                List<java.util.concurrent.Future<Integer>> results=new ArrayList<>();
                for(int i=0;i<4;i++) {
                    boolean training=i%2==0;
                    results.add(pool.submit(()->mvc.perform(post(training ? "/api/v1/trainings" : "/api/v1/matches").with(user("COACH",tenant,bookedTeam))
                            .contentType(MediaType.APPLICATION_JSON).content(training ? session : match)).andReturn().getResponse().getStatus()));
                }
                List<Integer> statuses=new ArrayList<>();
                for(var result:results) statuses.add(result.get(20,java.util.concurrent.TimeUnit.SECONDS));
                assertThat(statuses).containsExactlyInAnyOrder(201,409,409,409);
            } finally { pool.shutdownNow(); }
        }
    }
}

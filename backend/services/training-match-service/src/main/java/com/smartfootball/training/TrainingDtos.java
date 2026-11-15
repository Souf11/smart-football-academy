package com.smartfootball.training;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;

final class TrainingDtos {
    private TrainingDtos() {}
    record SessionRequest(@NotNull UUID teamId, UUID facilityId, @NotBlank @Size(max=160) String title,
                          @NotBlank @Size(max=200) String location, @NotNull Instant startsAt, @NotNull Instant endsAt) {}
    record SessionView(UUID id, long version, UUID teamId, UUID facilityId, String title, String location,
                       Instant startsAt, Instant endsAt, SessionStatus status, Instant createdAt) {
        static SessionView of(TrainingSession s) { return new SessionView(s.getId(),s.getVersion(),s.teamId,s.facilityId,s.title,s.location,s.startsAt,s.endsAt,s.status,s.getCreatedAt()); }
    }
    record DrillRequest(@NotBlank @Size(max=160) String title, @NotBlank @Size(max=4000) String instructions,
                        @Min(1) @Max(240) int durationMinutes, @Min(0) int sequence, @Size(max=12000) String tacticalDiagram) {}
    record DrillView(UUID id, long version, String title, String instructions, int durationMinutes, int sequence, String tacticalDiagram) {
        static DrillView of(Drill d) { return new DrillView(d.getId(),d.getVersion(),d.title,d.instructions,d.durationMinutes,d.sequence,d.tacticalDiagram); }
    }
    record AttendanceRequest(@NotNull UUID operationId, @NotNull @PositiveOrZero Long expectedVersion,
                             @NotNull AttendanceStatus status, @Size(max=500) String note) {}
    record AttendanceView(UUID playerId, long version, AttendanceStatus status, String note, String recordedBy, Instant updatedAt) {
        static AttendanceView of(Attendance a) { return new AttendanceView(a.playerId,a.getVersion(),a.status,a.note,a.recordedBy,a.getUpdatedAt()); }
    }
    record AttendanceExport(SessionView session,List<AttendanceView> attendance) {}
    record TrainingSummary(UUID teamId,long scheduledSessions,long completedSessions,long cancelledSessions,
                           long markedAttendanceCount,long presentCount,long absentCount,long lateCount,long injuredCount,
                           Double attendanceRatePct) {}
    record MatchRequest(@NotNull UUID teamId, @NotBlank @Size(max=160) String competition,
                        @NotBlank @Size(max=160) String homeTeam, @NotBlank @Size(max=160) String awayTeam,
                        @NotBlank @Size(max=200) String venue, boolean home, @NotNull Instant startsAt, @NotNull Instant endsAt) {}
    record MatchView(UUID id, long version, UUID teamId, String competition, String homeTeam, String awayTeam, String venue,
                     boolean home, Instant startsAt, Instant endsAt, MatchStatus status, boolean convocationPublished,
                     Integer scoreHome, Integer scoreAway, String outcome, String formation, Instant createdAt) {
        static MatchView of(MatchFixture m) {
            String outcome = m.scoreHome == null ? null : Objects.equals(m.scoreHome,m.scoreAway) ? "draw" : ((m.home ? m.scoreHome > m.scoreAway : m.scoreAway > m.scoreHome) ? "win" : "loss");
            return new MatchView(m.getId(),m.getVersion(),m.teamId,m.competition,m.homeTeam,m.awayTeam,m.venue,m.home,m.startsAt,m.endsAt,m.status,m.convocationPublished,m.scoreHome,m.scoreAway,outcome,m.formation,m.getCreatedAt());
        }
    }
    record RosterRequest(@NotEmpty @Size(max=50) List<@NotNull UUID> playerIds) {}
    record ConvocationView(UUID playerId, ConvocationStatus status) {
        static ConvocationView of(Convocation c) { return new ConvocationView(c.playerId,c.status); }
    }
    record ResponseRequest(@NotNull ConvocationStatus status) {}
    record LineupRequest(@NotNull UUID playerId, @Min(1) @Max(99) int jerseyNumber,
                         @DecimalMin("0") @DecimalMax("100") double x, @DecimalMin("0") @DecimalMax("100") double y,
                         boolean goalkeeper, boolean captain) {}
    record LineupView(UUID playerId, int jerseyNumber, double x, double y, boolean goalkeeper, boolean captain) {
        static LineupView of(LineupSlot s) { return new LineupView(s.playerId,s.jerseyNumber,s.x,s.y,s.goalkeeper,s.captain); }
    }
    record ResultRequest(@Min(0) @Max(99) int scoreHome, @Min(0) @Max(99) int scoreAway) {}
    record PerformanceRequest(@NotNull UUID playerId, @Min(0) @Max(99) int goals, @Min(0) @Max(150) int minutesPlayed) {}
    record PerformanceView(UUID playerId,int goals,int minutesPlayed) {
        static PerformanceView of(MatchPerformance p) { return new PerformanceView(p.playerId,p.goals,p.minutesPlayed); }
    }
    record FormationRequest(@NotBlank @Pattern(regexp="[1-5](-[1-5]){1,4}") String formation) {}
}

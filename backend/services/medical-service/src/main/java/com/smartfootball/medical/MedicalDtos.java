package com.smartfootball.medical;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class MedicalDtos {
    private MedicalDtos() {}
    public record InjuryInput(@NotNull UUID teamId, @NotNull @PastOrPresent LocalDate injuredOn, LocalDate expectedReturnOn,
                              LocalDate resolvedOn, @NotBlank @Pattern(regexp = "ACTIVE|REHABILITATION|RESOLVED") String status,
                              @NotBlank @Size(max = 10000) String diagnosis, @Size(max = 10000) String treatment,
                              @Size(max = 10000) String returnProtocol, @PositiveOrZero Long version) {}
    public record InjuryView(UUID id, UUID playerId, UUID teamId, LocalDate injuredOn, LocalDate expectedReturnOn,
                             LocalDate resolvedOn, String status, String diagnosis, String treatment, String returnProtocol,
                             String recordedBy, long version) {
        static InjuryView of(Injury e) { return new InjuryView(e.getId(), e.getPlayerId(), e.getTeamId(), e.getInjuredOn(),
                e.getExpectedReturnOn(), e.getResolvedOn(), e.getStatus(), e.getDiagnosis(), e.getTreatment(), e.getReturnProtocol(), e.getRecordedBy(), e.getVersion()); }
    }
    public record AvailabilityInput(@NotNull UUID teamId, @NotBlank @Pattern(regexp = "AVAILABLE|LIMITED|UNAVAILABLE") String status,
                                    @PositiveOrZero Long version) {}
    public record AvailabilityView(UUID playerId, UUID teamId, String status, Long version, Instant updatedAt) {
        static AvailabilityView of(PlayerAvailability e) { return new AvailabilityView(e.getPlayerId(), e.getTeamId(), e.getStatus(), e.getVersion(), e.getUpdatedAt()); }
    }
    public record LoadInput(@NotNull UUID sessionId, @NotNull @PastOrPresent LocalDate trainedOn,
                            @Min(1) @Max(1440) int durationMinutes, @Min(0) @Max(10) int perceivedExertion) {}
    public record LoadView(UUID id, UUID playerId, UUID sessionId, LocalDate trainedOn, int durationMinutes,
                           int perceivedExertion, int sessionRpeLoad) {
        static LoadView of(TrainingLoad e) { return new LoadView(e.getId(), e.getPlayerId(), e.getSessionId(), e.getTrainedOn(), e.getDurationMinutes(), e.getPerceivedExertion(), e.getDurationMinutes() * e.getPerceivedExertion()); }
    }
    public record LoadSummary(LocalDate through, int acute7Days, double chronicWeeklyAverage28Days,
                              Double acuteChronicRatio, String interpretation) {}
    public record AuditView(UUID id, UUID playerId, UUID recordId, String actor, String action, Instant occurredAt) {
        static AuditView of(MedicalAudit e) { return new AuditView(e.getId(), e.getPlayerId(), e.getRecordId(), e.getActor(), e.getAction(), e.getCreatedAt()); }
    }
}

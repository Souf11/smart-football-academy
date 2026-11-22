package com.smartfootball.player;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class PlayerDtos {
    private PlayerDtos() {}
    public record PreregistrationInput(@NotNull @jakarta.validation.Valid PlayerInput player,
                                       @NotBlank @Size(max = 200) String guardianName,
                                       @NotBlank @Size(max = 30) String relationship,
                                       @NotBlank @Pattern(regexp = "\\+?[0-9 ()-]{7,30}") String phone) {}
    public record PlayerInput(@NotBlank @Size(max = 100) String firstName, @NotBlank @Size(max = 100) String lastName,
                              @NotNull @Past LocalDate birthDate, @Size(max = 255) String subject, UUID teamId,
                              @NotBlank @Pattern(regexp = "U(9|1[0-9])") String category,
                              @Min(1) @Max(99) int jerseyNumber,
                              @NotBlank @Pattern(regexp = "Gardien|Défenseur|Milieu|Attaquant") String position,
                              @NotBlank @Pattern(regexp = "Droitier|Gaucher|Ambidextre") String foot,
                              @Size(max = 500) String photoKey, @PositiveOrZero Long version) {}
    public record PlayerView(UUID id, String firstName, String lastName, String initials, LocalDate birthDate,
                             String subject, UUID teamId, String category, int jerseyNumber, String position,
                             String foot, String dossierStatus, String enrollmentStatus, String photoKey, long version,
                             java.util.List<UUID> teamIds, boolean adminApproved) {
        static PlayerView of(PlayerEntity e, java.util.List<UUID> teamIds) {
            return new PlayerView(e.getId(), e.getFirstName(), e.getLastName(),
                    (e.getFirstName().substring(0, 1) + e.getLastName().substring(0, 1)).toUpperCase(java.util.Locale.ROOT),
                    e.getBirthDate(), e.getSubject(), e.getTeamId(), e.getCategory(), e.getJerseyNumber(), e.getPosition(),
                    e.getFoot(), e.getDossierStatus(), e.getEnrollmentStatus(), e.getPhotoKey(), e.getVersion(), java.util.List.copyOf(teamIds), e.isAdminApproved());
        }
    }
    public record TeamMembershipView(UUID teamId, boolean primary) {}
    public record GuardianInput(@NotBlank @Size(max = 255) String subject, @NotBlank @Size(max = 200) String name,
                                @NotBlank @Size(max = 30) String relationship, @NotBlank @Email @Size(max = 254) String email,
                                @NotBlank @Pattern(regexp = "\\+?[0-9 ()-]{7,30}") String phone) {}
    public record GuardianView(UUID id, String subject, String name, String relationship, String email, String phone) {
        static GuardianView of(Guardian e) { return new GuardianView(e.getId(), e.getSubject(), e.getName(), e.getRelationship(), e.getEmail(), e.getPhone()); }
    }
    public record ConsentInput(@NotBlank @Pattern(regexp = "ACCOUNT|VIDEO_CAPTURE|AI_ANALYSIS|PUBLIC_PROFILE") String purpose,
                               boolean granted, @NotBlank @Size(max = 40) String policyVersion) {}
    public record ConsentView(UUID id, UUID playerId, String purpose, boolean granted, String recordedBy,
                              Instant recordedAt, String policyVersion) {
        static ConsentView of(Consent e) { return new ConsentView(e.getId(), e.getPlayerId(), e.getPurpose(), e.isGranted(), e.getRecordedBy(), e.getRecordedAt(), e.getPolicyVersion()); }
    }
    public record DocumentInput(@NotBlank @Pattern(regexp = "LICENSE|MEDICAL_CERTIFICATE|IDENTITY|OTHER") String type,
                                @NotBlank @Size(max = 255) String fileName, @NotBlank @Size(max = 500) String storageKey,
                                @NotBlank @Pattern(regexp = "application/pdf|image/jpeg|image/png") String contentType,
                                @Min(1) @Max(20971520) long sizeBytes, LocalDate expiresOn) {}
    public record DocumentView(UUID id, UUID playerId, String type, String fileName, String storageKey,
                               String contentType, long sizeBytes, LocalDate expiresOn, String scanStatus, long version) {
        static DocumentView of(PlayerDocument e) { return new DocumentView(e.getId(), e.getPlayerId(), e.getType(), e.getFileName(), e.getStorageKey(), e.getContentType(), e.getSizeBytes(), e.getExpiresOn(), e.getScanStatus(), e.getVersion()); }
    }
    public record MeasurementInput(@NotNull @PastOrPresent LocalDate measuredOn,
                                   @DecimalMin("30") @DecimalMax("260") @Digits(integer = 3, fraction = 2) BigDecimal heightCm,
                                   @DecimalMin("5") @DecimalMax("300") @Digits(integer = 3, fraction = 2) BigDecimal weightKg,
                                   @DecimalMin("1") @DecimalMax("60") @Digits(integer = 2, fraction = 2) BigDecimal sprint30mSeconds,
                                   @DecimalMin("0") @DecimalMax("100000") @Digits(integer = 6, fraction = 2) BigDecimal yoYoMeters,
                                   @DecimalMin("0") @DecimalMax("200") @Digits(integer = 3, fraction = 2) BigDecimal verticalJumpCm) {}
    public record MeasurementView(UUID id, UUID playerId, LocalDate measuredOn, BigDecimal heightCm, BigDecimal weightKg,
                                  BigDecimal sprint30mSeconds, BigDecimal yoYoMeters, BigDecimal verticalJumpCm, String recordedBy) {
        static MeasurementView of(PhysicalMeasurement e) { return new MeasurementView(e.getId(), e.getPlayerId(), e.getMeasuredOn(), e.getHeightCm(), e.getWeightKg(), e.getSprint30mSeconds(), e.getYoYoMeters(), e.getVerticalJumpCm(), e.getRecordedBy()); }
    }
    public record CriterionInput(@NotBlank @Size(max = 120) String name,
                                 @NotBlank @Pattern(regexp = "TECHNICAL|TACTICAL|PHYSICAL|MENTAL") String domain,
                                 @Min(1) @Max(100) int maximumScore, boolean active, @PositiveOrZero Long version) {}
    public record CriterionView(UUID id, String name, String domain, int maximumScore, boolean active, long version) {
        static CriterionView of(EvaluationCriterion e) { return new CriterionView(e.getId(), e.getName(), e.getDomain(), e.getMaximumScore(), e.isActive(), e.getVersion()); }
    }
    public record EvaluationInput(@NotNull UUID criterionId, UUID sessionId, UUID matchId,
                                  @NotNull @PastOrPresent LocalDate evaluatedOn, @Min(0) @Max(100) int score,
                                  @Size(max = 2000) String comments, @PositiveOrZero Long version) {}
    public record EvaluationView(UUID id, UUID playerId, UUID criterionId, UUID sessionId, UUID matchId,
                                 LocalDate evaluatedOn, int score, String comments, String recordedBy, String validatedBy, long version) {
        static EvaluationView of(PlayerEvaluation e) { return new EvaluationView(e.getId(), e.getPlayerId(), e.getCriterionId(), e.getSessionId(), e.getMatchId(), e.getEvaluatedOn(), e.getScore(), e.getComments(), e.getRecordedBy(), e.getValidatedBy(), e.getVersion()); }
    }
}

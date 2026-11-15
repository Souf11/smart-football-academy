package com.smartfootball.academy;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;

public final class AcademyDtos {
    private AcademyDtos() {}

    public record BranchInput(@NotBlank @Size(max = 120) String name,
                              @NotBlank @Size(max = 120) String city,
                              @NotBlank @Size(max = 500) String address, @PositiveOrZero Long version) {}
    public record BranchView(UUID id, String name, String city, String address, long version,
                             Instant createdAt, Instant updatedAt) {
        static BranchView of(Branch e) {
            return new BranchView(e.getId(), e.getName(), e.getCity(), e.getAddress(), e.getVersion(), e.getCreatedAt(), e.getUpdatedAt());
        }
    }
    public record FacilityInput(@NotNull UUID branchId, @NotBlank @Size(max = 120) String name,
                                @NotBlank @Pattern(regexp = "PITCH|GYM|CLASSROOM|OTHER") String type,
                                @Min(1) @Max(100000) int capacity, boolean available, @PositiveOrZero Long version) {}
    public record FacilityView(UUID id, UUID branchId, String name, String type, int capacity,
                               boolean available, long version) {
        static FacilityView of(Facility e) {
            return new FacilityView(e.getId(), e.getBranchId(), e.getName(), e.getType(), e.getCapacity(), e.isAvailable(), e.getVersion());
        }
    }
    public record CoachInput(@NotNull UUID branchId, @NotBlank @Size(max = 255) String subject,
                             @NotBlank @Size(max = 100) String firstName, @NotBlank @Size(max = 100) String lastName,
                             @NotBlank @Email @Size(max = 254) String email, @Size(max = 50) String qualification,
                             @PositiveOrZero Long version) {}
    public record CoachView(UUID id, UUID branchId, String subject, String firstName, String lastName,
                            String email, String qualification, long version) {
        static CoachView of(Coach e) {
            return new CoachView(e.getId(), e.getBranchId(), e.getSubject(), e.getFirstName(), e.getLastName(), e.getEmail(), e.getQualification(), e.getVersion());
        }
    }
    public record TeamInput(@NotNull UUID branchId, UUID coachId, @NotBlank @Size(max = 120) String name,
                            @NotBlank @Pattern(regexp = "U[0-9]{1,2}|SENIOR") String category,
                            @NotBlank @Pattern(regexp = "[0-9]{4}-[0-9]{4}") String season, @PositiveOrZero Long version) {}
    public record TeamView(UUID id, UUID branchId, UUID coachId, String name, String category, String season, long version) {
        static TeamView of(Team e) {
            return new TeamView(e.getId(), e.getBranchId(), e.getCoachId(), e.getName(), e.getCategory(), e.getSeason(), e.getVersion());
        }
    }
}

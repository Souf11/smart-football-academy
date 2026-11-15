package com.smartfootball.administration;

import com.smartfootball.common.api.*;
import com.smartfootball.common.messaging.EventPublisher;
import com.smartfootball.common.security.AccessControl;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.time.*;
import java.util.*;

@RestController @RequestMapping("/api/v1")
public class AdministrationController {
    private final SeasonRepository seasons;
    private final AcademySettingsRepository settings;
    private final ProfilePreferenceRepository profiles;
    private final EventPublisher events;
    private final AccessControl access;
    public AdministrationController(SeasonRepository seasons, AcademySettingsRepository settings, ProfilePreferenceRepository profiles, EventPublisher events, AccessControl access) {
        this.seasons = seasons; this.settings = settings; this.profiles = profiles; this.events = events; this.access = access;
    }
    @GetMapping("/seasons") @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR','COACH')")
    public Page<SeasonView> seasons(@PageableDefault(size = 20, sort = "startsOn", direction = Sort.Direction.DESC) Pageable page) { return seasons.findAll(page).map(this::seasonView); }
    @PostMapping("/seasons") @ResponseStatus(org.springframework.http.HttpStatus.CREATED) @Transactional @PreAuthorize("hasRole('ADMIN')")
    public SeasonView createSeason(@RequestBody @Valid SeasonInput input) { return saveSeason(new Season(), input); }
    @PutMapping("/seasons/{id}") @Transactional @PreAuthorize("hasRole('ADMIN')")
    public SeasonView updateSeason(@PathVariable UUID id, @RequestBody @Valid SeasonInput input) {
        Season season = seasons.findById(id).orElseThrow(() -> new NotFoundException("Season not found."));
        version(season.getVersion(), input.version()); return saveSeason(season, input);
    }
    private SeasonView saveSeason(Season season, SeasonInput input) {
        if (!input.endsOn().isAfter(input.startsOn()) || input.endsOn().isAfter(input.startsOn().plusYears(2))) throw new IllegalArgumentException("A season must end after its start, within two years.");
        season.name = input.name().trim(); season.startsOn = input.startsOn(); season.endsOn = input.endsOn(); season.active = input.active();
        seasons.saveAndFlush(season); events.publish("season.updated", Map.of("seasonId", season.getId(), "name", season.name));
        return seasonView(season);
    }
    @GetMapping("/settings/academy") @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR')")
    public SettingsView academySettings() { return settingsView(settings.findFirstByOrderByCreatedAtAsc().orElseThrow(() -> new NotFoundException("Academy settings have not been configured."))); }
    @PutMapping("/settings/academy") @Transactional @PreAuthorize("hasRole('ADMIN')")
    public SettingsView saveSettings(@RequestBody @Valid SettingsInput input) {
        ZoneId.of(input.timezone());
        if (input.currentSeasonId() != null) seasons.findById(input.currentSeasonId()).orElseThrow(() -> new NotFoundException("Season not found."));
        var entity = settings.findFirstByOrderByCreatedAtAsc().orElseGet(AcademySettings::new);
        if (entity.getVersion() != null) version(entity.getVersion(), input.version());
        entity.name = input.name().trim(); entity.timezone = input.timezone(); entity.language = input.language();
        entity.rawVideoRetentionDays = input.rawVideoRetentionDays(); entity.currentSeasonId = input.currentSeasonId();
        settings.saveAndFlush(entity); events.publish("academy.settings.updated", Map.of("rawVideoRetentionDays", entity.rawVideoRetentionDays, "timezone", entity.timezone));
        return settingsView(entity);
    }
    @GetMapping("/settings/profile") @PreAuthorize("isAuthenticated()")
    public ProfileView profile(@AuthenticationPrincipal Jwt jwt) {
        return profiles.findBySubject(access.subject()).map(p -> profileView(p, jwt))
                .orElseGet(() -> new ProfileView(Objects.requireNonNullElse(jwt.getClaimAsString("given_name"), ""), Objects.requireNonNullElse(jwt.getClaimAsString("family_name"), ""), jwt.getClaimAsString("email"), jwt.getClaimAsString("phone_number"), "fr", null));
    }
    @PutMapping("/settings/profile") @Transactional @PreAuthorize("isAuthenticated()")
    public ProfileView saveProfile(@RequestBody @Valid ProfileInput input, @AuthenticationPrincipal Jwt jwt) {
        var profile = profiles.findBySubject(access.subject()).orElseGet(ProfilePreference::new);
        if (profile.getVersion() != null) version(profile.getVersion(), input.version());
        profile.subject = access.subject(); profile.firstName = input.firstName().trim(); profile.lastName = input.lastName().trim(); profile.language = input.language();
        profiles.saveAndFlush(profile); return profileView(profile, jwt);
    }
    @GetMapping("/settings/security") @PreAuthorize("isAuthenticated()")
    public Map<String, Object> security(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("accountManagementUrl", jwt.getIssuer().toString() + "/account/", "staffMfaRequired", access.isStaff(),
                "authenticationLevel", Objects.requireNonNullElse(jwt.getClaimAsString("acr"), "0"), "managedBy", "Keycloak");
    }
    private void version(Long actual, Long expected) { if (!Objects.equals(actual, expected)) throw new ConflictException("Supply the current version before updating."); }
    private SeasonView seasonView(Season s) { return new SeasonView(s.getId(), s.name, s.startsOn, s.endsOn, s.active, s.getVersion()); }
    private SettingsView settingsView(AcademySettings s) { return new SettingsView(s.name, s.timezone, s.language, s.rawVideoRetentionDays, s.currentSeasonId, s.getVersion()); }
    private ProfileView profileView(ProfilePreference p, Jwt jwt) { return new ProfileView(p.firstName, p.lastName, jwt.getClaimAsString("email"), jwt.getClaimAsString("phone_number"), p.language, p.getVersion()); }
    public record SeasonInput(@NotBlank @Size(max = 40) String name, @NotNull LocalDate startsOn, @NotNull LocalDate endsOn, boolean active, Long version) {}
    public record SeasonView(UUID id, String name, LocalDate startsOn, LocalDate endsOn, boolean active, Long version) {}
    public record SettingsInput(@NotBlank @Size(max = 120) String name, @NotBlank @Size(max = 50) String timezone,
            @NotBlank @Pattern(regexp = "fr|ar|en") String language, @Min(1) @Max(3650) int rawVideoRetentionDays, UUID currentSeasonId, Long version) {}
    public record SettingsView(String name, String timezone, String language, int rawVideoRetentionDays, UUID currentSeasonId, Long version) {}
    public record ProfileInput(@NotBlank @Size(max = 100) String firstName, @NotBlank @Size(max = 100) String lastName, @NotBlank @Pattern(regexp = "fr|ar|en") String language, Long version) {}
    public record ProfileView(String firstName, String lastName, String email, String phone, String language, Long version) {}
}

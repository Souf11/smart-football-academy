package com.smartfootball.training;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.net.URI;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import static com.smartfootball.training.TrainingDtos.*;

@RestController
@RequestMapping("/api/v1/matches")
@Validated
class MatchController {
    private final TrainingService service;
    MatchController(TrainingService service) { this.service=service; }
    @GetMapping @PreAuthorize("@access.canAccessTeam(#teamId)")
    Page<MatchView> list(@RequestParam UUID teamId,@RequestParam Instant from,@RequestParam Instant until,
                         @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) { return service.matches(teamId,from,until,page,size); }
    @GetMapping("/{id}") @PreAuthorize("@trainingAccess.fixture(#id)")
    MatchView get(@PathVariable UUID id) { return service.fixture(id); }
    @PostMapping @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH') and @access.canAccessTeam(#request.teamId())")
    ResponseEntity<MatchView> create(@Valid @RequestBody MatchRequest request) { MatchView m=service.createMatch(request); return ResponseEntity.created(URI.create("/api/v1/matches/"+m.id())).body(m); }
    @PutMapping("/{id}") @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH') and @trainingAccess.fixture(#id)")
    MatchView update(@PathVariable UUID id,@RequestParam @PositiveOrZero long version,@Valid @RequestBody MatchRequest request) { return service.updateMatch(id,version,request); }
    @GetMapping("/{id}/convocations") @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH') and @trainingAccess.fixture(#id)")
    List<ConvocationView> roster(@PathVariable UUID id) { return service.roster(id); }
    @PutMapping("/{id}/convocations") @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH') and @trainingAccess.fixture(#id)")
    List<ConvocationView> roster(@PathVariable UUID id,@Valid @RequestBody RosterRequest request) { return service.roster(id,request); }
    @PostMapping("/{id}/convocations/publish") @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH') and @trainingAccess.fixture(#id)")
    MatchView publish(@PathVariable UUID id) { return service.publish(id); }
    @PutMapping("/{id}/convocations/{playerId}/response") @PreAuthorize("@access.canAccessPlayer(#playerId) and @trainingAccess.fixture(#id)")
    ConvocationView respond(@PathVariable UUID id,@PathVariable UUID playerId,@Valid @RequestBody ResponseRequest request) { return service.respond(id,playerId,request); }
    @GetMapping("/{id}/lineup") @PreAuthorize("@trainingAccess.fixture(#id)")
    List<LineupView> lineup(@PathVariable UUID id) { return service.lineup(id); }
    @PutMapping("/{id}/lineup") @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH') and @trainingAccess.fixture(#id)")
    List<LineupView> lineup(@PathVariable UUID id,@RequestBody @NotNull @Size(max=11) List<@Valid LineupRequest> request) { return service.lineup(id,request); }
    @PutMapping("/{id}/result") @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH') and @trainingAccess.fixture(#id)")
    MatchView result(@PathVariable UUID id,@Valid @RequestBody ResultRequest request) { return service.result(id,request); }
    @PostMapping("/{id}/cancel") @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH') and @trainingAccess.fixture(#id)")
    MatchView cancel(@PathVariable UUID id) { return service.cancel(id); }
    @PutMapping("/{id}/formation") @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH') and @trainingAccess.fixture(#id)")
    MatchView formation(@PathVariable UUID id,@Valid @RequestBody FormationRequest request) { return service.formation(id,request); }
    @GetMapping("/{id}/performances") @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR','COACH','MEDICAL') and @trainingAccess.fixture(#id)")
    List<PerformanceView> performances(@PathVariable UUID id) { return service.performances(id); }
    @PutMapping("/{id}/performances") @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH') and @trainingAccess.fixture(#id)")
    List<PerformanceView> performances(@PathVariable UUID id,@RequestBody @NotNull @Size(max=50) List<@Valid PerformanceRequest> request) { return service.performances(id,request); }
    @GetMapping("/{id}/convocations/{playerId}") @PreAuthorize("@access.canAccessPlayer(#playerId) and @trainingAccess.fixture(#id)")
    ConvocationView ownConvocation(@PathVariable UUID id,@PathVariable UUID playerId) { return service.roster(id).stream().filter(c->c.playerId().equals(playerId)).findFirst().orElseThrow(()->new com.smartfootball.common.api.NotFoundException("Player not convoked")); }
}

package com.smartfootball.medical;

import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.UUID;
import static com.smartfootball.medical.MedicalDtos.*;

@RestController @RequestMapping("/api/v1/medical/players/{playerId}")
class MedicalController {
    private final MedicalService service;
    MedicalController(MedicalService service) { this.service = service; }
    @GetMapping("/injuries") @PreAuthorize("hasRole('MEDICAL') or @access.isFamilyOf(#playerId)")
    Page<InjuryView> injuries(@PathVariable UUID playerId, @PageableDefault(size = 20, sort = "injuredOn", direction = org.springframework.data.domain.Sort.Direction.DESC) Pageable page) { return service.injuries(playerId, page); }
    @GetMapping("/injuries/{id}") @PreAuthorize("hasRole('MEDICAL') or @access.isFamilyOf(#playerId)")
    InjuryView injury(@PathVariable UUID playerId, @PathVariable UUID id) { return service.injury(playerId, id); }
    @PostMapping("/injuries") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('MEDICAL')")
    InjuryView create(@PathVariable UUID playerId, @Valid @RequestBody InjuryInput input) { return service.saveInjury(playerId, null, input); }
    @PutMapping("/injuries/{id}") @PreAuthorize("hasRole('MEDICAL')")
    InjuryView update(@PathVariable UUID playerId, @PathVariable UUID id, @Valid @RequestBody InjuryInput input) { return service.saveInjury(playerId, id, input); }
    @DeleteMapping("/injuries/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) @PreAuthorize("hasRole('MEDICAL')")
    void delete(@PathVariable UUID playerId, @PathVariable UUID id) { service.deleteInjury(playerId, id); }
    @GetMapping("/availability") @PreAuthorize("hasAnyRole('MEDICAL','TECHNICAL_DIRECTOR','COACH') or @access.isFamilyOf(#playerId)")
    AvailabilityView availability(@PathVariable UUID playerId) { return service.availability(playerId); }
    @PutMapping("/availability") @PreAuthorize("hasRole('MEDICAL')")
    AvailabilityView availability(@PathVariable UUID playerId, @Valid @RequestBody AvailabilityInput input) { return service.saveAvailability(playerId, input); }
    @GetMapping("/loads") @PreAuthorize("hasRole('MEDICAL') or @access.isFamilyOf(#playerId)")
    Page<LoadView> loads(@PathVariable UUID playerId, @PageableDefault(size = 20, sort = "trainedOn", direction = org.springframework.data.domain.Sort.Direction.DESC) Pageable page) { return service.loads(playerId, page); }
    @PostMapping("/loads") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('MEDICAL')")
    LoadView load(@PathVariable UUID playerId, @Valid @RequestBody LoadInput input) { return service.load(playerId, input); }
    @GetMapping("/load-summary") @PreAuthorize("hasRole('MEDICAL') or @access.isFamilyOf(#playerId)")
    LoadSummary summary(@PathVariable UUID playerId, @RequestParam LocalDate through) { return service.summary(playerId, through); }
    @GetMapping("/audit") @PreAuthorize("hasRole('MEDICAL')")
    Page<AuditView> audit(@PathVariable UUID playerId, @PageableDefault(size = 20, sort = "createdAt", direction = org.springframework.data.domain.Sort.Direction.DESC) Pageable page) { return service.auditTrail(playerId, page); }
}

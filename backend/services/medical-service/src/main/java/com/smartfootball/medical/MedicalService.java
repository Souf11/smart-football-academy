package com.smartfootball.medical;

import com.smartfootball.common.api.ConflictException;
import com.smartfootball.common.api.NotFoundException;
import com.smartfootball.common.messaging.EventPublisher;
import com.smartfootball.common.security.AccessControl;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import static com.smartfootball.medical.MedicalDtos.*;

@Service @Transactional
class MedicalService {
    private final InjuryRepository injuries;
    private final AvailabilityRepository availability;
    private final TrainingLoadRepository loads;
    private final MedicalAuditRepository audits;
    private final EventPublisher events;
    private final AccessControl access;
    private final MedicalPlayerClient players;
    MedicalService(InjuryRepository injuries, AvailabilityRepository availability, TrainingLoadRepository loads,
                   MedicalAuditRepository audits, EventPublisher events, AccessControl access, MedicalPlayerClient players) {
        this.injuries = injuries; this.availability = availability; this.loads = loads; this.audits = audits;
        this.events = events; this.access = access; this.players = players;
    }
    private void audit(UUID playerId, UUID recordId, String action) {
        MedicalAudit audit = new MedicalAudit(); audit.setPlayerId(playerId); audit.setRecordId(recordId);
        audit.setActor(access.subject()); audit.setAction(action); audits.save(audit);
    }
    private void version(com.smartfootball.common.persistence.TenantEntity entity, Long expected) {
        if (expected == null || !Objects.equals(entity.getVersion(), expected)) throw new ConflictException("Supply the current version when updating this resource");
    }
    Page<InjuryView> injuries(UUID playerId, Pageable page) {
        audit(playerId, null, "READ_INJURIES");
        return injuries.findByPlayerId(playerId, page).map(InjuryView::of);
    }
    InjuryView injury(UUID playerId, UUID id) {
        Injury e = requireInjury(playerId, id); audit(playerId, id, "READ_INJURY"); return InjuryView.of(e);
    }
    private Injury requireInjury(UUID playerId, UUID id) {
        return injuries.findById(id).filter(e -> e.getPlayerId().equals(playerId)).orElseThrow(() -> new NotFoundException("Injury not found"));
    }
    InjuryView saveInjury(UUID playerId, UUID id, InjuryInput input) {
        if (!Objects.equals(players.teamOf(playerId), input.teamId())) throw new IllegalArgumentException("Player's current team does not match the record");
        if (input.expectedReturnOn() != null && input.expectedReturnOn().isBefore(input.injuredOn())) throw new IllegalArgumentException("Expected return cannot precede the injury");
        if (input.resolvedOn() != null && input.resolvedOn().isBefore(input.injuredOn())) throw new IllegalArgumentException("Resolution cannot precede the injury");
        if (input.status().equals("RESOLVED") != (input.resolvedOn() != null)) throw new IllegalArgumentException("Resolved injuries require a resolution date; active injuries cannot have one");
        Injury e = id == null ? new Injury() : requireInjury(playerId, id);
        if (id != null) version(e, input.version());
        e.setPlayerId(playerId); e.setTeamId(input.teamId()); e.setInjuredOn(input.injuredOn()); e.setExpectedReturnOn(input.expectedReturnOn());
        e.setResolvedOn(input.resolvedOn()); e.setStatus(input.status()); e.setDiagnosis(input.diagnosis()); e.setTreatment(input.treatment());
        e.setReturnProtocol(input.returnProtocol()); e.setRecordedBy(access.subject());
        injuries.saveAndFlush(e); audit(playerId, e.getId(), id == null ? "CREATE_INJURY" : "UPDATE_INJURY");
        events.publish(input.status().equals("RESOLVED") ? "player.injury.resolved" : "player.injured", Map.of("playerId", playerId, "teamId", input.teamId(), "injuryId", e.getId()));
        return InjuryView.of(e);
    }
    void deleteInjury(UUID playerId, UUID id) { injuries.delete(requireInjury(playerId, id)); audit(playerId, id, "DELETE_INJURY"); }
    AvailabilityView availability(UUID playerId) {
        PlayerAvailability e = availability.findByPlayerId(playerId).orElseThrow(() -> new NotFoundException("Availability has not been assessed"));
        boolean privileged = SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_MEDICAL") || a.getAuthority().equals("ROLE_TECHNICAL_DIRECTOR"));
        if (!privileged && !access.isFamilyOf(playerId) && !access.canAccessTeam(players.teamOf(playerId))
                && !players.hasAccessibleTeam(playerId, access)) throw new AccessDeniedException("Player is outside your teams");
        audit(playerId, e.getId(), "READ_AVAILABILITY"); return AvailabilityView.of(e);
    }
    AvailabilityView saveAvailability(UUID playerId, AvailabilityInput input) {
        if (!Objects.equals(players.teamOf(playerId), input.teamId())) throw new IllegalArgumentException("Player's current team does not match the record");
        PlayerAvailability e = availability.findByPlayerId(playerId).orElseGet(PlayerAvailability::new);
        if (e.getVersion() != null) version(e, input.version());
        e.setPlayerId(playerId); e.setTeamId(input.teamId()); e.setStatus(input.status()); availability.saveAndFlush(e);
        audit(playerId, e.getId(), "UPDATE_AVAILABILITY");
        events.publish(input.status().equals("AVAILABLE") ? "player.available" : "player.availability.changed", AvailabilityView.of(e));
        return AvailabilityView.of(e);
    }
    Page<LoadView> loads(UUID playerId, Pageable page) { audit(playerId, null, "READ_LOADS"); return loads.findByPlayerId(playerId, page).map(LoadView::of); }
    LoadView load(UUID playerId, LoadInput input) {
        players.teamOf(playerId);
        TrainingLoad e = new TrainingLoad(); e.setPlayerId(playerId); e.setSessionId(input.sessionId()); e.setTrainedOn(input.trainedOn());
        e.setDurationMinutes(input.durationMinutes()); e.setPerceivedExertion(input.perceivedExertion()); e.setRecordedBy(access.subject());
        loads.saveAndFlush(e); audit(playerId, e.getId(), "RECORD_LOAD"); return LoadView.of(e);
    }
    LoadSummary summary(UUID playerId, LocalDate through) {
        if (through.isAfter(LocalDate.now())) throw new IllegalArgumentException("Load summary cannot be in the future");
        List<TrainingLoad> history = loads.findByPlayerIdAndTrainedOnBetween(playerId, through.minusDays(27), through);
        int chronicTotal = history.stream().mapToInt(e -> e.getDurationMinutes() * e.getPerceivedExertion()).sum();
        int acute = history.stream().filter(e -> !e.getTrainedOn().isBefore(through.minusDays(6))).mapToInt(e -> e.getDurationMinutes() * e.getPerceivedExertion()).sum();
        double chronic = chronicTotal / 4.0;
        audit(playerId, null, "READ_LOAD_SUMMARY");
        return new LoadSummary(through, acute, chronic, chronic == 0 ? null : acute / chronic,
                "Descriptive workload indicator only; not a medical diagnosis or validated injury prediction");
    }
    Page<AuditView> auditTrail(UUID playerId, Pageable page) { return audits.findByPlayerId(playerId, page).map(AuditView::of); }
}

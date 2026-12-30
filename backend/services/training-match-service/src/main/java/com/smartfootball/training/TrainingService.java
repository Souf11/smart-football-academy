package com.smartfootball.training;

import com.smartfootball.common.api.ConflictException;
import com.smartfootball.common.api.NotFoundException;
import com.smartfootball.common.security.AccessControl;
import com.smartfootball.common.messaging.EventPublisher;
import com.smartfootball.common.tenant.TenantOperations;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.smartfootball.training.TrainingDtos.*;

@Service
@Transactional(readOnly=true)
class TrainingService {
    private final TrainingSessionRepository sessions;
    private final DrillRepository drills;
    private final AttendanceRepository attendance;
    private final MatchFixtureRepository matches;
    private final ConvocationRepository convocations;
    private final LineupRepository lineups;
    private final AccessControl access;
    private final AttendanceOperationRepository operations;
    private final MatchPerformanceRepository performances;
    private final EventPublisher events;
    private final EntityManager entityManager;
    private final TrainingDirectoryClient directory;
    private final TenantOperations tenants;
    TrainingService(TrainingSessionRepository sessions, DrillRepository drills, AttendanceRepository attendance,
                    MatchFixtureRepository matches, ConvocationRepository convocations, LineupRepository lineups, AccessControl access,
                    AttendanceOperationRepository operations, MatchPerformanceRepository performances, EventPublisher events, EntityManager entityManager,TrainingDirectoryClient directory,TenantOperations tenants) {
        this.sessions=sessions; this.drills=drills; this.attendance=attendance; this.matches=matches;
        this.convocations=convocations; this.lineups=lineups; this.access=access;
        this.operations=operations; this.performances=performances; this.events=events; this.entityManager=entityManager;
        this.directory=directory; this.tenants=tenants;
    }
    Page<SessionView> sessions(UUID teamId, Instant from, Instant until, int page, int size) {
        window(from,until); return sessions.findWindow(teamId,from,until,page(page,size)).map(SessionView::of);
    }
    SessionView session(UUID id) { return SessionView.of(findSession(id)); }
    @Transactional SessionView createSession(SessionRequest r) {
        window(r.startsAt(),r.endsAt()); directory.assertTeam(r.teamId()); ensureAvailable(r.teamId(),r.startsAt(),r.endsAt());
        TrainingSession s = new TrainingSession(); s.teamId=r.teamId(); s.facilityId=r.facilityId(); s.title=r.title().trim();
        s.location=r.location().trim(); s.startsAt=r.startsAt(); s.endsAt=r.endsAt(); return SessionView.of(sessions.saveAndFlush(s));
    }
    @Transactional SessionView updateSession(UUID id,long version,SessionRequest r) {
        TrainingSession s=activeSession(id); checkVersion(s.getVersion(),version);
        if(!s.teamId.equals(r.teamId())) throw new IllegalArgumentException("A scheduled session cannot be transferred to another team");
        window(r.startsAt(),r.endsAt()); ensureAvailableExcept(r.teamId(),r.startsAt(),r.endsAt(),id);
        s.facilityId=r.facilityId(); s.title=r.title().trim(); s.location=r.location().trim(); s.startsAt=r.startsAt(); s.endsAt=r.endsAt();
        return SessionView.of(sessions.saveAndFlush(s));
    }
    @Transactional SessionView setSessionStatus(UUID id, SessionStatus status) {
        TrainingSession s=findSession(id); if(s.status != SessionStatus.SCHEDULED) throw new ConflictException("Only scheduled sessions can change status");
        if(status == SessionStatus.SCHEDULED) throw new IllegalArgumentException("Choose COMPLETED or CANCELLED");
        s.status=status; sessions.saveAndFlush(s);
        if(status==SessionStatus.COMPLETED) events.publish("session.completed",Map.of("sessionId",id,"teamId",s.teamId));
        return SessionView.of(s);
    }
    List<DrillView> drills(UUID id) { findSession(id); return drills.findBySessionIdOrderBySequence(id).stream().map(DrillView::of).toList(); }
    Page<DrillView> exercises(int page,int size) { return drills.findBySessionIdIsNull(page(page,size)).map(DrillView::of); }
    @Transactional DrillView exercise(DrillRequest r) {
        Drill d=new Drill(); d.title=r.title().trim(); d.instructions=r.instructions().trim(); d.durationMinutes=r.durationMinutes(); d.sequence=r.sequence(); d.tacticalDiagram=r.tacticalDiagram();
        return DrillView.of(drills.saveAndFlush(d));
    }
    @Transactional DrillView addDrill(UUID id, DrillRequest r) {
        activeSession(id); Drill d=new Drill(); d.sessionId=id; d.title=r.title().trim(); d.instructions=r.instructions().trim(); d.durationMinutes=r.durationMinutes(); d.sequence=r.sequence(); d.tacticalDiagram=r.tacticalDiagram();
        return DrillView.of(drills.saveAndFlush(d));
    }
    @Transactional void removeDrill(UUID id, UUID drillId) {
        activeSession(id); Drill d=drills.findById(drillId).filter(x -> id.equals(x.sessionId)).orElseThrow(() -> new NotFoundException("Drill not found")); drills.delete(d);
    }
    List<AttendanceView> attendance(UUID id) { findSession(id); return attendance.findBySessionIdOrderByPlayerId(id).stream().map(AttendanceView::of).toList(); }
    AttendanceExport attendanceExport(UUID id) {
        TrainingSession session=findSession(id);
        List<Attendance> records=attendance.findBySessionIdOrderByPlayerId(id,PageRequest.of(0,5001));
        if(records.size()>5000) throw new IllegalArgumentException("Attendance exports contain at most 5,000 marked records");
        return new AttendanceExport(SessionView.of(session),records.stream().map(AttendanceView::of).toList());
    }
    TrainingSummary summary(UUID teamId) {
        directory.assertTeam(teamId);
        Map<SessionStatus,Long> sessionCounts=new EnumMap<>(SessionStatus.class);
        for(SessionStatusCount count:sessions.countStatuses(teamId)) sessionCounts.put(count.getStatus(),count.getTotal());
        Map<AttendanceStatus,Long> marks=new EnumMap<>(AttendanceStatus.class);
        for(AttendanceStatusCount count:attendance.countStatusesByTeam(teamId)) marks.put(count.getStatus(),count.getTotal());
        long present=marks.getOrDefault(AttendanceStatus.PRESENT,0L),absent=marks.getOrDefault(AttendanceStatus.ABSENT,0L);
        long late=marks.getOrDefault(AttendanceStatus.LATE,0L),injured=marks.getOrDefault(AttendanceStatus.INJURED,0L);
        long total=present+absent+late+injured;
        Double rate=total==0 ? null : Math.round(10000.0*(present+late)/total)/100.0;
        return new TrainingSummary(teamId,sessionCounts.getOrDefault(SessionStatus.SCHEDULED,0L),sessionCounts.getOrDefault(SessionStatus.COMPLETED,0L),
                sessionCounts.getOrDefault(SessionStatus.CANCELLED,0L),total,present,absent,late,injured,rate);
    }
    @Transactional AttendanceView attendance(UUID id, UUID playerId, AttendanceRequest r) {
        AttendanceOperation previous=operations.findByOperationId(r.operationId()).orElse(null);
        if(previous!=null) {
            if(!previous.sessionId.equals(id) || !previous.playerId.equals(playerId) || previous.status!=r.status()
                    || previous.expectedVersion!=r.expectedVersion() || !Objects.equals(previous.note,r.note()) || !previous.recordedBy.equals(access.subject())) {
                throw new ConflictException("Operation ID was already used for a different attendance update");
            }
            return new AttendanceView(playerId,previous.resultVersion,previous.status,previous.note,previous.recordedBy,previous.resultUpdatedAt);
        }
        TrainingSession session=activeSession(id); directory.assertPlayers(session.teamId,List.of(playerId)); Attendance a=attendance.findBySessionIdAndPlayerId(id,playerId).orElseGet(Attendance::new);
        long version=a.getVersion()==null ? 0 : a.getVersion();
        if(version!=r.expectedVersion()) throw new ConflictException("Attendance changed since offline capture; reload and resolve the conflict");
        a.sessionId=id; a.playerId=playerId; a.status=r.status(); a.note=r.note(); a.recordedBy=access.subject(); attendance.saveAndFlush(a);
        AttendanceOperation op=new AttendanceOperation(); op.operationId=r.operationId(); op.sessionId=id; op.playerId=playerId; op.expectedVersion=r.expectedVersion();
        op.resultVersion=a.getVersion(); op.resultUpdatedAt=a.getUpdatedAt(); op.status=a.status; op.note=a.note; op.recordedBy=a.recordedBy; operations.saveAndFlush(op);
        events.publish("attendance.recorded",Map.of("sessionId",id,"teamId",session.teamId,"playerId",playerId,"status",a.status.name(),"operationId",r.operationId()));
        return AttendanceView.of(a);
    }
    Page<MatchView> matches(UUID teamId, Instant from, Instant until, int page, int size) {
        window(from,until); return matches.findWindow(teamId,from,until,page(page,size)).map(MatchView::of);
    }
    MatchView fixture(UUID id) { return MatchView.of(findMatch(id)); }
    @Transactional MatchView createMatch(MatchRequest r) {
        window(r.startsAt(),r.endsAt()); directory.assertTeam(r.teamId()); ensureAvailable(r.teamId(),r.startsAt(),r.endsAt());
        MatchFixture m=new MatchFixture(); m.teamId=r.teamId(); m.competition=r.competition().trim(); m.homeTeam=r.homeTeam().trim(); m.awayTeam=r.awayTeam().trim();
        m.venue=r.venue().trim(); m.home=r.home(); m.startsAt=r.startsAt(); m.endsAt=r.endsAt(); return MatchView.of(matches.saveAndFlush(m));
    }
    @Transactional MatchView updateMatch(UUID id,long version,MatchRequest r) {
        MatchFixture m=activeMatch(id); checkVersion(m.getVersion(),version);
        if(!m.teamId.equals(r.teamId())) throw new IllegalArgumentException("A fixture cannot be transferred to another team");
        window(r.startsAt(),r.endsAt()); ensureAvailableExcept(r.teamId(),r.startsAt(),r.endsAt(),id);
        m.competition=r.competition().trim(); m.homeTeam=r.homeTeam().trim(); m.awayTeam=r.awayTeam().trim(); m.venue=r.venue().trim(); m.home=r.home(); m.startsAt=r.startsAt(); m.endsAt=r.endsAt();
        return MatchView.of(matches.saveAndFlush(m));
    }
    List<ConvocationView> roster(UUID id) { findMatch(id); return convocations.findByMatchIdOrderByPlayerId(id).stream().map(ConvocationView::of).toList(); }
    @Transactional List<ConvocationView> roster(UUID id, RosterRequest r) {
        MatchFixture m=activeMatch(id); if(m.convocationPublished) throw new ConflictException("Published convocations cannot be replaced");
        if(new HashSet<>(r.playerIds()).size()!=r.playerIds().size()) throw new IllegalArgumentException("Duplicate players in roster");
        directory.assertPlayers(m.teamId,r.playerIds());
        convocations.deleteByMatchId(id); convocations.flush();
        List<Convocation> entries=r.playerIds().stream().map(player -> { Convocation c=new Convocation(); c.matchId=id; c.playerId=player; return c; }).toList();
        return convocations.saveAllAndFlush(entries).stream().map(ConvocationView::of).toList();
    }
    @Transactional MatchView publish(UUID id) {
        MatchFixture m=activeMatch(id); if(m.convocationPublished) throw new ConflictException("Convocations already published");
        if(convocations.findByMatchIdOrderByPlayerId(id).isEmpty()) throw new ConflictException("Add players before publishing convocations");
        m.convocationPublished=true; matches.saveAndFlush(m); events.publish("match.convocations.published",Map.of("matchId",id,"teamId",m.teamId)); return MatchView.of(m);
    }
    @Transactional ConvocationView respond(UUID id, UUID playerId, ResponseRequest r) {
        MatchFixture m=activeMatch(id); if(!m.convocationPublished) throw new ConflictException("Convocations are not published");
        if(r.status()==ConvocationStatus.PENDING) throw new IllegalArgumentException("Respond CONFIRMED or UNAVAILABLE");
        Convocation c=convocations.findByMatchIdAndPlayerId(id,playerId).orElseThrow(() -> new NotFoundException("Player not convoked"));
        if(r.status()==ConvocationStatus.UNAVAILABLE) { lineups.deleteByMatchIdAndPlayerId(id,playerId); entityManager.lock(m,LockModeType.OPTIMISTIC_FORCE_INCREMENT); }
        c.status=r.status(); return ConvocationView.of(convocations.saveAndFlush(c));
    }
    List<LineupView> lineup(UUID id) { findMatch(id); return lineups.findByMatchIdOrderByJerseyNumber(id).stream().map(LineupView::of).toList(); }
    @Transactional List<LineupView> lineup(UUID id, List<LineupRequest> r) {
        MatchFixture m=activeMatch(id); if(!m.convocationPublished) throw new ConflictException("Publish convocations before setting lineup");
        if(r.size()>11) throw new IllegalArgumentException("A lineup has at most eleven players");
        if(r.stream().map(LineupRequest::playerId).distinct().count()!=r.size() || r.stream().map(LineupRequest::jerseyNumber).distinct().count()!=r.size()) throw new IllegalArgumentException("Duplicate player or jersey number");
        if(r.stream().filter(LineupRequest::captain).count()>1 || r.stream().filter(LineupRequest::goalkeeper).count()>1) throw new IllegalArgumentException("At most one captain and goalkeeper");
        Set<UUID> roster=new HashSet<>(convocations.findByMatchIdOrderByPlayerId(id).stream().filter(c -> c.status!=ConvocationStatus.UNAVAILABLE).map(c -> c.playerId).toList());
        if(r.stream().anyMatch(slot -> !roster.contains(slot.playerId()))) throw new ConflictException("Lineup players must be convoked and available");
        lineups.deleteByMatchId(id); lineups.flush();
        List<LineupSlot> slots=r.stream().map(req -> { LineupSlot s=new LineupSlot(); s.matchId=id; s.playerId=req.playerId(); s.jerseyNumber=req.jerseyNumber(); s.x=req.x(); s.y=req.y(); s.goalkeeper=req.goalkeeper(); s.captain=req.captain(); return s; }).toList();
        // Touch the aggregate version so concurrent lineup replacements cannot silently overwrite each other.
        entityManager.lock(m,LockModeType.OPTIMISTIC_FORCE_INCREMENT);
        return lineups.saveAllAndFlush(slots).stream().map(LineupView::of).toList();
    }
    @Transactional MatchView result(UUID id, ResultRequest r) {
        MatchFixture m=activeMatch(id);
        if(performances.findByMatchIdOrderByPlayerId(id).stream().mapToInt(p->p.goals).sum()>(m.home ? r.scoreHome() : r.scoreAway())) throw new IllegalArgumentException("Recorded player goals exceed team score");
        m.scoreHome=r.scoreHome(); m.scoreAway=r.scoreAway(); m.status=MatchStatus.COMPLETED;
        matches.saveAndFlush(m); events.publish("match.finished",Map.of("matchId",id,"teamId",m.teamId,"scoreHome",m.scoreHome,"scoreAway",m.scoreAway)); return MatchView.of(m);
    }
    @Transactional MatchView cancel(UUID id) { MatchFixture m=activeMatch(id); m.status=MatchStatus.CANCELLED; return MatchView.of(matches.saveAndFlush(m)); }
    List<PerformanceView> performances(UUID id) { findMatch(id); return performances.findByMatchIdOrderByPlayerId(id).stream().map(PerformanceView::of).toList(); }
    @Transactional List<PerformanceView> performances(UUID id,List<PerformanceRequest> request) {
        MatchFixture m=findMatch(id); if(m.status==MatchStatus.CANCELLED) throw new ConflictException("Match is cancelled");
        if(request.stream().map(PerformanceRequest::playerId).distinct().count()!=request.size()) throw new IllegalArgumentException("Duplicate player performance");
        Set<UUID> roster=new HashSet<>(convocations.findByMatchIdOrderByPlayerId(id).stream().map(c->c.playerId).toList());
        if(request.stream().anyMatch(p->!roster.contains(p.playerId()))) throw new ConflictException("Performance player must be convoked");
        int matchMinutes=(int)java.time.Duration.between(m.startsAt,m.endsAt).toMinutes();
        if(request.stream().anyMatch(p->p.minutesPlayed()>matchMinutes)) throw new IllegalArgumentException("Playing time exceeds match duration");
        if(m.status==MatchStatus.COMPLETED && request.stream().mapToInt(PerformanceRequest::goals).sum()>(m.home ? m.scoreHome : m.scoreAway)) throw new IllegalArgumentException("Player goals exceed team score");
        performances.deleteByMatchId(id); performances.flush(); entityManager.lock(m,LockModeType.OPTIMISTIC_FORCE_INCREMENT);
        return performances.saveAllAndFlush(request.stream().map(p->{ MatchPerformance x=new MatchPerformance(); x.matchId=id; x.playerId=p.playerId(); x.goals=p.goals(); x.minutesPlayed=p.minutesPlayed(); return x; }).toList()).stream().map(PerformanceView::of).toList();
    }
    @Transactional MatchView formation(UUID id,FormationRequest r) {
        MatchFixture m=activeMatch(id); int players=Arrays.stream(r.formation().split("-")).mapToInt(Integer::parseInt).sum();
        if(players<4 || players>10) throw new IllegalArgumentException("Formation must describe four to ten outfield players");
        m.formation=r.formation(); return MatchView.of(matches.saveAndFlush(m));
    }
    private TrainingSession findSession(UUID id) { return sessions.findById(id).orElseThrow(() -> new NotFoundException("Training session not found")); }
    private TrainingSession activeSession(UUID id) { TrainingSession s=findSession(id); if(s.status!=SessionStatus.SCHEDULED) throw new ConflictException("Session is not scheduled"); return s; }
    private MatchFixture findMatch(UUID id) { return matches.findById(id).orElseThrow(() -> new NotFoundException("Match not found")); }
    private MatchFixture activeMatch(UUID id) { MatchFixture m=findMatch(id); if(m.status!=MatchStatus.SCHEDULED) throw new ConflictException("Match is not scheduled"); return m; }
    private void ensureAvailable(UUID teamId, Instant from, Instant until) {
        tenants.lockCurrentTenant();
        if(sessions.countOverlap(teamId,from,until)>0 || matches.countOverlap(teamId,from,until)>0) throw new ConflictException("Team already has a session or match during this time");
    }
    private void ensureAvailableExcept(UUID teamId,Instant from,Instant until,UUID exceptId) {
        tenants.lockCurrentTenant();
        if(sessions.countOverlapExcept(teamId,from,until,exceptId)>0 || matches.countOverlapExcept(teamId,from,until,exceptId)>0) throw new ConflictException("Team already has a session or match during this time");
    }
    private static void checkVersion(long current,long expected) { if(current!=expected) throw new ConflictException("Schedule changed; reload before editing"); }
    private static void window(Instant from, Instant until) { if(from==null || until==null || !until.isAfter(from)) throw new IllegalArgumentException("endsAt/until must be after startsAt/from"); }
    private static Pageable page(int page,int size) { if(page<0 || size<1 || size>100) throw new IllegalArgumentException("page must be nonnegative and size between 1 and 100"); return PageRequest.of(page,size); }
}

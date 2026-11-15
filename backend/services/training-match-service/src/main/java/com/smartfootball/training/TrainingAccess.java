package com.smartfootball.training;

import com.smartfootball.common.api.NotFoundException;
import com.smartfootball.common.security.AccessControl;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component("trainingAccess")
public class TrainingAccess {
    private final TrainingSessionRepository sessions;
    private final MatchFixtureRepository matches;
    private final AccessControl access;
    public TrainingAccess(TrainingSessionRepository sessions, MatchFixtureRepository matches, AccessControl access) {
        this.sessions=sessions; this.matches=matches; this.access=access;
    }
    public boolean session(UUID id) { return access.canAccessTeam(sessions.findById(id).orElseThrow(() -> new NotFoundException("Training session not found")).teamId); }
    public boolean fixture(UUID id) { return access.canAccessTeam(matches.findById(id).orElseThrow(() -> new NotFoundException("Match not found")).teamId); }
}

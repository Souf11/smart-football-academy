package com.smartfootball.video;

import com.smartfootball.common.security.AccessControl;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component("videoAccess")
public class VideoAccess {
    private final VideoRepository videos;
    private final AnalysisJobRepository jobs;
    private final AccessControl access;
    public VideoAccess(VideoRepository videos, AnalysisJobRepository jobs, AccessControl access) {
        this.videos = videos; this.jobs = jobs; this.access = access;
    }
    public boolean team(UUID teamId) { return access.isStaff() && access.canAccessTeam(teamId); }
    public boolean video(UUID id) { return videos.findById(id).map(v -> team(v.teamId)).orElse(access.isAdmin()); }
    public boolean job(UUID id) { return jobs.findById(id).map(j -> team(j.teamId)).orElse(access.isAdmin()); }
}

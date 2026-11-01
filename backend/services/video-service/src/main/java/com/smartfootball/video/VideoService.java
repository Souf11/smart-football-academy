package com.smartfootball.video;

import com.smartfootball.common.security.Actor;
import com.smartfootball.common.web.PageBounds;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class VideoService {
    private final VideoRepository repository;

    VideoService(VideoRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public VideoResponse create(CreateVideoRequest request, Actor actor) {
        actor.requireRole("COACH");
        actor.requireTeam(request.teamId());
        return VideoResponse.from(repository.save(new VideoMetadata(request)));
    }

    public PagedResponse<VideoResponse> list(UUID teamId, int page, int size, Actor actor) {
        actor.requireRole("COACH", "ANALYST");
        actor.requireTeam(teamId);
        PageBounds.validate(page, size);
        return PagedResponse.from(repository.findByTeamId(teamId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id")))
                .map(VideoResponse::from));
    }
}

package com.smartfootball.analytics;

import com.smartfootball.common.security.Actor;
import com.smartfootball.common.web.PageBounds;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class AnalyticsService {
    private final MetricRepository repository;

    AnalyticsService(MetricRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public MetricResponse create(CreateMetricRequest request, Actor actor) {
        actor.requireRole("ANALYST");
        actor.requireTeam(request.teamId());
        return MetricResponse.from(repository.save(new TeamMetric(request)));
    }

    public PagedResponse<MetricResponse> list(UUID teamId, int page, int size, Actor actor) {
        actor.requireRole("COACH", "ANALYST");
        actor.requireTeam(teamId);
        PageBounds.validate(page, size);
        return PagedResponse.from(repository.findByTeamId(teamId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "recordedAt", "id")))
                .map(MetricResponse::from));
    }
}

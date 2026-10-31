CREATE TABLE scheduled_activities (
    id UUID PRIMARY KEY,
    activity_type VARCHAR(16) NOT NULL CHECK (activity_type IN ('TRAINING', 'MATCH')),
    team_id UUID NOT NULL,
    title VARCHAR(140) NOT NULL,
    starts_at TIMESTAMP WITH TIME ZONE NOT NULL,
    duration_minutes INTEGER NOT NULL CHECK (duration_minutes BETWEEN 1 AND 600),
    location VARCHAR(160) NOT NULL,
    opponent VARCHAR(140),
    CHECK (activity_type <> 'MATCH' OR (opponent IS NOT NULL AND length(trim(opponent)) > 0))
);

CREATE INDEX scheduled_activities_team_type_start_idx
    ON scheduled_activities (team_id, activity_type, starts_at DESC);

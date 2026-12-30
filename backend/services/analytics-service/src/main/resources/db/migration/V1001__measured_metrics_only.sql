-- A metric the pipeline could not measure is stored as NULL instead of a placeholder.
ALTER TABLE player_report ALTER COLUMN distance_km DROP NOT NULL;
ALTER TABLE player_report ALTER COLUMN sprints DROP NOT NULL;
ALTER TABLE player_report ALTER COLUMN top_speed_kmh DROP NOT NULL;
ALTER TABLE player_report ALTER COLUMN passes DROP NOT NULL;
ALTER TABLE player_report ALTER COLUMN shots DROP NOT NULL;
ALTER TABLE player_report ALTER COLUMN team_possession_pct DROP NOT NULL;

ALTER TABLE player_report ADD COLUMN avg_speed_kmh DOUBLE PRECISION CHECK (avg_speed_kmh >= 0);
ALTER TABLE player_report ADD COLUMN high_intensity_km DOUBLE PRECISION CHECK (high_intensity_km >= 0);
ALTER TABLE player_report ADD COLUMN observed_seconds DOUBLE PRECISION CHECK (observed_seconds >= 0);
ALTER TABLE player_report ADD COLUMN team_group VARCHAR(1) CHECK (team_group IN ('A', 'B'));
ALTER TABLE player_report ADD COLUMN shirt_colour VARCHAR(7);
ALTER TABLE player_report ADD COLUMN thumbnail VARCHAR(20000);
-- Position in the picture over time; read on its own because it is large.
ALTER TABLE player_report ADD COLUMN track_json TEXT;

ALTER TABLE analysis_run ADD COLUMN calibrated BOOLEAN;
ALTER TABLE analysis_run ADD COLUMN video_seconds DOUBLE PRECISION CHECK (video_seconds >= 0);
ALTER TABLE analysis_run ADD COLUMN analysed_seconds DOUBLE PRECISION CHECK (analysed_seconds >= 0);

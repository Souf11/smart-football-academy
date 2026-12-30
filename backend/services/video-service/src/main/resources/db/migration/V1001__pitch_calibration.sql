-- Pitch corners marked by the coach, used to convert the picture to metres.
ALTER TABLE video_asset ADD COLUMN calibration_json VARCHAR(2000);

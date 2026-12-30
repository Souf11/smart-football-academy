package com.smartfootball.video;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import jakarta.persistence.*;

@Converter
class CalibrationConverter implements AttributeConverter<VideoDtos.Calibration, String> {
    private static final ObjectMapper JSON = new ObjectMapper();
    @Override public String convertToDatabaseColumn(VideoDtos.Calibration value) {
        try { return value == null ? null : JSON.writeValueAsString(value); }
        catch (JacksonException ex) { throw new IllegalArgumentException("Invalid calibration", ex); }
    }
    @Override public VideoDtos.Calibration convertToEntityAttribute(String value) {
        try { return value == null ? null : JSON.readValue(value, VideoDtos.Calibration.class); }
        catch (JacksonException ex) { throw new IllegalStateException("Stored calibration is invalid", ex); }
    }
}

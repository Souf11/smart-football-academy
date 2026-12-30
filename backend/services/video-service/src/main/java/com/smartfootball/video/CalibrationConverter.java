package com.smartfootball.video;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.*;

@Converter
class CalibrationConverter implements AttributeConverter<VideoDtos.Calibration, String> {
    private static final ObjectMapper JSON = new ObjectMapper();
    @Override public String convertToDatabaseColumn(VideoDtos.Calibration value) {
        try { return value == null ? null : JSON.writeValueAsString(value); }
        catch (JsonProcessingException ex) { throw new IllegalArgumentException("Invalid calibration", ex); }
    }
    @Override public VideoDtos.Calibration convertToEntityAttribute(String value) {
        try { return value == null ? null : JSON.readValue(value, VideoDtos.Calibration.class); }
        catch (JsonProcessingException ex) { throw new IllegalStateException("Stored calibration is invalid", ex); }
    }
}

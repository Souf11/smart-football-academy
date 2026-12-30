package com.smartfootball.video;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.*;

class CalibrationConverterTest {
    private final CalibrationConverter converter = new CalibrationConverter();
    /** Text exactly as rows written before the Jackson 3 upgrade hold it. */
    private static final String STORED = "{\"atSeconds\":1.5,\"area\":\"FULL\",\"lengthM\":100.0,\"widthM\":64.0,\"points\":"
            + "[{\"x\":0.1,\"y\":0.1},{\"x\":0.9,\"y\":0.1},{\"x\":0.95,\"y\":0.9},{\"x\":0.05,\"y\":0.9}]}";

    @Test void readsExistingRowsAndWritesThemBackUnchangedInMeaning() {
        var calibration = converter.convertToEntityAttribute(STORED);
        assertThat(calibration.area()).isEqualTo("FULL");
        assertThat(calibration.points()).hasSize(4);
        assertThat(converter.convertToEntityAttribute(converter.convertToDatabaseColumn(calibration))).isEqualTo(calibration);
    }
    @Test void acceptsMissingCalibrationsAndReportsCorruptOnes() {
        assertThat(converter.convertToEntityAttribute(null)).isNull();
        assertThat(converter.convertToDatabaseColumn(null)).isNull();
        for (String corrupt : List.of("{\"atSeconds\":", "[1]"))
            assertThatThrownBy(() -> converter.convertToEntityAttribute(corrupt)).isInstanceOf(IllegalStateException.class);
    }
}

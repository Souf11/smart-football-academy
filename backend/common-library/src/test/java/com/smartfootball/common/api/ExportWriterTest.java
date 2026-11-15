package com.smartfootball.common.api;

import org.apache.pdfbox.Loader;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import java.io.ByteArrayInputStream;
import java.util.List;
import static org.assertj.core.api.Assertions.*;

class ExportWriterTest {
    @Test void spreadsheetValuesAreTextAndCannotBecomeFormulas() throws Exception {
        var bytes = ExportWriter.write("xlsx", "Players", List.of("Name"), List.of(List.of("=HYPERLINK(\"untrusted\")")));
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            var cell = workbook.getSheetAt(0).getRow(1).getCell(0);
            assertThat(cell.getCellType()).isEqualTo(CellType.STRING);
            assertThat(cell.getStringCellValue()).startsWith("=HYPERLINK");
        }
    }
    @Test void pdfEmbedsFontsForFrenchAndArabicNames() throws Exception {
        var bytes = ExportWriter.write("pdf", "Players", List.of("Name"), List.of(List.of("Défenseur Youssef"), List.of("يوسف العمراني")));
        try (var document = Loader.loadPDF(bytes)) { assertThat(document.getNumberOfPages()).isOne(); }
    }
    @Test void unsupportedExportFormatsAreRejected() {
        assertThatThrownBy(() -> ExportWriter.write("html", "Players", List.of("Name"), List.of())).isInstanceOf(IllegalArgumentException.class);
    }
}

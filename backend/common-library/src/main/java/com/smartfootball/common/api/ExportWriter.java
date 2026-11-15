package com.smartfootball.common.api;

import com.ibm.icu.text.ArabicShaping;
import com.ibm.icu.text.Bidi;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import java.io.*;
import java.util.*;

/** Real XLSX cells and embedded Unicode PDF fonts; untrusted values are never spreadsheet formulas. */
public final class ExportWriter {
    private ExportWriter() {}
    public static byte[] write(String format, String title, List<String> columns, List<List<String>> rows) {
        if (!Set.of("pdf", "xlsx").contains(format)) throw new IllegalArgumentException("Choose pdf or xlsx.");
        if (rows.size() > 5000) throw new IllegalArgumentException("Narrow the export to at most 5,000 records.");
        try { return format.equals("pdf") ? pdf(title, columns, rows) : excel(title, columns, rows); }
        catch (IOException e) { throw new IllegalStateException("The export could not be generated.", e); }
    }
    private static byte[] excel(String title, List<String> columns, List<List<String>> rows) throws IOException {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Academy");
            var header = sheet.createRow(0);
            var style = workbook.createCellStyle(); var font = workbook.createFont(); font.setBold(true); style.setFont(font);
            for (int i = 0; i < columns.size(); i++) { var cell = header.createCell(i); cell.setCellValue(columns.get(i)); cell.setCellStyle(style); sheet.setColumnWidth(i, 24 * 256); }
            int number = 1;
            for (var values : rows) {
                var row = sheet.createRow(number++);
                for (int i = 0; i < values.size(); i++) row.createCell(i).setCellValue(Objects.requireNonNullElse(values.get(i), ""));
            }
            sheet.createFreezePane(0, 1);
            if (!rows.isEmpty()) sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(0, rows.size(), 0, columns.size() - 1));
            workbook.getProperties().getCoreProperties().setTitle(title); workbook.write(output); return output.toByteArray();
        }
    }
    private static byte[] pdf(String title, List<String> columns, List<List<String>> rows) throws IOException {
        try (var document = new PDDocument(); var output = new ByteArrayOutputStream();
                var latinFile = ExportWriter.class.getResourceAsStream("/fonts/NotoSans-Regular.ttf");
                var arabicFile = ExportWriter.class.getResourceAsStream("/fonts/NotoSansArabic-Regular.ttf")) {
            if (latinFile == null || arabicFile == null) throw new IOException("Export fonts are unavailable.");
            PDType0Font latin = PDType0Font.load(document, latinFile), arabic = PDType0Font.load(document, arabicFile);
            List<String> lines = new ArrayList<>(); lines.add(title); lines.add("Records: " + rows.size()); lines.add("");
            for (int rowNumber = 0; rowNumber < rows.size(); rowNumber++) {
                var row = rows.get(rowNumber); lines.add("Record " + (rowNumber + 1));
                for (int i = 0; i < columns.size(); i++) {
                    String value = i < row.size() ? Objects.requireNonNullElse(row.get(i), "") : "";
                    String line = columns.get(i) + ": " + value.replaceAll("[\\p{Cntrl}]", " ");
                    while (line.length() > 95) { lines.add(line.substring(0, 95)); line = line.substring(95); }
                    lines.add(line);
                }
                lines.add("");
            }
            for (int offset = 0; offset < lines.size(); offset += 48) {
                PDPage page = new PDPage(PDRectangle.A4); document.addPage(page);
                try (var stream = new PDPageContentStream(document, page)) {
                    stream.beginText(); stream.newLineAtOffset(36, 800); stream.setLeading(15);
                    for (String line : lines.subList(offset, Math.min(offset + 48, lines.size()))) {
                        String display = line;
                        if (line.codePoints().anyMatch(c -> c >= 0x600 && c <= 0x6ff)) {
                            try { var bidi = new Bidi(new ArabicShaping(ArabicShaping.LETTERS_SHAPE).shape(line), Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT); display = bidi.writeReordered(Bidi.DO_MIRRORING); }
                            catch (com.ibm.icu.text.ArabicShapingException e) { throw new IOException("Arabic text could not be shaped.", e); }
                        }
                        PDFont current = null; StringBuilder run = new StringBuilder();
                        for (int cp : display.codePoints().toArray()) {
                            String character = new String(Character.toChars(cp));
                            PDType0Font selected;
                            try { latin.encode(character); selected = latin; }
                            catch (IllegalArgumentException missing) {
                                try { arabic.encode(character); selected = arabic; }
                                catch (IllegalArgumentException unsupported) { throw new IllegalArgumentException("The PDF font does not support character U+" + Integer.toHexString(cp) + ". Choose XLSX for this export."); }
                            }
                            if (current != null && current != selected) { stream.setFont(current, 10); stream.showText(run.toString()); run.setLength(0); }
                            current = selected; run.appendCodePoint(cp);
                        }
                        if (current != null) { stream.setFont(current, 10); stream.showText(run.toString()); }
                        stream.newLine();
                    }
                    stream.endText();
                }
            }
            document.getDocumentInformation().setTitle(title); document.save(output); return output.toByteArray();
        }
    }
}

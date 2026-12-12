package com.fastexplorer.excelcache;

import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExcelTextExtractorTest {
    @TempDir
    Path temp;

    @Test
    void detectsOleMagicAsOle2() throws Exception {
        Path fakeXlsx = temp.resolve("legacy.xlsx");
        try (HSSFWorkbook wb = new HSSFWorkbook();
             OutputStream out = Files.newOutputStream(fakeXlsx)) {
            Sheet sheet = wb.createSheet("Report");
            Row row = sheet.createRow(0);
            row.createCell(0).setCellValue("LegacyValue");
            wb.write(out);
        }
        assertEquals(ExcelTextExtractor.Kind.OLE2, ExcelTextExtractor.detect(fakeXlsx));
        Path out = temp.resolve("legacy.xlsx.txt");
        ExcelTextExtractor.extractTo(fakeXlsx, out);
        String text = Files.readString(out, StandardCharsets.UTF_8);
        assertTrue(text.contains("LegacyValue"), text);
        assertTrue(text.contains("Report"), text);
    }
}

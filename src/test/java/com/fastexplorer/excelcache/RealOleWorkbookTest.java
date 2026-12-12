package com.fastexplorer.excelcache;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RealOleWorkbookTest {
    private static final Path SAMPLE = Path.of(
            "C:/Users/n-sug.INSPIRON5515/Desktop/HAL/月次提出書類/old/2023/202307/202307_HAL/【作業報告書（派遣）】菅原_202307.xlsx");

    static boolean present() {
        return Files.isRegularFile(SAMPLE);
    }

    @Test
    @EnabledIf("present")
    void passwordProtectedOleIsSkippedCleanly() throws Exception {
        assertEquals(ExcelTextExtractor.Kind.OLE2, ExcelTextExtractor.detect(SAMPLE));
        assertTrue(ExcelTextExtractor.isOleEncrypted(SAMPLE));
        Path out = Files.createTempFile("ole", ".txt");
        try {
            IOException error = assertThrows(IOException.class, () -> ExcelTextExtractor.extractTo(SAMPLE, out));
            assertTrue(error.getMessage().contains("Password-protected"), error.getMessage());
        } finally {
            Files.deleteIfExists(out);
        }
    }
}

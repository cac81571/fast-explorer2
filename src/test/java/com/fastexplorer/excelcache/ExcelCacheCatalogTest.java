package com.fastexplorer.excelcache;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExcelCacheCatalogTest {
    @TempDir
    Path temp;

    @Test
    void findCoveringPrefersLongestDoneRoot() {
        try (ExcelCacheCatalog catalog = ExcelCacheCatalog.inMemory("excel-covering" + System.nanoTime())) {
            catalog.save(new ExcelCacheRecord(
                    "/share", "\\\\server\\share", ExcelCacheRecord.Status.DONE,
                    1_000, 2_000, 1, 1, 100, 0, ""));
            catalog.save(new ExcelCacheRecord(
                    "/share/docs", "\\\\server\\share\\docs", ExcelCacheRecord.Status.DONE,
                    3_000, 4_000, 2, 3, 200, 0, ""));
            catalog.save(new ExcelCacheRecord(
                    "/share/running", "\\\\server\\share\\running", ExcelCacheRecord.Status.RUNNING,
                    5_000, 0, 1, 0, 10, 0, ""));

            assertEquals("/share/docs", catalog.findCovering("/share/docs/a", true).orElseThrow().rootKey());
            assertEquals("/share", catalog.findCovering("/share/other", true).orElseThrow().rootKey());
            // RUNNING child is ignored when doneOnly; ancestor DONE root still covers the path.
            assertEquals("/share", catalog.findCovering("/share/running", true).orElseThrow().rootKey());
            assertEquals("/share/running", catalog.findCovering("/share/running", false).orElseThrow().rootKey());
            assertTrue(catalog.findCovering("/nowhere", true).isEmpty());
        }
    }

    @Test
    void upsertsFileMappingAndDeletesRoot() {
        Path database = temp.resolve("excel-meta");
        try (ExcelCacheCatalog catalog = ExcelCacheCatalog.open(database)) {
            catalog.save(new ExcelCacheRecord(
                    "/data", "D:\\data", ExcelCacheRecord.Status.DONE,
                    1, 2, 1, 1, 50, 0, ""));
            catalog.upsertFile(new ExcelFileRecord(
                    "/data/a.xlsx", "/data", "local/d/data/a.xlsx.txt", 10, 20, 30));
            assertEquals("local/d/data/a.xlsx.txt", catalog.findByTextRel("local/d/data/a.xlsx.txt").orElseThrow().textRel());
            catalog.delete("/data");
            assertTrue(catalog.find("/data").isEmpty());
            assertTrue(catalog.findFile("/data/a.xlsx").isEmpty());
        }
    }
}

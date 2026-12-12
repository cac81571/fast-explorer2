package com.fastexplorer.excelcache;

import com.fastexplorer.search.NameFilter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExcelFolderConverterTest {
    @TempDir
    Path temp;

    @Test
    void convertsWorkbookUnderFolder() throws Exception {
        Path root = temp.resolve("docs");
        Files.createDirectories(root);
        Path workbook = root.resolve("book.xlsx");
        writeMinimalWorkbook(workbook, "CacheMe");
        Path cacheRoot = temp.resolve("excelcache");
        try (ExcelCacheCatalog catalog = ExcelCacheCatalog.inMemory("excel-conv" + System.nanoTime())) {
            ExcelFolderConverter converter = new ExcelFolderConverter(catalog, cacheRoot);
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<ExcelCacheRecord> last = new AtomicReference<>();
            converter.setListener(record -> {
                last.set(record);
                if (record.status() != ExcelCacheRecord.Status.RUNNING) {
                    done.countDown();
                }
            });
            assertTrue(converter.start(root, NameFilter.all()));
            assertTrue(done.await(10, TimeUnit.SECONDS));
            ExcelCacheRecord finished = last.get();
            assertEquals(ExcelCacheRecord.Status.DONE, finished.status());
            assertEquals(1, finished.excelCount());
            Path text = ExcelCachePaths.resolveTextFile(cacheRoot, workbook.toString());
            assertTrue(Files.isRegularFile(text));
            assertTrue(Files.readString(text, StandardCharsets.UTF_8).contains("CacheMe"));
            converter.shutdown();
        }
    }

    private static void writeMinimalWorkbook(Path path, String shared) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            put(zip, "[Content_Types].xml", """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                      <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                      <Default Extension="xml" ContentType="application/xml"/>
                      <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                      <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                      <Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>
                    </Types>
                    """);
            put(zip, "_rels/.rels", """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                    </Relationships>
                    """);
            put(zip, "xl/workbook.xml", """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                              xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                      <sheets><sheet name="Sheet1" sheetId="1" r:id="rId1"/></sheets>
                    </workbook>
                    """);
            put(zip, "xl/_rels/workbook.xml.rels", """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                    </Relationships>
                    """);
            put(zip, "xl/sharedStrings.xml", """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="1" uniqueCount="1">
                      <si><t>%s</t></si>
                    </sst>
                    """.formatted(shared));
            put(zip, "xl/worksheets/sheet1.xml", """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                      <sheetData><row r="1"><c r="A1" t="s"><v>0</v></c></row></sheetData>
                    </worksheet>
                    """);
        }
        Files.write(path, bytes.toByteArray());
    }

    private static void put(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}

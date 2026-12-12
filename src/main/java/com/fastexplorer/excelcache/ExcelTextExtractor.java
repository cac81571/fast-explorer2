package com.fastexplorer.excelcache;

import org.apache.poi.EncryptedDocumentException;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.poifs.filesystem.DirectoryEntry;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Converts Excel workbooks to local text. OOXML ({@code .xlsx}) uses the lightweight ZIP/XML
 * path; legacy OLE compound documents (real {@code .xls}, or {@code .xlsx} with an OLE header)
 * are read via Apache POI. Password-protected workbooks are skipped with a clear error.
 */
public final class ExcelTextExtractor {
    private static final byte[] OLE_MAGIC = {
            (byte) 0xD0, (byte) 0xCF, (byte) 0x11, (byte) 0xE0,
            (byte) 0xA1, (byte) 0xB1, (byte) 0x1A, (byte) 0xE1
    };

    public enum Kind {
        OOXML,
        OLE2,
        EMPTY,
        UNKNOWN
    }

    private ExcelTextExtractor() {
    }

    public static Kind detect(Path workbook) throws IOException {
        if (workbook == null || !Files.isRegularFile(workbook)) {
            return Kind.UNKNOWN;
        }
        long size = Files.size(workbook);
        if (size <= 0) {
            return Kind.EMPTY;
        }
        byte[] header = new byte[8];
        try (InputStream in = Files.newInputStream(workbook)) {
            int read = in.read(header);
            if (read < 2) {
                return Kind.UNKNOWN;
            }
            if (header[0] == 'P' && header[1] == 'K') {
                return Kind.OOXML;
            }
            if (read >= 8 && startsWith(header, OLE_MAGIC)) {
                return Kind.OLE2;
            }
            return Kind.UNKNOWN;
        }
    }

    public static void extractTo(Path workbook, Path destination) throws IOException {
        Kind kind = detect(workbook);
        switch (kind) {
            case OOXML -> {
                try {
                    XlsxTextExtractor.extractTo(workbook, destination);
                } catch (java.util.zip.ZipException e) {
                    extractWithPoi(workbook, destination);
                }
            }
            case OLE2 -> {
                if (isOleEncrypted(workbook)) {
                    throw new IOException("Password-protected workbook");
                }
                extractWithPoi(workbook, destination);
            }
            case EMPTY -> throw new IOException("Workbook is empty");
            case UNKNOWN -> throw new IOException("Not a supported Excel workbook (expected .xlsx/.xls)");
        }
    }

    static boolean isOleEncrypted(Path workbook) throws IOException {
        try (InputStream in = Files.newInputStream(workbook);
             POIFSFileSystem fs = new POIFSFileSystem(in)) {
            DirectoryEntry root = fs.getRoot();
            return root.hasEntry("EncryptedPackage") || root.hasEntry("EncryptionInfo");
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    static void extractWithPoi(Path workbook, Path destination) throws IOException {
        Path parent = destination.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = destination.resolveSibling(destination.getFileName() + ".part-" + System.nanoTime());
        try {
            byte[] bytes = Files.readAllBytes(workbook);
            try (Workbook wb = openWorkbook(bytes);
                 Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                DataFormatter formatter = new DataFormatter(Locale.ROOT);
                int sheets = wb.getNumberOfSheets();
                if (sheets == 0) {
                    writer.write("(no sheets)\n");
                }
                for (int i = 0; i < sheets; i++) {
                    if (i > 0) {
                        writer.write('\n');
                    }
                    Sheet sheet = wb.getSheetAt(i);
                    String name = sheet.getSheetName();
                    writer.write("=== Sheet: ");
                    writer.write(name == null ? ("Sheet" + (i + 1)) : name);
                    writer.write(" ===\n");
                    writeSheet(sheet, formatter, writer);
                }
            }
            try {
                Files.move(temp, destination, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(temp, destination, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (EncryptedDocumentException e) {
            try {
                Files.deleteIfExists(temp);
            } catch (IOException ignored) {
                // Best effort.
            }
            throw new IOException("Password-protected workbook", e);
        } catch (IOException e) {
            try {
                Files.deleteIfExists(temp);
            } catch (IOException ignored) {
                // Best effort.
            }
            throw e;
        } catch (RuntimeException e) {
            try {
                Files.deleteIfExists(temp);
            } catch (IOException ignored) {
                // Best effort.
            }
            throw new IOException("Cannot read workbook: " + e.getMessage(), e);
        }
    }

    private static Workbook openWorkbook(byte[] bytes) throws IOException {
        try {
            return new HSSFWorkbook(new ByteArrayInputStream(bytes));
        } catch (IOException | RuntimeException ignored) {
            // Not a classic BIFF workbook; try the generic factory next.
        }
        try {
            return WorkbookFactory.create(new ByteArrayInputStream(bytes));
        } catch (EncryptedDocumentException e) {
            throw e;
        }
    }

    private static void writeSheet(Sheet sheet, DataFormatter formatter, Writer writer) throws IOException {
        int first = sheet.getFirstRowNum();
        int last = sheet.getLastRowNum();
        for (int r = first; r <= last; r++) {
            Row row = sheet.getRow(r);
            if (row == null) {
                writer.write('\n');
                continue;
            }
            short firstCell = row.getFirstCellNum();
            short lastCell = row.getLastCellNum();
            if (firstCell < 0 || lastCell < 0) {
                writer.write('\n');
                continue;
            }
            for (int c = 0; c < lastCell; c++) {
                if (c > 0) {
                    writer.write('\t');
                }
                if (c < firstCell) {
                    continue;
                }
                Cell cell = row.getCell(c);
                if (cell == null) {
                    continue;
                }
                writer.write(escapeCell(formatter.formatCellValue(cell)));
            }
            writer.write('\n');
        }
    }

    private static String escapeCell(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        return text.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ');
    }

    private static boolean startsWith(byte[] header, byte[] magic) {
        for (int i = 0; i < magic.length; i++) {
            if (header[i] != magic[i]) {
                return false;
            }
        }
        return true;
    }
}

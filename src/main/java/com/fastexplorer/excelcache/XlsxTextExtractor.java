package com.fastexplorer.excelcache;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Extracts cell text from an Office Open XML workbook ({@code .xlsx} / {@code .xlsm}) into a
 * sheet-delimited TSV suitable for ripgrep. No Apache POI dependency.
 */
public final class XlsxTextExtractor {
    private XlsxTextExtractor() {
    }

    public static void extractTo(Path workbook, Path destination) throws IOException {
        if (workbook == null || destination == null) {
            throw new IllegalArgumentException("workbook/destination");
        }
        Path parent = destination.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = destination.resolveSibling(destination.getFileName() + ".part-" + System.nanoTime());
        try {
            try (ZipFile zip = new ZipFile(workbook.toFile());
                 Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                List<String> shared = readSharedStrings(zip);
                Map<String, String> sheets = readWorkbookSheets(zip);
                boolean first = true;
                for (Map.Entry<String, String> sheet : sheets.entrySet()) {
                    if (!first) {
                        writer.write("\n");
                    }
                    first = false;
                    writer.write("=== Sheet: ");
                    writer.write(sheet.getKey());
                    writer.write(" ===\n");
                    writeSheet(zip, sheet.getValue(), shared, writer);
                }
                if (sheets.isEmpty()) {
                    writer.write("(no sheets)\n");
                }
            }
            try {
                Files.move(temp, destination, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(temp, destination, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            try {
                Files.deleteIfExists(temp);
            } catch (IOException ignored) {
                // Best effort.
            }
            throw e;
        } catch (XMLStreamException e) {
            try {
                Files.deleteIfExists(temp);
            } catch (IOException ignored) {
                // Best effort.
            }
            throw new IOException("Cannot parse workbook XML: " + e.getMessage(), e);
        }
    }

    private static List<String> readSharedStrings(ZipFile zip) throws IOException, XMLStreamException {
        ZipEntry entry = zip.getEntry("xl/sharedStrings.xml");
        if (entry == null) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        try (InputStream in = zip.getInputStream(entry)) {
            XMLStreamReader reader = xmlFactory().createXMLStreamReader(in);
            StringBuilder current = null;
            boolean inT = false;
            while (reader.hasNext()) {
                int event = reader.next();
                if (event == XMLStreamConstants.START_ELEMENT) {
                    String local = reader.getLocalName();
                    if ("si".equals(local)) {
                        current = new StringBuilder();
                    } else if ("t".equals(local) && current != null) {
                        inT = true;
                    }
                } else if (event == XMLStreamConstants.CHARACTERS || event == XMLStreamConstants.CDATA) {
                    if (inT && current != null) {
                        current.append(reader.getText());
                    }
                } else if (event == XMLStreamConstants.END_ELEMENT) {
                    String local = reader.getLocalName();
                    if ("t".equals(local)) {
                        inT = false;
                    } else if ("si".equals(local) && current != null) {
                        values.add(current.toString());
                        current = null;
                    }
                }
            }
            reader.close();
        }
        return values;
    }

    private static Map<String, String> readWorkbookSheets(ZipFile zip) throws IOException, XMLStreamException {
        ZipEntry workbook = zip.getEntry("xl/workbook.xml");
        if (workbook == null) {
            return Map.of();
        }
        Map<String, String> relIdToName = new LinkedHashMap<>();
        try (InputStream in = zip.getInputStream(workbook)) {
            XMLStreamReader reader = xmlFactory().createXMLStreamReader(in);
            while (reader.hasNext()) {
                int event = reader.next();
                if (event != XMLStreamConstants.START_ELEMENT || !"sheet".equals(reader.getLocalName())) {
                    continue;
                }
                String name = attr(reader, "name");
                String rid = attr(reader, "id");
                if (name != null && rid != null) {
                    relIdToName.put(rid, name);
                }
            }
            reader.close();
        }
        Map<String, String> relTargets = readRelationships(zip, "xl/_rels/workbook.xml.rels");
        Map<String, String> ordered = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : relIdToName.entrySet()) {
            String target = relTargets.get(entry.getKey());
            if (target == null || target.isBlank()) {
                continue;
            }
            String path = normalizeZipPath("xl", target);
            ordered.put(entry.getValue(), path);
        }
        return ordered;
    }

    private static Map<String, String> readRelationships(ZipFile zip, String entryName)
            throws IOException, XMLStreamException {
        ZipEntry entry = zip.getEntry(entryName);
        if (entry == null) {
            return Map.of();
        }
        Map<String, String> map = new HashMap<>();
        try (InputStream in = zip.getInputStream(entry)) {
            XMLStreamReader reader = xmlFactory().createXMLStreamReader(in);
            while (reader.hasNext()) {
                int event = reader.next();
                if (event != XMLStreamConstants.START_ELEMENT || !"Relationship".equals(reader.getLocalName())) {
                    continue;
                }
                String id = attr(reader, "Id");
                String target = attr(reader, "Target");
                if (id != null && target != null) {
                    map.put(id, target);
                }
            }
            reader.close();
        }
        return map;
    }

    private static void writeSheet(ZipFile zip, String sheetPath, List<String> shared, Writer writer)
            throws IOException, XMLStreamException {
        ZipEntry entry = zip.getEntry(sheetPath);
        if (entry == null) {
            writer.write("(missing sheet)\n");
            return;
        }
        try (InputStream in = zip.getInputStream(entry)) {
            XMLStreamReader reader = xmlFactory().createXMLStreamReader(in);
            int nextCol = 0;
            StringBuilder line = null;
            String cellType = null;
            String cellRef = null;
            boolean inV = false;
            boolean inT = false;
            boolean inIs = false;
            StringBuilder value = null;
            while (reader.hasNext()) {
                int event = reader.next();
                if (event == XMLStreamConstants.START_ELEMENT) {
                    String local = reader.getLocalName();
                    switch (local) {
                        case "row" -> {
                            flushRow(writer, line);
                            line = new StringBuilder();
                            nextCol = 0;
                        }
                        case "c" -> {
                            cellType = attr(reader, "t");
                            cellRef = attr(reader, "r");
                            value = new StringBuilder();
                            inV = false;
                            inT = false;
                            inIs = false;
                        }
                        case "v" -> {
                            inV = true;
                            if (value == null) {
                                value = new StringBuilder();
                            }
                        }
                        case "is" -> inIs = true;
                        case "t" -> {
                            if (inIs) {
                                inT = true;
                                if (value == null) {
                                    value = new StringBuilder();
                                }
                            }
                        }
                        default -> {
                        }
                    }
                } else if (event == XMLStreamConstants.CHARACTERS || event == XMLStreamConstants.CDATA) {
                    if ((inV || inT) && value != null) {
                        value.append(reader.getText());
                    }
                } else if (event == XMLStreamConstants.END_ELEMENT) {
                    String local = reader.getLocalName();
                    switch (local) {
                        case "v" -> inV = false;
                        case "t" -> inT = false;
                        case "is" -> inIs = false;
                        case "c" -> {
                            if (line == null) {
                                line = new StringBuilder();
                                nextCol = 0;
                            }
                            int col = columnIndex(cellRef, nextCol);
                            while (nextCol < col) {
                                if (nextCol > 0) {
                                    line.append('\t');
                                }
                                nextCol++;
                            }
                            if (nextCol > 0) {
                                line.append('\t');
                            }
                            String text = resolveCell(cellType, value == null ? "" : value.toString(), shared);
                            line.append(escapeCell(text));
                            nextCol = col + 1;
                            cellType = null;
                            cellRef = null;
                            value = null;
                        }
                        case "row" -> {
                            flushRow(writer, line);
                            line = null;
                        }
                        default -> {
                        }
                    }
                }
            }
            flushRow(writer, line);
            reader.close();
        }
    }

    private static void flushRow(Writer writer, StringBuilder line) throws IOException {
        if (line == null) {
            return;
        }
        writer.write(line.toString());
        writer.write('\n');
    }

    private static String resolveCell(String type, String raw, List<String> shared) {
        if (raw == null) {
            return "";
        }
        if ("s".equals(type)) {
            int index = parseInt(raw.trim(), -1);
            if (index >= 0 && index < shared.size()) {
                return shared.get(index);
            }
            return raw;
        }
        if ("b".equals(type)) {
            return "1".equals(raw.trim()) || "true".equalsIgnoreCase(raw.trim()) ? "TRUE" : "FALSE";
        }
        if ("inlineStr".equals(type) || "str".equals(type)) {
            return raw;
        }
        return raw;
    }

    private static String escapeCell(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        return text.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ');
    }

    private static int columnIndex(String cellRef, int fallback) {
        if (cellRef == null || cellRef.isBlank()) {
            return fallback;
        }
        int i = 0;
        int col = 0;
        while (i < cellRef.length()) {
            char c = cellRef.charAt(i);
            if (c < 'A' || c > 'Z') {
                if (c >= 'a' && c <= 'z') {
                    col = col * 26 + (c - 'a' + 1);
                    i++;
                    continue;
                }
                break;
            }
            col = col * 26 + (c - 'A' + 1);
            i++;
        }
        return col <= 0 ? fallback : col - 1;
    }

    private static String attr(XMLStreamReader reader, String localName) {
        for (int i = 0; i < reader.getAttributeCount(); i++) {
            if (localName.equals(reader.getAttributeLocalName(i))) {
                return reader.getAttributeValue(i);
            }
        }
        return null;
    }

    private static int parseInt(String text, int fallback) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String normalizeZipPath(String baseDir, String target) {
        String value = target.replace('\\', '/');
        while (value.startsWith("./")) {
            value = value.substring(2);
        }
        if (value.startsWith("/")) {
            value = value.substring(1);
        }
        if (value.toLowerCase(Locale.ROOT).startsWith("xl/")) {
            return value;
        }
        return baseDir + "/" + value;
    }

    private static XMLInputFactory xmlFactory() {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        return factory;
    }
}

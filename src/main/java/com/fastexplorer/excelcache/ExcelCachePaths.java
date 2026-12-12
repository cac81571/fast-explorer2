package com.fastexplorer.excelcache;

import com.fastexplorer.filecache.FileCachePaths;

import java.nio.file.Path;
import java.util.Locale;

/**
 * Maps a source workbook (or folder) onto a path under the Excel text-cache root.
 * Workbooks become {@code *.xlsx.txt}; folders keep the mirrored directory layout.
 */
public final class ExcelCachePaths {
    private ExcelCachePaths() {
    }

    public static Path resolveTextFile(Path cacheRoot, String sourcePath) {
        Path mirrored = FileCachePaths.resolve(cacheRoot, sourcePath);
        String name = mirrored.getFileName() == null ? "workbook" : mirrored.getFileName().toString();
        Path parent = mirrored.getParent();
        String textName = name.toLowerCase(Locale.ROOT).endsWith(".txt") ? name : name + ".txt";
        return parent == null ? cacheRoot.resolve(textName) : parent.resolve(textName);
    }

    public static Path resolveDirectory(Path cacheRoot, String sourcePath) {
        return FileCachePaths.resolve(cacheRoot, sourcePath);
    }

    public static String relativeKey(Path cacheRoot, Path absolute) {
        Path root = cacheRoot.toAbsolutePath().normalize();
        Path file = absolute.toAbsolutePath().normalize();
        Path relative = root.relativize(file);
        return relative.toString().replace('\\', '/');
    }

    public static boolean isExcelWorkbook(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return false;
        }
        String lower = fileName.toLowerCase(Locale.ROOT);
        return lower.endsWith(".xlsx")
                || lower.endsWith(".xlsm")
                || lower.endsWith(".xltx")
                || lower.endsWith(".xltm")
                || lower.endsWith(".xls");
    }
}

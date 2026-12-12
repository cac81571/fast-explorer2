package com.fastexplorer.excelcache;

import java.util.Objects;

/** One folder root whose Excel files were converted to local text. */
public record ExcelCacheRecord(
        String rootKey,
        String displayPath,
        Status status,
        long startedAt,
        long finishedAt,
        int folderCount,
        int excelCount,
        long durationMs,
        int errorCount,
        String message
) {
    public enum Status {
        RUNNING,
        DONE,
        CANCELLED,
        ERROR
    }

    public ExcelCacheRecord {
        Objects.requireNonNull(rootKey, "rootKey");
        Objects.requireNonNull(displayPath, "displayPath");
        Objects.requireNonNull(status, "status");
        if (message == null) {
            message = "";
        }
    }

    public ExcelCacheRecord withProgress(int folders, int excelFiles, int errors, long durationMs) {
        return new ExcelCacheRecord(
                rootKey, displayPath, Status.RUNNING, startedAt, 0,
                folders, excelFiles, durationMs, errors, message);
    }
}

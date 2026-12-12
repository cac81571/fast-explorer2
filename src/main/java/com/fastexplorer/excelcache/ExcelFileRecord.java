package com.fastexplorer.excelcache;

import java.util.Objects;

/** Mapping from one source workbook to its local text cache file. */
public record ExcelFileRecord(
        String sourceKey,
        String rootKey,
        String textRel,
        long sourceSize,
        long sourceMtime,
        long convertedAt
) {
    public ExcelFileRecord {
        Objects.requireNonNull(sourceKey, "sourceKey");
        Objects.requireNonNull(rootKey, "rootKey");
        Objects.requireNonNull(textRel, "textRel");
    }
}

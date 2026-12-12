package com.fastexplorer.excelcache;

import java.nio.file.Path;
import java.util.Objects;

/** One ripgrep match inside a cached Excel text file. */
public record ExcelGrepHit(Path originalPath, Path cachePath, int line, String text) {
    public ExcelGrepHit {
        Objects.requireNonNull(cachePath, "cachePath");
        if (text == null) {
            text = "";
        }
    }
}

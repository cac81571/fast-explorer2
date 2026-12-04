package com.fastexplorer.grep;

import java.nio.file.Path;

/** One ripgrep match line. */
public record GrepHit(Path path, int line, String text) {
}

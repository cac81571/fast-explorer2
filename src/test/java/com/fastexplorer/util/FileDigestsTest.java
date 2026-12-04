package com.fastexplorer.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FileDigestsTest {
    @TempDir
    Path temp;

    @Test
    void sha1MatchesKnownDigest() throws Exception {
        Path file = temp.resolve("sample.txt");
        Files.writeString(file, "abc", StandardCharsets.UTF_8);
        // echo -n abc | sha1sum
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", FileDigests.sha1Hex(file, () -> false));
    }

    @Test
    void sha1EmptyFile() throws Exception {
        Path file = temp.resolve("empty.bin");
        Files.write(file, new byte[0]);
        assertEquals("da39a3ee5e6b4b0d3255bfef95601890afd80709", FileDigests.sha1Hex(file, () -> false));
    }

    @Test
    void sha1HonoursCancel() throws Exception {
        Path file = temp.resolve("big.bin");
        Files.write(file, new byte[256 * 1024]);
        AtomicBoolean cancelled = new AtomicBoolean(true);
        assertThrows(CancellationException.class, () -> FileDigests.sha1Hex(file, cancelled::get));
    }
}

package com.fastexplorer.history;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InputHistoryTest {
    @TempDir
    Path temp;

    @Test
    void newestFirstAndCaseInsensitiveDedupe() {
        try (InputHistory history = InputHistory.inMemory("hist" + System.nanoTime(), 50)) {
            history.remember(InputHistory.Bucket.PATH, "D:\\Data");
            history.remember(InputHistory.Bucket.PATH, "\\\\server\\share");
            history.remember(InputHistory.Bucket.PATH, "d:\\data");
            assertEquals(List.of("d:\\data", "\\\\server\\share"), history.list(InputHistory.Bucket.PATH));
        }
    }

    @Test
    void dropsOldestBeyondTheLimit() {
        try (InputHistory history = InputHistory.inMemory("cap" + System.nanoTime(), 2)) {
            history.remember(InputHistory.Bucket.SEARCH, "one");
            history.remember(InputHistory.Bucket.SEARCH, "two");
            history.remember(InputHistory.Bucket.SEARCH, "three");
            assertEquals(List.of("three", "two"), history.list(InputHistory.Bucket.SEARCH));
        }
    }

    @Test
    void deleteAndClearDoNotAffectOtherBuckets() {
        try (InputHistory history = InputHistory.inMemory("del" + System.nanoTime(), 50)) {
            history.remember(InputHistory.Bucket.SEARCH, "alpha");
            history.remember(InputHistory.Bucket.EXTENSION, "txt, md");
            assertTrue(history.delete(InputHistory.Bucket.SEARCH, "ALPHA"));
            assertFalse(history.delete(InputHistory.Bucket.SEARCH, "missing"));
            assertTrue(history.list(InputHistory.Bucket.SEARCH).isEmpty());
            assertEquals(List.of("txt, md"), history.list(InputHistory.Bucket.EXTENSION));
            history.clear(InputHistory.Bucket.EXTENSION);
            assertTrue(history.list(InputHistory.Bucket.EXTENSION).isEmpty());
        }
    }

    @Test
    void persistsAcrossReopen(@TempDir Path dir) {
        Path database = dir.resolve("history");
        try (InputHistory history = InputHistory.open(database, 50)) {
            history.remember(InputHistory.Bucket.PATH, "\\\\server\\share\\docs");
            history.remember(InputHistory.Bucket.EXTENSION, ".TXT");
        }
        try (InputHistory reopened = InputHistory.open(database, 50)) {
            assertEquals(List.of("\\\\server\\share\\docs"), reopened.list(InputHistory.Bucket.PATH));
            assertEquals(List.of(".TXT"), reopened.list(InputHistory.Bucket.EXTENSION));
            reopened.clearAll();
            assertTrue(reopened.list(InputHistory.Bucket.PATH).isEmpty());
        }
    }

    @Test
    void newestStaysFirstAfterReopenEvenWithLegacyNanoTimestamps(@TempDir Path dir) throws Exception {
        Path database = dir.resolve("legacy-history");
        String path = database.toAbsolutePath().normalize().toString().replace('\\', '/');
        String url = "jdbc:h2:file:" + path + ";DB_CLOSE_ON_EXIT=FALSE;AUTO_SERVER=FALSE";
        Class.forName("org.h2.Driver");
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS input_history (
                        bucket VARCHAR(32) NOT NULL,
                        entry_value VARCHAR(4096) NOT NULL,
                        used_at BIGINT NOT NULL,
                        PRIMARY KEY (bucket, entry_value)
                    )
                    """);
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO input_history (bucket, entry_value, used_at) VALUES (?, ?, ?)")) {
                insert.setString(1, InputHistory.Bucket.PATH.name());
                insert.setString(2, "old-first");
                insert.setLong(3, 50_000_000_000_000L);
                insert.executeUpdate();
                insert.setString(2, "old-second");
                insert.setLong(3, 40_000_000_000_000L);
                insert.executeUpdate();
            }
        }

        try (InputHistory history = InputHistory.open(database, 50)) {
            history.remember(InputHistory.Bucket.PATH, "brand-new");
            assertEquals(List.of("brand-new", "old-first", "old-second"), history.list(InputHistory.Bucket.PATH));
        }
        try (InputHistory reopened = InputHistory.open(database, 50)) {
            reopened.remember(InputHistory.Bucket.PATH, "after-restart");
            assertEquals(
                    List.of("after-restart", "brand-new", "old-first", "old-second"),
                    reopened.list(InputHistory.Bucket.PATH));
        }
    }
}

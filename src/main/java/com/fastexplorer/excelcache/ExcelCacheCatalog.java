package com.fastexplorer.excelcache;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Catalog of Excel-to-text conversion roots and per-file mappings. */
public final class ExcelCacheCatalog implements AutoCloseable {
    private final Object lock = new Object();
    private Connection connection;

    private ExcelCacheCatalog(String url) {
        try {
            Class.forName("org.h2.Driver");
            this.connection = DriverManager.getConnection(url, "sa", "");
            try (Statement statement = connection.createStatement()) {
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS excel_root (
                            root_key VARCHAR(4096) PRIMARY KEY,
                            display_path VARCHAR(4096) NOT NULL,
                            status VARCHAR(16) NOT NULL,
                            started_at BIGINT NOT NULL,
                            finished_at BIGINT NOT NULL,
                            folder_count INT NOT NULL,
                            excel_count INT NOT NULL,
                            duration_ms BIGINT NOT NULL,
                            error_count INT NOT NULL,
                            message VARCHAR(1024) NOT NULL
                        )
                        """);
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS excel_file (
                            source_key VARCHAR(4096) PRIMARY KEY,
                            root_key VARCHAR(4096) NOT NULL,
                            text_rel VARCHAR(4096) NOT NULL,
                            source_size BIGINT NOT NULL,
                            source_mtime BIGINT NOT NULL,
                            converted_at BIGINT NOT NULL
                        )
                        """);
                statement.execute("CREATE INDEX IF NOT EXISTS idx_excel_file_root ON excel_file(root_key)");
                statement.execute("CREATE INDEX IF NOT EXISTS idx_excel_file_text ON excel_file(text_rel)");
            }
        } catch (SQLException | ClassNotFoundException e) {
            throw new IllegalStateException("Cannot open Excel cache catalog", e);
        }
    }

    public static ExcelCacheCatalog open(java.nio.file.Path databaseFile) {
        java.nio.file.Path parent = databaseFile.getParent();
        if (parent != null) {
            try {
                java.nio.file.Files.createDirectories(parent);
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
        }
        String path = databaseFile.toAbsolutePath().normalize().toString().replace('\\', '/');
        return new ExcelCacheCatalog("jdbc:h2:file:" + path + ";DB_CLOSE_ON_EXIT=FALSE;AUTO_SERVER=FALSE");
    }

    public static ExcelCacheCatalog inMemory(String name) {
        String safe = name.replaceAll("[^A-Za-z0-9_]", "_");
        return new ExcelCacheCatalog("jdbc:h2:mem:" + safe + ";DB_CLOSE_DELAY=-1");
    }

    public void save(ExcelCacheRecord record) {
        synchronized (lock) {
            try {
                connection.setAutoCommit(false);
                try (PreparedStatement delete = connection.prepareStatement(
                        "DELETE FROM excel_root WHERE root_key = ?")) {
                    delete.setString(1, record.rootKey());
                    delete.executeUpdate();
                }
                try (PreparedStatement insert = connection.prepareStatement("""
                        INSERT INTO excel_root (
                            root_key, display_path, status, started_at, finished_at,
                            folder_count, excel_count, duration_ms, error_count, message)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """)) {
                    insert.setString(1, record.rootKey());
                    insert.setString(2, record.displayPath());
                    insert.setString(3, record.status().name());
                    insert.setLong(4, record.startedAt());
                    insert.setLong(5, record.finishedAt());
                    insert.setInt(6, record.folderCount());
                    insert.setInt(7, record.excelCount());
                    insert.setLong(8, record.durationMs());
                    insert.setInt(9, record.errorCount());
                    insert.setString(10, record.message());
                    insert.executeUpdate();
                }
                connection.commit();
            } catch (SQLException e) {
                rollback();
                throw new IllegalStateException(e);
            } finally {
                enableAutoCommit();
            }
        }
    }

    public void upsertFile(ExcelFileRecord record) {
        synchronized (lock) {
            try {
                connection.setAutoCommit(false);
                try (PreparedStatement delete = connection.prepareStatement(
                        "DELETE FROM excel_file WHERE source_key = ?")) {
                    delete.setString(1, record.sourceKey());
                    delete.executeUpdate();
                }
                try (PreparedStatement insert = connection.prepareStatement("""
                        INSERT INTO excel_file (
                            source_key, root_key, text_rel, source_size, source_mtime, converted_at)
                        VALUES (?, ?, ?, ?, ?, ?)
                        """)) {
                    insert.setString(1, record.sourceKey());
                    insert.setString(2, record.rootKey());
                    insert.setString(3, record.textRel());
                    insert.setLong(4, record.sourceSize());
                    insert.setLong(5, record.sourceMtime());
                    insert.setLong(6, record.convertedAt());
                    insert.executeUpdate();
                }
                connection.commit();
            } catch (SQLException e) {
                rollback();
                throw new IllegalStateException(e);
            } finally {
                enableAutoCommit();
            }
        }
    }

    public Optional<ExcelCacheRecord> find(String rootKey) {
        synchronized (lock) {
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT * FROM excel_root WHERE root_key = ?")) {
                ps.setString(1, rootKey);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(readRoot(rs)) : Optional.empty();
                }
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    /**
     * Best conversion root that covers {@code pathKey}. Prefers the longest root key,
     * then the newest finished time. When {@code doneOnly} is true, only DONE roots qualify.
     */
    public Optional<ExcelCacheRecord> findCovering(String pathKey, boolean doneOnly) {
        if (pathKey == null || pathKey.isBlank()) {
            return Optional.empty();
        }
        ExcelCacheRecord best = null;
        for (ExcelCacheRecord record : list()) {
            if (doneOnly && record.status() != ExcelCacheRecord.Status.DONE) {
                continue;
            }
            if (!covers(record.rootKey(), pathKey)) {
                continue;
            }
            if (best == null
                    || record.rootKey().length() > best.rootKey().length()
                    || (record.rootKey().length() == best.rootKey().length()
                    && createdAt(record) > createdAt(best))) {
                best = record;
            }
        }
        return Optional.ofNullable(best);
    }

    static boolean covers(String rootKey, String pathKey) {
        return pathKey.equals(rootKey) || pathKey.startsWith(rootKey + "/");
    }

    public static long createdAt(ExcelCacheRecord record) {
        if (record == null) {
            return 0;
        }
        if (record.finishedAt() > 0) {
            return record.finishedAt();
        }
        return record.startedAt();
    }

    public List<ExcelCacheRecord> list() {
        synchronized (lock) {
            try (Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("""
                         SELECT * FROM excel_root
                         ORDER BY CASE status WHEN 'RUNNING' THEN 0 ELSE 1 END, started_at DESC
                         """)) {
                List<ExcelCacheRecord> rows = new ArrayList<>();
                while (rs.next()) {
                    rows.add(readRoot(rs));
                }
                return rows;
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    public Optional<ExcelFileRecord> findFile(String sourceKey) {
        synchronized (lock) {
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT * FROM excel_file WHERE source_key = ?")) {
                ps.setString(1, sourceKey);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(readFile(rs)) : Optional.empty();
                }
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    public Optional<ExcelFileRecord> findByTextRel(String textRel) {
        if (textRel == null || textRel.isBlank()) {
            return Optional.empty();
        }
        String normalized = textRel.replace('\\', '/');
        synchronized (lock) {
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT * FROM excel_file WHERE text_rel = ?")) {
                ps.setString(1, normalized);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(readFile(rs)) : Optional.empty();
                }
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    public List<ExcelFileRecord> listFiles(String rootKey) {
        synchronized (lock) {
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT * FROM excel_file WHERE root_key = ? ORDER BY source_key")) {
                ps.setString(1, rootKey);
                try (ResultSet rs = ps.executeQuery()) {
                    List<ExcelFileRecord> rows = new ArrayList<>();
                    while (rs.next()) {
                        rows.add(readFile(rs));
                    }
                    return rows;
                }
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    public void delete(String rootKey) {
        synchronized (lock) {
            try {
                connection.setAutoCommit(false);
                try (PreparedStatement files = connection.prepareStatement(
                        "DELETE FROM excel_file WHERE root_key = ?");
                     PreparedStatement root = connection.prepareStatement(
                             "DELETE FROM excel_root WHERE root_key = ?")) {
                    files.setString(1, rootKey);
                    files.executeUpdate();
                    root.setString(1, rootKey);
                    root.executeUpdate();
                }
                connection.commit();
            } catch (SQLException e) {
                rollback();
                throw new IllegalStateException(e);
            } finally {
                enableAutoCommit();
            }
        }
    }

    private static ExcelCacheRecord readRoot(ResultSet rs) throws SQLException {
        ExcelCacheRecord.Status status;
        try {
            status = ExcelCacheRecord.Status.valueOf(rs.getString("status"));
        } catch (IllegalArgumentException e) {
            status = ExcelCacheRecord.Status.ERROR;
        }
        return new ExcelCacheRecord(
                rs.getString("root_key"),
                rs.getString("display_path"),
                status,
                rs.getLong("started_at"),
                rs.getLong("finished_at"),
                rs.getInt("folder_count"),
                rs.getInt("excel_count"),
                rs.getLong("duration_ms"),
                rs.getInt("error_count"),
                rs.getString("message"));
    }

    private static ExcelFileRecord readFile(ResultSet rs) throws SQLException {
        return new ExcelFileRecord(
                rs.getString("source_key"),
                rs.getString("root_key"),
                rs.getString("text_rel"),
                rs.getLong("source_size"),
                rs.getLong("source_mtime"),
                rs.getLong("converted_at"));
    }

    private void rollback() {
        try {
            if (connection != null) {
                connection.rollback();
            }
        } catch (SQLException ignored) {
            // The original error is reported by the caller.
        }
    }

    private void enableAutoCommit() {
        try {
            if (connection != null) {
                connection.setAutoCommit(true);
            }
        } catch (SQLException ignored) {
            // The next call reports a real failure.
        }
    }

    @Override
    public void close() {
        synchronized (lock) {
            if (connection == null) {
                return;
            }
            try {
                connection.close();
            } catch (SQLException ignored) {
                // Shutdown.
            } finally {
                connection = null;
            }
        }
    }
}

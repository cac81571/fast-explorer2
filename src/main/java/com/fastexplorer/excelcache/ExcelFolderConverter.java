package com.fastexplorer.excelcache;

import com.fastexplorer.search.NameFilter;
import com.fastexplorer.util.PathStrings;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Walks one folder tree and converts Excel workbooks to local text files for ripgrep.
 * Overlapping roots are refused while a job is running.
 */
public final class ExcelFolderConverter {
    private static final Logger LOG = Logger.getLogger("fastexplorer");
    private static final long PROGRESS_INTERVAL_MS = 250L;

    private final ExcelCacheCatalog catalog;
    private final Path cacheRoot;
    private final ExecutorService worker;
    private final ConcurrentHashMap<String, Job> running = new ConcurrentHashMap<>();
    private volatile Consumer<ExcelCacheRecord> listener = record -> {
    };

    public ExcelFolderConverter(ExcelCacheCatalog catalog, Path cacheRoot) {
        this(catalog, cacheRoot, Executors.newFixedThreadPool(1, runnable -> {
            Thread thread = new Thread(runnable, "fast-explorer-excelcache");
            thread.setDaemon(true);
            return thread;
        }));
    }

    ExcelFolderConverter(ExcelCacheCatalog catalog, Path cacheRoot, ExecutorService worker) {
        this.catalog = catalog;
        this.cacheRoot = cacheRoot;
        this.worker = worker;
    }

    public Path cacheRoot() {
        return cacheRoot;
    }

    public void setListener(Consumer<ExcelCacheRecord> listener) {
        this.listener = listener == null ? record -> {
        } : listener;
    }

    public boolean start(Path root, NameFilter names) {
        NameFilter filter = names == null ? NameFilter.all() : names;
        String key = PathStrings.cacheKey(root);
        if (overlapsRunning(key)) {
            return false;
        }
        Job job = new Job();
        if (running.putIfAbsent(key, job) != null) {
            return false;
        }
        if (overlapsOther(key)) {
            running.remove(key, job);
            return false;
        }
        worker.submit(() -> {
            try {
                walk(root, key, job, filter);
            } finally {
                running.remove(key, job);
            }
        });
        return true;
    }

    public boolean hasRunning() {
        return !running.isEmpty();
    }

    public void cancel(String rootKey) {
        Job job = running.get(rootKey);
        if (job != null) {
            job.cancelled = true;
        }
    }

    public void cancelAll() {
        for (Job job : running.values()) {
            job.cancelled = true;
        }
    }

    public void shutdown() {
        cancelAll();
        worker.shutdownNow();
    }

    /** Deletes catalog rows and removes cached text files for the root. */
    public void deleteRoot(String rootKey) {
        for (ExcelFileRecord file : catalog.listFiles(rootKey)) {
            Path text = cacheRoot.resolve(file.textRel().replace('\\', '/'));
            try {
                Files.deleteIfExists(text);
            } catch (IOException e) {
                LOG.log(Level.FINE, "Could not delete Excel text cache: " + text, e);
            }
        }
        catalog.delete(rootKey);
    }

    static boolean overlaps(String left, String right) {
        if (left.equals(right)) {
            return true;
        }
        String leftPrefix = left.endsWith("/") ? left : left + "/";
        String rightPrefix = right.endsWith("/") ? right : right + "/";
        return left.startsWith(rightPrefix) || right.startsWith(leftPrefix);
    }

    private boolean overlapsRunning(String key) {
        for (String active : running.keySet()) {
            if (overlaps(key, active)) {
                return true;
            }
        }
        return false;
    }

    private boolean overlapsOther(String key) {
        for (var entry : running.entrySet()) {
            if (!entry.getKey().equals(key) && overlaps(key, entry.getKey())) {
                return true;
            }
        }
        return false;
    }

    private void walk(Path root, String rootKey, Job job, NameFilter names) {
        long started = System.currentTimeMillis();
        int folders = 0;
        int excelFiles = 0;
        int errors = 0;
        long[] lastProgressAt = {0L};
        try {
            Files.createDirectories(cacheRoot);
        } catch (IOException e) {
            publish(record(root, rootKey, ExcelCacheRecord.Status.ERROR, started, System.currentTimeMillis(),
                    0, 0, 0, 1, e.getMessage() == null ? "" : e.getMessage()));
            return;
        }
        publish(record(root, rootKey, ExcelCacheRecord.Status.RUNNING, started, 0, 0, 0, 0, 0, ""));
        ArrayDeque<Path> queue = new ArrayDeque<>();
        queue.add(root);
        Set<String> seen = new HashSet<>();
        while (!queue.isEmpty()) {
            if (job.cancelled) {
                publish(record(root, rootKey, ExcelCacheRecord.Status.CANCELLED, started, System.currentTimeMillis(),
                        folders, excelFiles, System.currentTimeMillis() - started, errors, ""));
                return;
            }
            Path dir = queue.removeFirst();
            String dirKey = PathStrings.cacheKey(dir);
            if (!seen.add(dirKey)) {
                continue;
            }
            folders++;
            String relative = NameFilter.relative(rootKey, dirKey);
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
                for (Path child : stream) {
                    if (job.cancelled) {
                        publish(record(root, rootKey, ExcelCacheRecord.Status.CANCELLED, started,
                                System.currentTimeMillis(), folders, excelFiles,
                                System.currentTimeMillis() - started, errors, ""));
                        return;
                    }
                    String name = child.getFileName() == null ? "" : child.getFileName().toString();
                    BasicFileAttributes attrs;
                    try {
                        attrs = Files.readAttributes(child, BasicFileAttributes.class);
                    } catch (IOException e) {
                        errors++;
                        continue;
                    }
                    if (attrs.isDirectory()) {
                        if (names.excludesDirectory(relative, name)) {
                            continue;
                        }
                        queue.addLast(child);
                        continue;
                    }
                    if (!attrs.isRegularFile() || !ExcelCachePaths.isExcelWorkbook(name)) {
                        continue;
                    }
                    try {
                        if (convertOne(rootKey, child, attrs)) {
                            excelFiles++;
                        }
                    } catch (IOException | RuntimeException e) {
                        errors++;
                        String detail = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                        String lower = detail.toLowerCase(java.util.Locale.ROOT);
                        if (e instanceof java.util.zip.ZipException
                                || lower.contains("password-protected")
                                || lower.contains("not a supported")
                                || lower.contains("empty")) {
                            LOG.log(Level.WARNING, "Excel convert skipped: " + child.getFileName() + " — " + detail);
                        } else {
                            LOG.log(Level.WARNING, "Excel convert failed: " + child.getFileName() + " — " + detail);
                        }
                    }
                    publishProgress(record(root, rootKey, ExcelCacheRecord.Status.RUNNING, started, 0,
                            folders, excelFiles, System.currentTimeMillis() - started, errors, ""), lastProgressAt);
                }
            } catch (IOException e) {
                errors++;
                if (dir.equals(root)) {
                    publish(record(root, rootKey, ExcelCacheRecord.Status.ERROR, started, System.currentTimeMillis(),
                            folders, excelFiles, System.currentTimeMillis() - started, errors,
                            e.getMessage() == null ? "" : e.getMessage()));
                    return;
                }
            }
            publishProgress(record(root, rootKey, ExcelCacheRecord.Status.RUNNING, started, 0,
                    folders, excelFiles, System.currentTimeMillis() - started, errors, ""), lastProgressAt);
        }
        String doneMessage = errors == 0
                ? ""
                : errors + " file(s) skipped (password-protected, corrupt, or unsupported)";
        publish(record(root, rootKey, ExcelCacheRecord.Status.DONE, started, System.currentTimeMillis(),
                folders, excelFiles, System.currentTimeMillis() - started, errors, doneMessage));
    }

    private boolean convertOne(String rootKey, Path source, BasicFileAttributes attrs) throws IOException {
        String sourceKey = PathStrings.cacheKey(source);
        long size = attrs.size();
        long mtime = attrs.lastModifiedTime().toMillis();
        Path textPath = ExcelCachePaths.resolveTextFile(cacheRoot, source.toString());
        String textRel = ExcelCachePaths.relativeKey(cacheRoot, textPath);
        ExcelFileRecord existing = catalog.findFile(sourceKey).orElse(null);
        if (existing != null
                && existing.sourceSize() == size
                && existing.sourceMtime() == mtime
                && existing.textRel().equals(textRel)
                && Files.isRegularFile(textPath)) {
            return true;
        }
        ExcelTextExtractor.extractTo(source, textPath);
        catalog.upsertFile(new ExcelFileRecord(
                sourceKey, rootKey, textRel, size, mtime, System.currentTimeMillis()));
        return true;
    }

    private void publishProgress(ExcelCacheRecord record, long[] lastProgressAt) {
        long now = System.currentTimeMillis();
        if (now - lastProgressAt[0] < PROGRESS_INTERVAL_MS) {
            return;
        }
        lastProgressAt[0] = now;
        publish(record);
    }

    private void publish(ExcelCacheRecord record) {
        catalog.save(record);
        listener.accept(record);
    }

    private static ExcelCacheRecord record(
            Path root,
            String rootKey,
            ExcelCacheRecord.Status status,
            long started,
            long finished,
            int folders,
            int excelFiles,
            long duration,
            int errors,
            String message
    ) {
        return new ExcelCacheRecord(
                rootKey, root.toString(), status, started, finished, folders, excelFiles, duration, errors, message);
    }

    private static final class Job {
        private volatile boolean cancelled;
    }
}

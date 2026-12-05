package com.fastexplorer.grep;

import com.fastexplorer.model.EntryKind;
import com.fastexplorer.search.ExtensionFilter;
import com.fastexplorer.search.NameFilter;
import com.fastexplorer.util.ListedPaths;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Runs external {@code rg --json} and streams match hits.
 * Include / exclude / extension filters match the filename search semantics via globs plus a
 * post-filter ({@link NameFilter} and {@link ExtensionFilter}).
 */
public final class RipgrepRunner {
    public record Options(
            String executable,
            String pattern,
            boolean regex,
            Path root,
            boolean subfolders,
            List<String> extensions,
            List<String> excludeExtensions,
            List<String> includeFiles,
            List<String> excludeFiles,
            List<String> includeDirs,
            List<String> excludeDirs,
            /** Always-excluded folder names; {@code null} means {@link NameFilter#DEFAULT_EXCLUDED_DIRECTORIES}. */
            List<String> alwaysExcludeDirs,
            int maxResults
    ) {
    }

    private RipgrepRunner() {
    }

    public static String resolveExecutable(String configured) {
        if (configured == null || configured.isBlank()) {
            return "rg";
        }
        return configured.trim();
    }

    public static List<String> buildCommand(Options options) {
        if (options == null) {
            throw new IllegalArgumentException("options");
        }
        if (options.pattern() == null || options.pattern().isBlank()) {
            throw new IllegalArgumentException("pattern");
        }
        if (options.root() == null) {
            throw new IllegalArgumentException("root");
        }
        List<String> command = new ArrayList<>();
        command.add(resolveExecutable(options.executable()));
        command.add("--json");
        command.add("--color");
        command.add("never");
        if (!options.regex()) {
            command.add("-F");
        }
        if (!options.subfolders()) {
            command.add("--max-depth");
            command.add("1");
        }
        boolean hasExtensions = options.extensions() != null && !options.extensions().isEmpty();
        if (hasExtensions) {
            for (String ext : options.extensions()) {
                addGlob(command, extensionGlob(ext));
            }
        } else {
            addGlobs(command, options.includeFiles(), false);
        }
        if (options.excludeExtensions() != null) {
            for (String ext : options.excludeExtensions()) {
                String glob = extensionGlob(ext);
                if (!glob.isEmpty()) {
                    addGlob(command, "!" + glob);
                }
            }
        }
        addGlobs(command, options.excludeFiles(), true);
        addDirIncludeGlobs(command, options.includeDirs());
        addDirExcludeGlobs(command, NameFilter.mergeExcludedDirectories(
                options.excludeDirs(),
                options.alwaysExcludeDirs() != null
                        ? options.alwaysExcludeDirs()
                        : NameFilter.DEFAULT_EXCLUDED_DIRECTORIES));
        command.add("--");
        command.add(options.pattern());
        command.add(options.root().toString());
        return List.copyOf(command);
    }

    /**
     * Parses one stdout line from {@code rg --json}. Only {@code type=match} events become hits.
     */
    public static Optional<GrepHit> parseJsonLine(String line) {
        if (line == null || line.isBlank()) {
            return Optional.empty();
        }
        if (!line.contains("\"type\":\"match\"")) {
            return Optional.empty();
        }
        String pathText = extractAfterKey(line, "\"path\"", "\"text\"");
        Integer lineNumber = extractIntAfter(line, "\"line_number\":");
        String content = extractAfterKey(line, "\"lines\"", "\"text\"");
        if (pathText == null || pathText.isBlank() || lineNumber == null || content == null) {
            return Optional.empty();
        }
        if (content.endsWith("\n") || content.endsWith("\r")) {
            content = content.stripTrailing();
        }
        return Optional.of(new GrepHit(Path.of(pathText), lineNumber, content));
    }

    /** Whether a hit passes include/exclude/extension rules relative to {@code root}. */
    public static boolean acceptsHit(
            GrepHit hit,
            Path root,
            NameFilter names,
            ExtensionFilter extensions
    ) {
        if (hit == null || hit.path() == null) {
            return false;
        }
        String name = ListedPaths.fileName(hit.path());
        if (extensions != null && !extensions.accepts(name, EntryKind.FILE)) {
            return false;
        }
        if (names == null) {
            return true;
        }
        String relativeParent = relativeParent(root, hit.path());
        return names.accepts(relativeParent, name, EntryKind.FILE);
    }

    /**
     * Runs ripgrep until completion, cancel, or {@code maxResults}. Returns whether the result
     * cap truncated the run.
     */
    public static boolean run(
            Options options,
            BooleanSupplier cancelled,
            Consumer<GrepHit> onHit,
            Process[] processHolder
    ) throws IOException, InterruptedException {
        List<String> command = buildCommand(options);
        String executable = command.get(0);
        Path asPath = Path.of(executable);
        boolean looksAbsolute = asPath.isAbsolute()
                || executable.indexOf('/') >= 0
                || executable.indexOf('\\') >= 0;
        if (looksAbsolute && !Files.isRegularFile(asPath)) {
            throw new IOException("ripgrep not found: " + executable);
        }
        NameFilter names = NameFilter.parse(
                joinTokens(options.includeFiles()),
                joinTokens(options.excludeFiles()),
                joinTokens(options.includeDirs()),
                joinTokens(options.excludeDirs()),
                options.alwaysExcludeDirs() != null
                        ? options.alwaysExcludeDirs()
                        : NameFilter.DEFAULT_EXCLUDED_DIRECTORIES);
        ExtensionFilter extensionFilter = ExtensionFilter.parse(
                joinTokens(options.extensions()),
                joinTokens(options.excludeExtensions()));
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        if (processHolder != null && processHolder.length > 0) {
            processHolder[0] = process;
        }
        int max = Math.max(1, options.maxResults());
        int count = 0;
        boolean truncated = false;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (cancelled != null && cancelled.getAsBoolean()) {
                    process.destroyForcibly();
                    throw new CancellationException("grep cancelled");
                }
                Optional<GrepHit> parsed = parseJsonLine(line);
                if (parsed.isEmpty()) {
                    continue;
                }
                GrepHit hit = parsed.get();
                if (!acceptsHit(hit, options.root(), names, extensionFilter)) {
                    continue;
                }
                onHit.accept(hit);
                count++;
                if (count >= max) {
                    truncated = true;
                    process.destroyForcibly();
                    break;
                }
            }
        } finally {
            if (process.isAlive()) {
                if (cancelled != null && cancelled.getAsBoolean()) {
                    process.destroyForcibly();
                }
            }
        }
        if (cancelled != null && cancelled.getAsBoolean()) {
            throw new CancellationException("grep cancelled");
        }
        try {
            process.waitFor();
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw e;
        }
        int exit = process.exitValue();
        // rg: 0 = matches, 1 = no matches, 2 = error
        if (exit >= 2 && count == 0 && !truncated) {
            throw new IOException("ripgrep exited with an error (exit " + exit + ")");
        }
        return truncated;
    }

    /** Split exclude/include field the same way name filters do. */
    public static List<String> splitTokens(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        List<String> tokens = new ArrayList<>();
        for (String part : text.split("[,;、\\s]+")) {
            String token = part.trim();
            if (!token.isEmpty()) {
                tokens.add(token);
            }
        }
        return List.copyOf(tokens);
    }

    /** Convert a UI token to a ripgrep include glob (substring → {@code *token*}). */
    public static String toIncludeGlob(String token) {
        if (token == null || token.isBlank()) {
            return "";
        }
        String value = token.trim().replace('\\', '/');
        while (value.startsWith("/")) {
            value = value.substring(1);
        }
        if (value.isEmpty()) {
            return "";
        }
        boolean wildcard = value.indexOf('*') >= 0 || value.indexOf('?') >= 0;
        boolean path = value.indexOf('/') >= 0;
        if (wildcard || path) {
            return value;
        }
        return "*" + value + "*";
    }

    private static void addGlobs(List<String> command, List<String> tokens, boolean exclude) {
        if (tokens == null) {
            return;
        }
        for (String token : tokens) {
            String glob = toIncludeGlob(token);
            if (glob.isEmpty()) {
                continue;
            }
            addGlob(command, exclude ? "!" + glob : glob);
        }
    }

    private static void addDirIncludeGlobs(List<String> command, List<String> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            return;
        }
        for (String token : tokens) {
            if (token == null || token.isBlank()) {
                continue;
            }
            String value = token.trim().replace('\\', '/');
            while (value.startsWith("/")) {
                value = value.substring(1);
            }
            while (value.endsWith("/") && !value.isEmpty()) {
                value = value.substring(0, value.length() - 1);
            }
            if (value.isEmpty()) {
                continue;
            }
            boolean wildcard = value.indexOf('*') >= 0 || value.indexOf('?') >= 0;
            boolean path = value.indexOf('/') >= 0;
            if (path || wildcard) {
                addGlob(command, value.contains("**") || value.endsWith("/*") ? value : value + "/**");
            } else {
                addGlob(command, value + "/**");
                addGlob(command, "**/" + value + "/**");
            }
        }
    }

    private static void addDirExcludeGlobs(List<String> command, List<String> tokens) {
        if (tokens == null) {
            return;
        }
        for (String dir : tokens) {
            if (dir == null || dir.isBlank()) {
                continue;
            }
            String token = dir.trim().replace('\\', '/');
            while (token.startsWith("/")) {
                token = token.substring(1);
            }
            while (token.endsWith("/") && !token.isEmpty()) {
                token = token.substring(0, token.length() - 1);
            }
            if (token.isEmpty()) {
                continue;
            }
            addGlob(command, "!" + token + "/**");
            if (token.indexOf('/') < 0 && token.indexOf('*') < 0 && token.indexOf('?') < 0) {
                addGlob(command, "!**/" + token + "/**");
            }
        }
    }

    private static void addGlob(List<String> command, String glob) {
        if (glob == null || glob.isBlank()) {
            return;
        }
        command.add("-g");
        command.add(glob);
    }

    private static String extensionGlob(String ext) {
        if (ext == null || ext.isBlank()) {
            return "";
        }
        String clean = ext.trim();
        if (clean.startsWith(".")) {
            clean = clean.substring(1);
        }
        return clean.isEmpty() ? "" : "*." + clean;
    }

    private static String joinTokens(List<String> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            return "";
        }
        return String.join(",", tokens);
    }

    private static String relativeParent(Path root, Path file) {
        Path parent = file.getParent();
        if (parent == null) {
            return "";
        }
        if (root == null) {
            return parent.toString().replace('\\', '/');
        }
        try {
            Path relative = root.toAbsolutePath().normalize().relativize(parent.toAbsolutePath().normalize());
            String text = relative.toString().replace('\\', '/');
            if (text.equals(".")) {
                return "";
            }
            return text;
        } catch (IllegalArgumentException e) {
            return parent.toString().replace('\\', '/').toLowerCase(Locale.ROOT);
        }
    }

    private static String extractAfterKey(String json, String parentKey, String childKey) {
        int parent = json.indexOf(parentKey);
        if (parent < 0) {
            return null;
        }
        int child = json.indexOf(childKey, parent);
        if (child < 0) {
            return null;
        }
        int colon = json.indexOf(':', child + childKey.length());
        if (colon < 0) {
            return null;
        }
        return readJsonString(json, colon + 1);
    }

    private static Integer extractIntAfter(String json, String key) {
        int at = json.indexOf(key);
        if (at < 0) {
            return null;
        }
        int i = at + key.length();
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) {
            i++;
        }
        int start = i;
        while (i < json.length() && Character.isDigit(json.charAt(i))) {
            i++;
        }
        if (start == i) {
            return null;
        }
        try {
            return Integer.parseInt(json.substring(start, i));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String readJsonString(String json, int from) {
        int i = from;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) {
            i++;
        }
        if (i >= json.length() || json.charAt(i) != '"') {
            return null;
        }
        i++;
        StringBuilder out = new StringBuilder();
        while (i < json.length()) {
            char c = json.charAt(i++);
            if (c == '"') {
                return out.toString();
            }
            if (c == '\\' && i < json.length()) {
                char esc = json.charAt(i++);
                switch (esc) {
                    case '"', '\\', '/' -> out.append(esc);
                    case 'b' -> out.append('\b');
                    case 'f' -> out.append('\f');
                    case 'n' -> out.append('\n');
                    case 'r' -> out.append('\r');
                    case 't' -> out.append('\t');
                    case 'u' -> {
                        if (i + 4 <= json.length()) {
                            try {
                                int code = Integer.parseInt(json.substring(i, i + 4), 16);
                                out.append((char) code);
                                i += 4;
                            } catch (NumberFormatException e) {
                                out.append('u');
                            }
                        } else {
                            out.append('u');
                        }
                    }
                    default -> out.append(esc);
                }
            } else {
                out.append(c);
            }
        }
        return null;
    }
}

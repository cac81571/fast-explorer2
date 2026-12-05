package com.fastexplorer.grep;

import com.fastexplorer.model.EntryKind;
import com.fastexplorer.search.ExtensionFilter;
import com.fastexplorer.search.NameFilter;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RipgrepRunnerTest {
    @Test
    void buildCommandAddsFixedStringAndDepthAndGlobs() {
        RipgrepRunner.Options options = new RipgrepRunner.Options(
                "",
                "TODO",
                false,
                Path.of("D:/data"),
                false,
                List.of("java", ".xml"),
                List.of("class"),
                List.of("Report"),
                List.of("*.tmp"),
                List.of("src"),
                List.of("node_modules", ".git"),
                null,
                100);
        List<String> command = RipgrepRunner.buildCommand(options);
        assertEquals("rg", command.get(0));
        assertTrue(command.contains("--json"));
        assertTrue(command.contains("-F"));
        assertTrue(command.contains("--max-depth"));
        assertTrue(command.contains("1"));
        assertTrue(command.contains("*.java"));
        assertTrue(command.contains("*.xml"));
        assertTrue(command.contains("!*.class"));
        // Extensions present → file includes are applied in the post-filter, not as OR globs.
        assertFalse(command.contains("*Report*"));
        assertTrue(command.contains("!*.tmp"));
        assertTrue(command.contains("src/**"));
        assertTrue(command.contains("!node_modules/**"));
        assertTrue(command.contains("!.git/**"));
        assertTrue(command.contains("!target/**"));
        assertEquals("TODO", command.get(command.size() - 2));
        assertEquals(Path.of("D:/data").toString(), command.get(command.size() - 1));
    }

    @Test
    void buildCommandAlwaysExcludesDefaultDirectories() {
        RipgrepRunner.Options options = new RipgrepRunner.Options(
                "rg",
                "foo",
                false,
                Path.of("/tmp"),
                true,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                null,
                10);
        List<String> command = RipgrepRunner.buildCommand(options);
        assertTrue(command.contains("!.git/**"));
        assertTrue(command.contains("!node_modules/**"));
    }

    @Test
    void buildCommandUsesConfiguredAlwaysExcludeDirs() {
        RipgrepRunner.Options options = new RipgrepRunner.Options(
                "rg",
                "foo",
                false,
                Path.of("/tmp"),
                true,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of("custom_skip"),
                10);
        List<String> command = RipgrepRunner.buildCommand(options);
        assertTrue(command.contains("!custom_skip/**"));
        assertFalse(command.contains("!.git/**"));
    }

    @Test
    void buildCommandUsesIncludeFileGlobsWhenNoExtensions() {
        RipgrepRunner.Options options = new RipgrepRunner.Options(
                "rg",
                "foo",
                false,
                Path.of("/tmp"),
                true,
                List.of(),
                List.of(),
                List.of("report", "*.md"),
                List.of(),
                List.of(),
                List.of(),
                null,
                10);
        List<String> command = RipgrepRunner.buildCommand(options);
        assertTrue(command.contains("*report*"));
        assertTrue(command.contains("*.md"));
    }

    @Test
    void buildCommandSkipsFixedFlagForRegex() {
        RipgrepRunner.Options options = new RipgrepRunner.Options(
                "C:/tools/rg.exe",
                "a.+b",
                true,
                Path.of("/tmp"),
                true,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                null,
                10);
        List<String> command = RipgrepRunner.buildCommand(options);
        assertEquals("C:/tools/rg.exe", command.get(0));
        assertFalse(command.contains("-F"));
        assertFalse(command.contains("--max-depth"));
    }

    @Test
    void parseJsonMatchLine() {
        String json = """
                {"type":"match","data":{"path":{"text":"src/App.java"},"lines":{"text":"hello world\\n"},"line_number":12,"absolute_offset":0,"submatches":[{"match":{"text":"hello"},"start":0,"end":5}]}}
                """.trim();
        Optional<GrepHit> hit = RipgrepRunner.parseJsonLine(json);
        assertTrue(hit.isPresent());
        assertEquals(Path.of("src/App.java"), hit.get().path());
        assertEquals(12, hit.get().line());
        assertEquals("hello world", hit.get().text());
    }

    @Test
    void parseIgnoresNonMatchEvents() {
        assertTrue(RipgrepRunner.parseJsonLine("{\"type\":\"begin\",\"data\":{}}").isEmpty());
        assertTrue(RipgrepRunner.parseJsonLine("").isEmpty());
    }

    @Test
    void splitTokensMatchesNameFilterSeparators() {
        assertEquals(List.of("node_modules", ".git", "target"),
                RipgrepRunner.splitTokens("node_modules, .git; target"));
    }

    @Test
    void resolveExecutableDefaultsToRg() {
        assertEquals("rg", RipgrepRunner.resolveExecutable(""));
        assertEquals("rg", RipgrepRunner.resolveExecutable(null));
        assertEquals("C:\\rg.exe", RipgrepRunner.resolveExecutable(" C:\\rg.exe "));
    }

    @Test
    void acceptsHitAppliesNameAndExtensionFilters() {
        Path root = Path.of("D:/data");
        GrepHit javaHit = new GrepHit(root.resolve("src/App.java"), 1, "x");
        GrepHit txtHit = new GrepHit(root.resolve("src/App.txt"), 1, "x");
        GrepHit otherHit = new GrepHit(root.resolve("lib/Util.java"), 1, "x");
        NameFilter names = NameFilter.parse("App", "", "src", "");
        ExtensionFilter javaOnly = ExtensionFilter.parse("java", false);
        assertTrue(RipgrepRunner.acceptsHit(javaHit, root, names, javaOnly));
        assertFalse(RipgrepRunner.acceptsHit(txtHit, root, names, javaOnly));
        assertFalse(RipgrepRunner.acceptsHit(otherHit, root, names, javaOnly));
        assertTrue(ExtensionFilter.all().accepts("App.txt", EntryKind.FILE));
    }

    @Test
    void toIncludeGlobWrapsSubstringTokens() {
        assertEquals("*report*", RipgrepRunner.toIncludeGlob("report"));
        assertEquals("*.java", RipgrepRunner.toIncludeGlob("*.java"));
        assertEquals("src/main", RipgrepRunner.toIncludeGlob("src/main"));
    }
}

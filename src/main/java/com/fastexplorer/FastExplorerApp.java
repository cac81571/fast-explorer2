package com.fastexplorer;

import com.fastexplorer.cache.CacheException;
import com.fastexplorer.cache.ListingCache;
import com.fastexplorer.config.AppConfig;
import com.fastexplorer.favorites.FavoriteTree;
import com.fastexplorer.favorites.FavoritesStore;
import com.fastexplorer.history.StartupFolder;
import com.fastexplorer.fs.AttributeReader;
import com.fastexplorer.ui.MainFrame;
import com.fastexplorer.ui.Theme;
import com.fastexplorer.util.PathStrings;

import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;

public final class FastExplorerApp {
    private FastExplorerApp() {
    }

    public static void main(String[] args) {
        OptionalInt relaunched = relaunchOnWindowsIfNeeded(args);
        if (relaunched.isPresent()) {
            System.exit(relaunched.getAsInt());
        }
        Launch launch = Launch.parse(args);
        if (launch.help()) {
            System.out.println(help());
            return;
        }
        if (launch.selfCheck()) {
            System.exit(SelfCheck.run());
        }
        if (GraphicsEnvironment.isHeadless()) {
            System.err.println(Messages.ERR_HEADLESS);
            System.exit(2);
        }
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");

        AppConfig config = AppConfig.loadDefault();
        ListingCache cache = openCache(config);
        Path home = Path.of(System.getProperty("user.home"));
        Path start;
        if (launch.screenshotFile() != null && launch.startPath() == null) {
            start = demoDirectory();
        } else {
            String chosen = StartupFolder.select(
                    launch.startPath() == null ? "" : launch.startPath().toString(),
                    config.lastPath(),
                    config.initialPath());
            if (chosen.isBlank()) {
                start = home;
            } else {
                try {
                    start = PathStrings.parse(chosen, home);
                } catch (IllegalArgumentException e) {
                    start = home;
                }
            }
        }
        Path screenshot = launch.screenshotFile();
        Path initial = start;
        if (screenshot != null) {
            try {
                FavoritesStore.save(config.favoritesFile(), screenshotFavorites(initial));
                config.setFavoritesDivider(280);
                config.save();
            } catch (IOException e) {
                System.err.println(Messages.ERR_FAV_SAVE + ": " + e.getMessage());
            }
        }
        SwingUtilities.invokeLater(() -> {
            Theme.install(config.darkTheme());
            MainFrame frame = new MainFrame(config, cache, screenshot, () -> System.exit(0));
            frame.setVisible(true);
            frame.start(initial);
        });
        Runtime.getRuntime().addShutdownHook(new Thread(cache::close, "fast-explorer-cache-close"));
    }

    private static ListingCache openCache(AppConfig config) {
        try {
            Files.createDirectories(config.dataDir());
            return ListingCache.file(config.databaseFile());
        } catch (CacheException | IOException e) {
            System.err.println(Messages.ERR_CACHE_FALLBACK + ": " + e.getMessage());
            return ListingCache.inMemory("fastexplorer_fallback");
        }
    }

    /**
     * Windows stores FindNextFile attributes on the Path. Reading them needs the JDK internal
     * package opened. A double-clicked jar has no flags, so relaunch once with them.
     */
    static OptionalInt relaunchOnWindowsIfNeeded(String[] args) {
        if (!PathStrings.isWindows() || Boolean.getBoolean("fastexplorer.relaunched")) {
            return OptionalInt.empty();
        }
        if (AttributeReader.cacheBridgeAvailable()) {
            return OptionalInt.empty();
        }
        Path jar = runningJar();
        if (jar == null) {
            return OptionalInt.empty();
        }
        Path javaBin = Path.of(System.getProperty("java.home"), "bin");
        Path executable = System.console() == null && Files.exists(javaBin.resolve("javaw.exe"))
                ? javaBin.resolve("javaw.exe")
                : javaBin.resolve("java.exe");
        List<String> command = new ArrayList<>();
        command.add(executable.toString());
        command.add("--add-opens");
        command.add("java.base/sun.nio.fs=ALL-UNNAMED");
        command.add("--add-exports");
        command.add("java.base/sun.nio.fs=ALL-UNNAMED");
        command.add("-Dfastexplorer.relaunched=true");
        command.add("-jar");
        command.add(jar.toString());
        command.addAll(List.of(args));
        try {
            int code = new ProcessBuilder(command).inheritIO().start().waitFor();
            return OptionalInt.of(code);
        } catch (Exception e) {
            System.err.println("Attribute-cache relaunch failed; continuing with readAttributes: " + e.getMessage());
            return OptionalInt.empty();
        }
    }

    private static Path runningJar() {
        try {
            var source = FastExplorerApp.class.getProtectionDomain().getCodeSource();
            if (source == null || source.getLocation() == null) {
                return null;
            }
            Path path = Path.of(source.getLocation().toURI());
            if (Files.isRegularFile(path) && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")) {
                return path;
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    static FavoriteTree screenshotFavorites(Path demo) {
        FavoriteTree tree = new FavoriteTree();
        var work = tree.addGroup(null, "Work");
        tree.addFolder(work.id(), "Specs", demo.resolve("Specs").toString());
        tree.addFolder(work.id(), "Estimates", demo.resolve("Estimates").toString());
        var server = tree.addGroup(null, "Server");
        tree.addFolder(server.id(), "Shared docs", "\\\\fileserver\\share\\docs");
        var year = tree.addGroup(server.id(), "FY2026");
        tree.addFolder(year.id(), "Project A", "\\\\fileserver\\share\\projects\\2026\\a");
        return tree;
    }

    static Path demoDirectory() {
        try {
            Path root = Path.of(System.getProperty("java.io.tmpdir"), "fast-explorer-demo");
            Files.createDirectories(root.resolve("Specs"));
            Files.createDirectories(root.resolve("Estimates"));
            Files.writeString(root.resolve("Specs").resolve("requirements.txt"), "Fast Explorer reads names and basic attributes only.\n");
            Files.writeString(root.resolve("Estimates").resolve("2026-11.txt"), "item,amount\nlicense,0\n");
            Files.writeString(root.resolve("notes.txt"), "A tool for quickly listing shared folders.\n");
            Files.writeString(root.resolve("sales.csv"), "month,amount\nApr,1200\nMay,980\n");
            Files.writeString(root.resolve("README.md"), "# Sample\nThis folder is for UI checks.\n");
            byte[] pdf = new byte[48 * 1024];
            Files.write(root.resolve("manual.pdf"), pdf);
            return root;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static String help() {
        return """
                Fast Explorer — a lightweight file browser for shared folders

                Usage:
                  java --add-opens java.base/sun.nio.fs=ALL-UNNAMED --add-exports java.base/sun.nio.fs=ALL-UNNAMED -jar fast-explorer.jar [path]
                  java -jar fast-explorer.jar --self-check
                  java -jar fast-explorer.jar --screenshot image.png

                Paths can be \\\\server\\share\\folder or D:\\data.
                Settings live in %USERPROFILE%\\.fastexplorer\\config.properties.
                """;
    }

    record Launch(boolean selfCheck, boolean help, Path screenshotFile, Path startPath) {
        static Launch parse(String[] args) {
            boolean selfCheck = false;
            boolean help = false;
            Path screenshot = null;
            Path start = null;
            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                switch (arg) {
                    case "--self-check" -> selfCheck = true;
                    case "--help", "-h", "/?" -> help = true;
                    case "--screenshot" -> {
                        if (i + 1 >= args.length) {
                            throw new IllegalArgumentException("--screenshot requires an output file");
                        }
                        screenshot = Path.of(args[++i]);
                    }
                    default -> {
                        if (arg.startsWith("--")) {
                            throw new IllegalArgumentException("Unknown option: " + arg);
                        }
                        start = PathStrings.parse(arg, Path.of(System.getProperty("user.dir")));
                    }
                }
            }
            return new Launch(selfCheck, help, screenshot, start);
        }
    }
}

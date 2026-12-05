package com.fastexplorer.filecache;

import com.fastexplorer.util.PathStrings;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.util.List;

/** Builds {@code explorer.exe} commands. Launching is a no-op unless the OS is Windows. */
public final class WindowsExplorer {
    private WindowsExplorer() {
    }

    public static boolean available() {
        return PathStrings.isWindows();
    }

    public static List<String> openFolderCommand(String path) {
        return List.of("explorer.exe", nativePath(path));
    }

    /**
     * {@code /select,} and the path must be separate ProcessBuilder arguments.
     * A single {@code /select,C:\path with spaces} argument fails; so does combining
     * {@code /select,} with a UNC path for some Windows / Java combinations.
     */
    public static List<String> selectFileCommand(String path) {
        return List.of("explorer.exe", "/select,", nativePath(path));
    }

    public static void openFolder(String path) throws IOException {
        launch(openFolderCommand(path));
    }

    public static void selectFile(String path) throws IOException {
        if (!available()) {
            throw new IOException("Explorer is available on Windows only");
        }
        String winPath = nativePath(path);
        File file = new File(winPath);
        if (browseFileDirectory(file)) {
            return;
        }
        launch(selectFileCommand(winPath));
    }

    /**
     * {@code explorer /select} needs backslashes. Search hits are rebuilt from cache keys that
     * use {@code /}, so normalize before building the command.
     */
    public static String nativePath(String path) {
        if (path == null || path.isBlank()) {
            return "";
        }
        return PathStrings.toDisplayPath(path.replace('\\', '/'), true);
    }

    private static boolean browseFileDirectory(File file) {
        if (!Desktop.isDesktopSupported()) {
            return false;
        }
        Desktop desktop = Desktop.getDesktop();
        if (!desktop.isSupported(Desktop.Action.BROWSE_FILE_DIR)) {
            return false;
        }
        try {
            desktop.browseFileDirectory(file);
            return true;
        } catch (UnsupportedOperationException | IllegalArgumentException | SecurityException e) {
            return false;
        }
    }

    private static void launch(List<String> command) throws IOException {
        if (!available()) {
            throw new IOException("Explorer is available on Windows only");
        }
        new ProcessBuilder(command).start();
    }
}

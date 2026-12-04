package com.fastexplorer.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * Maven coordinates embedded in a JAR as {@code META-INF/maven/.../pom.properties}.
 */
public final class JarCoordinates {
    private static final String MAVEN_PREFIX = "META-INF/maven/";
    private static final String POM_PROPERTIES = "pom.properties";

    private JarCoordinates() {
    }

    public static boolean isJar(Path path) {
        if (path == null) {
            return false;
        }
        Path name = path.getFileName();
        if (name == null) {
            return false;
        }
        return name.toString().toLowerCase(Locale.ROOT).endsWith(".jar");
    }

    /**
     * Returns {@code groupId:artifactId:version} from the first readable {@code pom.properties}
     * under {@code META-INF/maven/}. Empty when the JAR has no such entry or fields are incomplete.
     */
    public static Optional<String> mavenGav(Path jar) throws IOException {
        if (!isJar(jar)) {
            return Optional.empty();
        }
        try (JarFile file = new JarFile(jar.toFile())) {
            Enumeration<JarEntry> entries = file.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                if (entry.isDirectory()) {
                    continue;
                }
                String name = entry.getName();
                if (!name.startsWith(MAVEN_PREFIX) || !name.endsWith(POM_PROPERTIES)) {
                    continue;
                }
                Optional<String> gav = readGav(file, entry);
                if (gav.isPresent()) {
                    return gav;
                }
            }
        }
        return Optional.empty();
    }

    private static Optional<String> readGav(JarFile file, JarEntry entry) throws IOException {
        Properties props = new Properties();
        try (InputStream in = file.getInputStream(entry)) {
            props.load(in);
        }
        String groupId = trim(props.getProperty("groupId"));
        String artifactId = trim(props.getProperty("artifactId"));
        String version = trim(props.getProperty("version"));
        if (groupId.isEmpty() || artifactId.isEmpty() || version.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(groupId + ':' + artifactId + ':' + version);
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}

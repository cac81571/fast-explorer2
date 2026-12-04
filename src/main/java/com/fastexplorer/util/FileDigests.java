package com.fastexplorer.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Content digests for listed files. */
public final class FileDigests {
    private static final int BUFFER = 64 * 1024;
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private FileDigests() {
    }

    /**
     * SHA-1 of the file contents as lowercase hex.
     * Throws {@link CancellationException} when {@code cancelled} becomes true while reading.
     */
    public static String sha1Hex(Path path, BooleanSupplier cancelled) throws IOException {
        if (path == null) {
            throw new IllegalArgumentException("path");
        }
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-1");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-1", e);
        }
        byte[] buffer = new byte[BUFFER];
        try (InputStream in = Files.newInputStream(path)) {
            int read;
            while ((read = in.read(buffer)) >= 0) {
                if (cancelled != null && cancelled.getAsBoolean()) {
                    throw new CancellationException("SHA-1 cancelled");
                }
                if (read > 0) {
                    digest.update(buffer, 0, read);
                }
            }
        }
        if (cancelled != null && cancelled.getAsBoolean()) {
            throw new CancellationException("SHA-1 cancelled");
        }
        return toHex(digest.digest());
    }

    private static String toHex(byte[] bytes) {
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int value = bytes[i] & 0xff;
            out[i * 2] = HEX[value >>> 4];
            out[i * 2 + 1] = HEX[value & 0x0f];
        }
        return new String(out);
    }
}

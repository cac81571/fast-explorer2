package com.fastexplorer.config;

/**
 * How List / name-search double-click and Enter open a regular file.
 */
public enum ListFileOpen {
    ORIGINAL("original"),
    EXTERNAL_EDITOR("external-editor"),
    LOCAL_CACHE("local-cache");

    private final String wire;

    ListFileOpen(String wire) {
        this.wire = wire;
    }

    public String wire() {
        return wire;
    }

    public static ListFileOpen parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return ORIGINAL;
        }
        String value = raw.trim();
        for (ListFileOpen option : values()) {
            if (option.wire.equalsIgnoreCase(value)) {
                return option;
            }
        }
        return ORIGINAL;
    }
}

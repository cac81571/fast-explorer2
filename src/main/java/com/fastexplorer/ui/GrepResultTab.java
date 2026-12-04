package com.fastexplorer.ui;

import com.fastexplorer.grep.GrepHit;
import com.formdev.flatlaf.FlatClientProperties;

import javax.swing.JScrollPane;
import javax.swing.JTable;
import java.nio.file.Path;
import java.util.List;

/** Closable ripgrep results tab. */
public final class GrepResultTab {
    static final String CLIENT_KEY = "fast-explorer.grepTab";

    private final GrepTableModel model;
    private final JTable table;
    private final JScrollPane scroll;
    private final String title;
    private Path root;
    private long elapsed;
    private boolean finished;
    private boolean truncated;
    private String pattern = "";

    GrepResultTab(GrepTableModel model, JTable table, JScrollPane scroll, String title) {
        this.model = model;
        this.table = table;
        this.scroll = scroll;
        this.title = title;
        scroll.putClientProperty(FlatClientProperties.TABBED_PANE_TAB_CLOSABLE, true);
        scroll.putClientProperty(CLIENT_KEY, this);
        table.putClientProperty(CLIENT_KEY, this);
    }

    public GrepTableModel model() {
        return model;
    }

    public JTable table() {
        return table;
    }

    public JScrollPane scroll() {
        return scroll;
    }

    public String title() {
        return title;
    }

    public Path root() {
        return root;
    }

    public String pattern() {
        return pattern;
    }

    public long elapsed() {
        return elapsed;
    }

    public boolean finished() {
        return finished;
    }

    public boolean truncated() {
        return truncated;
    }

    public void reset(Path root, String pattern, boolean relativePaths) {
        this.root = root;
        this.pattern = pattern == null ? "" : pattern;
        this.elapsed = 0;
        this.finished = false;
        this.truncated = false;
        model.clear();
        model.setDisplay(root, relativePaths);
    }

    public void addHits(List<GrepHit> batch) {
        model.addHits(batch);
    }

    public void complete(long elapsedMillis, boolean truncated) {
        this.elapsed = elapsedMillis;
        this.truncated = truncated;
        this.finished = true;
    }

    public void setRelativePaths(boolean relativePaths) {
        model.setDisplay(root, relativePaths);
    }

    public GrepHit selectedHit() {
        int view = table.getSelectedRow();
        if (view < 0) {
            return null;
        }
        int modelRow = table.convertRowIndexToModel(view);
        if (modelRow < 0 || modelRow >= model.hitCount()) {
            return null;
        }
        return model.hitAt(modelRow);
    }

    static GrepResultTab fromComponent(java.awt.Component component) {
        if (component == null) {
            return null;
        }
        Object value = null;
        if (component instanceof JScrollPane scroll) {
            value = scroll.getClientProperty(CLIENT_KEY);
        } else if (component instanceof JTable table) {
            value = table.getClientProperty(CLIENT_KEY);
        } else if (component instanceof javax.swing.JViewport viewport
                && viewport.getView() instanceof JTable table) {
            value = table.getClientProperty(CLIENT_KEY);
        }
        if (value instanceof GrepResultTab tab) {
            return tab;
        }
        return null;
    }
}

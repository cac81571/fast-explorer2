package com.fastexplorer.ui;

import com.fastexplorer.grep.GrepHit;
import com.formdev.flatlaf.FlatClientProperties;

import javax.swing.JComponent;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import java.awt.Component;
import java.awt.Container;
import java.nio.file.Path;
import java.util.List;

/** Closable ripgrep results tab. */
public final class GrepResultTab {
    static final String CLIENT_KEY = "fast-explorer.grepTab";

    private final GrepTableModel model;
    private final JTable table;
    private final JScrollPane scroll;
    private final JComponent tabComponent;
    private final String title;
    private Path root;
    private long elapsed;
    private boolean finished;
    private boolean truncated;
    private String pattern = "";

    GrepResultTab(GrepTableModel model, JTable table, JScrollPane scroll, JComponent tabComponent, String title) {
        this.model = model;
        this.table = table;
        this.scroll = scroll;
        this.tabComponent = tabComponent;
        this.title = title;
        tabComponent.putClientProperty(FlatClientProperties.TABBED_PANE_TAB_CLOSABLE, true);
        tabComponent.putClientProperty(CLIENT_KEY, this);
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

    public JComponent tabComponent() {
        return tabComponent;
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

    static GrepResultTab fromComponent(Component component) {
        return find(component, 0);
    }

    private static GrepResultTab find(Component component, int depth) {
        if (component instanceof JComponent jc) {
            Object value = jc.getClientProperty(CLIENT_KEY);
            if (value instanceof GrepResultTab tab) {
                return tab;
            }
        }
        if (depth < 4 && component instanceof Container container) {
            for (Component child : container.getComponents()) {
                GrepResultTab tab = find(child, depth + 1);
                if (tab != null) {
                    return tab;
                }
            }
        }
        return null;
    }
}

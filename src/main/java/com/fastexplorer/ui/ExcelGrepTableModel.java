package com.fastexplorer.ui;

import com.fastexplorer.Messages;
import com.fastexplorer.excelcache.ExcelGrepHit;
import com.fastexplorer.util.ListedPaths;
import com.fastexplorer.util.PathStrings;

import javax.swing.table.AbstractTableModel;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class ExcelGrepTableModel extends AbstractTableModel {
    private static final String[] COLUMNS = {
            Messages.COL_NAME,
            Messages.COL_LOCATION,
            Messages.COL_LINE,
            Messages.COL_CONTENT
    };

    private final List<ExcelGrepHit> hits = new ArrayList<>();
    private Path root;
    private boolean relativePaths = true;

    public void setDisplay(Path root, boolean relativePaths) {
        this.root = root;
        this.relativePaths = relativePaths;
        fireTableDataChanged();
    }

    public void clear() {
        hits.clear();
        fireTableDataChanged();
    }

    public void addHits(List<ExcelGrepHit> batch) {
        if (batch == null || batch.isEmpty()) {
            return;
        }
        int start = hits.size();
        hits.addAll(batch);
        fireTableRowsInserted(start, hits.size() - 1);
    }

    public ExcelGrepHit hitAt(int modelRow) {
        return hits.get(modelRow);
    }

    public int hitCount() {
        return hits.size();
    }

    @Override
    public int getRowCount() {
        return hits.size();
    }

    @Override
    public int getColumnCount() {
        return COLUMNS.length;
    }

    @Override
    public String getColumnName(int column) {
        return COLUMNS[column];
    }

    @Override
    public Class<?> getColumnClass(int column) {
        return switch (column) {
            case 2 -> Integer.class;
            default -> String.class;
        };
    }

    @Override
    public boolean isCellEditable(int row, int column) {
        return false;
    }

    @Override
    public Object getValueAt(int row, int column) {
        ExcelGrepHit hit = hits.get(row);
        Path display = hit.originalPath() != null ? hit.originalPath() : hit.cachePath();
        return switch (column) {
            case 0 -> ListedPaths.fileName(display);
            case 1 -> locationText(display);
            case 2 -> hit.line();
            case 3 -> hit.text();
            default -> "";
        };
    }

    private String locationText(Path path) {
        boolean windows = PathStrings.isWindows();
        if (relativePaths && root != null) {
            return ListedPaths.relativeFolderPath(root, path, false, windows);
        }
        Path folder = path.getParent();
        return folder == null ? "" : ListedPaths.fullDisplay(folder, windows);
    }
}

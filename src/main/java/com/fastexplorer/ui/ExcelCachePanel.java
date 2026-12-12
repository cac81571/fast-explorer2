package com.fastexplorer.ui;

import com.fastexplorer.Messages;
import com.fastexplorer.excelcache.ExcelCacheRecord;
import com.formdev.flatlaf.FlatClientProperties;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Table of folders whose Excel workbooks were converted to local text. */
public final class ExcelCachePanel extends JPanel {
    private final ExcelTableModel model = new ExcelTableModel();
    private final JTable table = new JTable(model);
    private final JTextField filter = new JTextField();
    private final Consumer<ExcelCacheRecord> open;
    private final Consumer<ExcelCacheRecord> reconvert;
    private final Consumer<ExcelCacheRecord> cancel;
    private final Consumer<ExcelCacheRecord> delete;
    private List<ExcelCacheRecord> all = List.of();

    public ExcelCachePanel(
            Consumer<ExcelCacheRecord> open,
            Consumer<ExcelCacheRecord> reconvert,
            Consumer<ExcelCacheRecord> cancel,
            Consumer<ExcelCacheRecord> delete
    ) {
        super(new BorderLayout(0, 6));
        this.open = open;
        this.reconvert = reconvert;
        this.cancel = cancel;
        this.delete = delete;
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        add(toolbar(), BorderLayout.NORTH);
        table.setFillsViewportHeight(true);
        table.setRowHeight(26);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setName("excelCacheTable");
        table.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
        if (table.getColumnModel().getColumnCount() > 0) {
            table.getColumnModel().getColumn(0).setPreferredWidth(420);
        }
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2 && event.getButton() == MouseEvent.BUTTON1) {
                    ExcelCacheRecord record = selected();
                    if (record != null) {
                        open.accept(record);
                    }
                }
            }

            @Override
            public void mousePressed(MouseEvent event) {
                popup(event);
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                popup(event);
            }
        });
        add(new JScrollPane(table), BorderLayout.CENTER);
    }

    public void setRecords(List<ExcelCacheRecord> records) {
        String selected = selectedKey();
        all = List.copyOf(records);
        applyFilter();
        if (selected != null) {
            for (int i = 0; i < model.getRowCount(); i++) {
                if (selected.equals(model.row(i).rootKey())) {
                    table.setRowSelectionInterval(i, i);
                    break;
                }
            }
        }
    }

    private JPanel toolbar() {
        JPanel bar = new JPanel();
        bar.setLayout(new BoxLayout(bar, BoxLayout.X_AXIS));
        filter.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, Messages.EXCEL_FILTER_PLACEHOLDER);
        filter.setName("excelCacheFilter");
        int fieldHeight = filter.getPreferredSize().height;
        filter.setPreferredSize(new Dimension(480, fieldHeight));
        filter.setMaximumSize(new Dimension(Integer.MAX_VALUE, fieldHeight));
        filter.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent event) {
                applyFilter();
            }

            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent event) {
                applyFilter();
            }

            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent event) {
                applyFilter();
            }
        });
        bar.add(filter);
        bar.add(Box.createHorizontalStrut(8));
        bar.add(button(Messages.INDEX_OPEN, () -> act(open)));
        bar.add(Box.createHorizontalStrut(4));
        bar.add(button(Messages.EXCEL_RECONVERT, () -> act(reconvert)));
        bar.add(Box.createHorizontalStrut(4));
        bar.add(button(Messages.CANCEL, () -> act(cancel)));
        bar.add(Box.createHorizontalStrut(4));
        bar.add(button(Messages.INDEX_DELETE, () -> act(delete)));
        bar.add(Box.createHorizontalGlue());
        return bar;
    }

    private void applyFilter() {
        String query = filter.getText().trim().toLowerCase(Locale.ROOT);
        List<ExcelCacheRecord> shown = new ArrayList<>();
        for (ExcelCacheRecord record : all) {
            if (query.isEmpty()
                    || record.displayPath().toLowerCase(Locale.ROOT).contains(query)
                    || record.rootKey().toLowerCase(Locale.ROOT).contains(query)) {
                shown.add(record);
            }
        }
        model.setRows(shown);
    }

    private void popup(MouseEvent event) {
        if (!event.isPopupTrigger()) {
            return;
        }
        int row = table.rowAtPoint(event.getPoint());
        if (row >= 0) {
            table.setRowSelectionInterval(row, row);
        }
        ExcelCacheRecord record = selected();
        JPopupMenu menu = new JPopupMenu();
        menu.add(item(Messages.INDEX_OPEN, record != null, () -> open.accept(record)));
        menu.add(item(Messages.EXCEL_RECONVERT, record != null, () -> reconvert.accept(record)));
        menu.add(item(Messages.CANCEL, record != null && record.status() == ExcelCacheRecord.Status.RUNNING,
                () -> cancel.accept(record)));
        menu.add(item(Messages.EXCEL_DELETE_MENU, record != null, () -> delete.accept(record)));
        menu.show(table, event.getX(), event.getY());
    }

    private void act(Consumer<ExcelCacheRecord> action) {
        ExcelCacheRecord record = selected();
        if (record != null) {
            action.accept(record);
        }
    }

    private ExcelCacheRecord selected() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= model.getRowCount()) {
            return null;
        }
        return model.row(row);
    }

    private String selectedKey() {
        ExcelCacheRecord record = selected();
        return record == null ? null : record.rootKey();
    }

    private static JButton button(String text, Runnable action) {
        JButton button = new JButton(text);
        button.setFocusable(false);
        button.addActionListener(event -> action.run());
        return button;
    }

    private static javax.swing.JMenuItem item(String text, boolean enabled, Runnable action) {
        javax.swing.JMenuItem item = new javax.swing.JMenuItem(text);
        item.setEnabled(enabled);
        item.addActionListener(event -> action.run());
        return item;
    }

    private static final class ExcelTableModel extends AbstractTableModel {
        private static final String[] COLUMNS = {
                Messages.INDEX_COL_PATH,
                Messages.INDEX_COL_STATUS,
                Messages.EXCEL_COL_LAST,
                Messages.INDEX_COL_FOLDERS,
                Messages.EXCEL_COL_FILES,
                Messages.INDEX_COL_DURATION
        };
        private List<ExcelCacheRecord> rows = List.of();

        void setRows(List<ExcelCacheRecord> rows) {
            this.rows = rows;
            fireTableDataChanged();
        }

        ExcelCacheRecord row(int index) {
            return rows.get(index);
        }

        @Override
        public int getRowCount() {
            return rows.size();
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
        public Object getValueAt(int row, int column) {
            ExcelCacheRecord record = rows.get(row);
            return switch (column) {
                case 0 -> record.displayPath();
                case 1 -> statusText(record.status());
                case 2 -> record.finishedAt() > 0
                        ? Formatters.time(record.finishedAt())
                        : Formatters.time(record.startedAt());
                case 3 -> record.folderCount();
                case 4 -> record.excelCount();
                case 5 -> duration(record.durationMs());
                default -> "";
            };
        }

        private static String statusText(ExcelCacheRecord.Status status) {
            return switch (status) {
                case RUNNING -> Messages.INDEX_STATUS_RUNNING;
                case DONE -> Messages.INDEX_STATUS_DONE;
                case CANCELLED -> Messages.INDEX_STATUS_CANCELLED;
                case ERROR -> Messages.INDEX_STATUS_ERROR;
            };
        }

        private static String duration(long millis) {
            if (millis < 1000) {
                return millis + " ms";
            }
            return String.format(Locale.US, "%.1f s", millis / 1000.0);
        }
    }
}

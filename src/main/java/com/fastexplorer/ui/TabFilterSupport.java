package com.fastexplorer.ui;

import com.formdev.flatlaf.FlatClientProperties;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.RowFilter;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.TableModel;
import javax.swing.table.TableRowSorter;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.util.Locale;
import java.util.function.BiPredicate;

/** Name (and optional content) filter bar above a results table, like the index tab. */
public final class TabFilterSupport {
    private TabFilterSupport() {
    }

    public static JTextField textField(String placeholder, String name) {
        JTextField field = new JTextField();
        field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, placeholder);
        field.setName(name);
        int height = field.getPreferredSize().height;
        field.setPreferredSize(new Dimension(280, height));
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        return field;
    }

    public static void onChange(JTextField field, Runnable action) {
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                action.run();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                action.run();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                action.run();
            }
        });
    }

    public static JPanel bar(JTextField... fields) {
        JPanel bar = new JPanel();
        bar.setLayout(new BoxLayout(bar, BoxLayout.X_AXIS));
        bar.setOpaque(false);
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                bar.add(Box.createHorizontalStrut(8));
            }
            bar.add(fields[i]);
        }
        bar.add(Box.createHorizontalGlue());
        return bar;
    }

    public static JPanel wrap(JPanel filterBar, JScrollPane scroll) {
        JPanel host = new JPanel(new BorderLayout(0, 6));
        host.setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 8, 8, 8));
        host.add(filterBar, BorderLayout.NORTH);
        host.add(scroll, BorderLayout.CENTER);
        return host;
    }

    public static void applyFileNameFilter(JTable table, String query) {
        String needle = normalize(query);
        apply(table, (model, row) -> {
            Object value = model.getValueAt(row, 0);
            String name = value instanceof FileRow fileRow ? fileRow.name() : String.valueOf(value);
            return contains(name, needle);
        });
    }

    public static void applyGrepFilters(JTable table, String nameQuery, String contentQuery) {
        String nameNeedle = normalize(nameQuery);
        String contentNeedle = normalize(contentQuery);
        apply(table, (model, row) -> {
            String name = String.valueOf(model.getValueAt(row, 0));
            String content = String.valueOf(model.getValueAt(row, 3));
            return contains(name, nameNeedle) && contains(content, contentNeedle);
        });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void apply(JTable table, BiPredicate<TableModel, Integer> predicate) {
        if (table.getRowSorter() == null) {
            table.setRowSorter(new TableRowSorter<>(table.getModel()));
        }
        if (!(table.getRowSorter() instanceof TableRowSorter sorter)) {
            return;
        }
        if (predicate == null) {
            sorter.setRowFilter(null);
            return;
        }
        sorter.setRowFilter(new RowFilter<TableModel, Integer>() {
            @Override
            public boolean include(Entry<? extends TableModel, ? extends Integer> entry) {
                return predicate.test(entry.getModel(), entry.getIdentifier());
            }
        });
    }

    private static String normalize(String query) {
        return query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean contains(String value, String needle) {
        if (needle.isEmpty()) {
            return true;
        }
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }
}

package com.fastexplorer.ui;

import com.formdev.flatlaf.FlatClientProperties;

import javax.accessibility.Accessible;
import javax.swing.JComboBox;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import javax.swing.plaf.basic.BasicComboPopup;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.Consumer;

/**
 * Editable combo whose dropdown is recent input. Autocomplete while typing is off by default.
 * Right-click clears this field's history; Delete or item context menu removes one entry.
 */
public final class HistoryField extends JComboBox<String> {
    private final JTextField editor;
    private boolean adjusting;
    private boolean growHorizontally;
    private boolean autoComplete = false;
    private boolean completeAfterTyping;
    /** Set on Enter so Tab / focus-loss commits do not look like an Enter search. */
    private boolean enterCommit;
    /** Set when the dropdown closes after a selection (not on focus-loss alone). */
    private boolean popupCommit;
    /** Right-click on a popup row; suppresses navigate / editor overwrite. */
    private boolean historyDeleteGesture;
    private String textBeforeDeleteGesture;
    private int caretBeforeDeleteGesture;
    private List<String> history = List.of();
    private Consumer<String> onDelete = value -> {
    };
    private Runnable onClear = () -> {
    };

    public HistoryField() {
        setEditable(true);
        setMaximumRowCount(12);
        editor = (JTextField) getEditor().getEditorComponent();
        editor.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent event) {
                // Document must not be mutated inside the listener notification.
                SwingUtilities.invokeLater(HistoryField.this::completeFromHistory);
            }

            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent event) {
                // Deleting should not immediately refill the removed characters.
            }

            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent event) {
                SwingUtilities.invokeLater(HistoryField.this::completeFromHistory);
            }
        });
        editor.addKeyListener(new KeyAdapter() {
            @Override
            public void keyTyped(KeyEvent event) {
                if (!Character.isISOControl(event.getKeyChar())) {
                    completeAfterTyping = true;
                }
            }

            @Override
            public void keyPressed(KeyEvent event) {
                if (event.getKeyCode() == KeyEvent.VK_ENTER) {
                    enterCommit = true;
                } else if (event.getKeyCode() == KeyEvent.VK_TAB) {
                    enterCommit = false;
                }
                if (event.getKeyCode() == KeyEvent.VK_DELETE && isPopupVisible()) {
                    Object selected = getSelectedItem();
                    if (selected != null) {
                        onDelete.accept(selected.toString());
                        event.consume();
                    }
                }
            }
        });
        MouseAdapter fieldMenu = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                showFieldClearMenu(event);
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                showFieldClearMenu(event);
            }
        };
        editor.addMouseListener(fieldMenu);
        addMouseListener(fieldMenu);
        addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent event) {
                SwingUtilities.invokeLater(HistoryField.this::hookPopupList);
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent event) {
                if (historyDeleteGesture) {
                    popupCommit = false;
                    return;
                }
                // Selection commits fire ActionEvent after the popup closes.
                popupCommit = true;
                SwingUtilities.invokeLater(() -> popupCommit = false);
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent event) {
                popupCommit = false;
            }
        });
    }

    public void setHistory(List<String> values) {
        history = List.copyOf(values);
        adjusting = true;
        String current = editor.getText();
        removeAllItems();
        for (String value : history) {
            addItem(value);
        }
        editor.setText(current);
        adjusting = false;
    }

    public void setOnDelete(Consumer<String> onDelete) {
        this.onDelete = onDelete == null ? value -> {
        } : onDelete;
    }

    public void setOnClear(Runnable onClear) {
        this.onClear = onClear == null ? () -> {
        } : onClear;
    }

    public void setGrowHorizontally(boolean growHorizontally) {
        this.growHorizontally = growHorizontally;
    }

    /** When false, history is only offered in the dropdown (no inline completion). */
    public void setAutoComplete(boolean autoComplete) {
        this.autoComplete = autoComplete;
    }

    @Override
    public Dimension getMinimumSize() {
        Dimension minimum = super.getMinimumSize();
        int width = growHorizontally ? 140 : 110;
        return new Dimension(Math.max(minimum.width, width), getPreferredSize().height);
    }

    @Override
    public Dimension getMaximumSize() {
        Dimension preferred = getPreferredSize();
        if (growHorizontally) {
            return new Dimension(Integer.MAX_VALUE, preferred.height);
        }
        if (isMaximumSizeSet()) {
            return new Dimension(super.getMaximumSize().width, preferred.height);
        }
        return new Dimension(Math.min(280, Math.max(preferred.width, 160)), preferred.height);
    }

    public void setPlaceholder(String text) {
        // FlatLaf paints combo placeholders from the JComboBox client property.
        putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, text);
        editor.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, text);
    }

    public boolean isAdjusting() {
        return adjusting;
    }

    /** True when Enter caused this commit; clears the flag. */
    public boolean consumeEnterCommit() {
        boolean value = enterCommit;
        enterCommit = false;
        return value;
    }

    /** True when the dropdown just closed (history pick); clears the flag. */
    public boolean consumePopupCommit() {
        boolean value = popupCommit;
        popupCommit = false;
        return value;
    }

    public String getText() {
        return editor.getText();
    }

    public void setText(String value) {
        adjusting = true;
        editor.setText(value == null ? "" : value);
        editor.setCaretPosition(editor.getText().length());
        adjusting = false;
    }

    public void setCaretPosition(int position) {
        editor.setCaretPosition(Math.min(Math.max(0, position), editor.getText().length()));
    }

    public void focusEditor(boolean selectAll) {
        editor.requestFocusInWindow();
        if (selectAll) {
            editor.selectAll();
        }
    }

    @Override
    public boolean isFocusOwner() {
        return super.isFocusOwner() || (editor != null && editor.isFocusOwner());
    }

    public javax.swing.text.Document getDocument() {
        return editor.getDocument();
    }

    private void completeFromHistory() {
        if (!autoComplete || adjusting || !completeAfterTyping) {
            completeAfterTyping = false;
            return;
        }
        completeAfterTyping = false;
        String typed = editor.getText();
        if (typed.isEmpty()) {
            return;
        }
        for (String candidate : history) {
            if (candidate.length() <= typed.length()
                    || !candidate.regionMatches(true, 0, typed, 0, typed.length())) {
                continue;
            }
            char next = candidate.charAt(typed.length());
            // Do not extend a finished folder path into a longer history entry.
            if (next == '\\' || next == '/') {
                continue;
            }
            adjusting = true;
            editor.setText(candidate);
            editor.setCaretPosition(candidate.length());
            editor.moveCaretPosition(typed.length());
            adjusting = false;
            return;
        }
    }

    private void hookPopupList() {
        BasicComboPopup popup = findComboPopup();
        if (popup == null) {
            return;
        }
        JList<?> list = popup.getList();
        if (Boolean.TRUE.equals(list.getClientProperty("history-menu"))) {
            return;
        }
        list.putClientProperty("history-menu", Boolean.TRUE);
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                if (SwingUtilities.isRightMouseButton(event)) {
                    beginDeleteGesture();
                }
                showListDeleteMenu(list, event);
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                showListDeleteMenu(list, event);
                if (SwingUtilities.isRightMouseButton(event)) {
                    restoreTextAfterDeleteGesture();
                }
            }
        });
    }

    private BasicComboPopup findComboPopup() {
        for (int i = 0; i < getAccessibleContext().getAccessibleChildrenCount(); i++) {
            Accessible child = getAccessibleContext().getAccessibleChild(i);
            if (child instanceof BasicComboPopup popup) {
                return popup;
            }
        }
        return null;
    }

    private void beginDeleteGesture() {
        historyDeleteGesture = true;
        textBeforeDeleteGesture = editor.getText();
        caretBeforeDeleteGesture = editor.getCaretPosition();
        popupCommit = false;
    }

    private void restoreTextAfterDeleteGesture() {
        String restore = textBeforeDeleteGesture;
        int caret = caretBeforeDeleteGesture;
        textBeforeDeleteGesture = null;
        SwingUtilities.invokeLater(() -> {
            if (restore != null) {
                adjusting = true;
                editor.setText(restore);
                editor.setCaretPosition(Math.min(Math.max(0, caret), editor.getText().length()));
                adjusting = false;
            }
            historyDeleteGesture = false;
        });
    }

    private void showListDeleteMenu(JList<?> list, MouseEvent event) {
        if (!event.isPopupTrigger()) {
            return;
        }
        int index = list.locationToIndex(event.getPoint());
        String item = null;
        if (index >= 0) {
            Object value = list.getModel().getElementAt(index);
            if (value != null) {
                item = value.toString();
                list.setSelectedIndex(index);
            }
        }
        Point screen = event.getLocationOnScreen();
        showHistoryMenu(item, screen.x, screen.y);
    }

    private void showFieldClearMenu(MouseEvent event) {
        if (!event.isPopupTrigger() || isPopupVisible() || history.isEmpty()) {
            return;
        }
        Point screen = event.getLocationOnScreen();
        showHistoryMenu(null, screen.x, screen.y);
    }

    private void showHistoryMenu(String item, int screenX, int screenY) {
        if (history.isEmpty() && item == null) {
            return;
        }
        SwingUtilities.invokeLater(() -> {
            JPopupMenu menu = new JPopupMenu();
            if (item != null) {
                JMenuItem delete = new JMenuItem(com.fastexplorer.Messages.HISTORY_DELETE_ITEM);
                delete.addActionListener(e -> onDelete.accept(item));
                menu.add(delete);
            }
            if (!history.isEmpty()) {
                JMenuItem clear = new JMenuItem(com.fastexplorer.Messages.HISTORY_CLEAR_FIELD);
                clear.addActionListener(e -> onClear.run());
                menu.add(clear);
            }
            if (menu.getComponentCount() == 0) {
                return;
            }
            Point onField = new Point(screenX, screenY);
            SwingUtilities.convertPointFromScreen(onField, this);
            menu.show(this, onField.x, onField.y);
        });
    }
}

package com.fastexplorer.ui;

import com.fastexplorer.Messages;
import com.fastexplorer.cache.ListingCache;
import com.fastexplorer.config.AppConfig;
import com.fastexplorer.config.ListFileOpen;
import com.fastexplorer.favorites.FavoriteTree;
import com.fastexplorer.favorites.FavoritesStore;
import com.fastexplorer.filecache.ExternalEditor;
import com.fastexplorer.filecache.FileContentCache;
import com.fastexplorer.filecache.WindowsExplorer;
import com.fastexplorer.history.InputHistory;
import com.fastexplorer.history.StartupFolder;
import com.fastexplorer.excelcache.ExcelCacheCatalog;
import com.fastexplorer.excelcache.ExcelCachePaths;
import com.fastexplorer.excelcache.ExcelCacheRecord;
import com.fastexplorer.excelcache.ExcelFileRecord;
import com.fastexplorer.excelcache.ExcelFolderConverter;
import com.fastexplorer.excelcache.ExcelGrepHit;
import com.fastexplorer.index.FolderIndexer;
import com.fastexplorer.index.IndexCatalog;
import com.fastexplorer.index.IndexRecord;
import com.fastexplorer.fs.NioDirectoryLister;
import com.fastexplorer.model.EntryKind;
import com.fastexplorer.model.FileEntry;
import com.fastexplorer.model.LoadStatus;
import com.fastexplorer.model.SearchHit;
import com.fastexplorer.nav.ExplorerController;
import com.fastexplorer.search.ExtensionFilter;
import com.fastexplorer.search.NameFilter;
import com.fastexplorer.grep.GrepHit;
import com.fastexplorer.grep.RipgrepRunner;
import com.fastexplorer.util.FileDigests;
import com.fastexplorer.util.JarCoordinates;
import com.fastexplorer.util.ListedPaths;
import com.fastexplorer.util.PathStrings;
import com.formdev.flatlaf.FlatClientProperties;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.TransferHandler;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableColumn;
import javax.swing.table.TableRowSorter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.datatransfer.StringSelection;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.IntConsumer;

public final class MainFrame extends JFrame implements ExplorerController.Listener {
    private final AppConfig config;
    private final ListingCache cache;
    private final ExplorerController controller;
    private final Path screenshotFile;
    private final Runnable afterCapture;

    private final HistoryField address = new HistoryField();
    private final HistoryField includeFile = new HistoryField();
    private final HistoryField excludeFile = new HistoryField();
    private final HistoryField includeDir = new HistoryField();
    private final HistoryField excludeDir = new HistoryField();
    private final HistoryField includeExt = new HistoryField();
    private final HistoryField excludeExt = new HistoryField();
    private final HistoryField grepPattern = new HistoryField();
    private final JCheckBox grepRegex = new JCheckBox(Messages.GREP_REGEX, false);
    private final JCheckBox grepApplyFilters = new JCheckBox(Messages.GREP_APPLY_FILTERS, false);
    private final JCheckBox searchSubfolders = new JCheckBox(Messages.SEARCH_SUBFOLDERS, true);
    private final JButton back = new JButton(Messages.BACK);
    private final JButton forward = new JButton(Messages.FORWARD);
    private final JButton up = new JButton(Messages.UP);
    private final JButton theme = new JButton();
    private final JButton cancelSearch = new JButton(Messages.CANCEL);
    private final JButton cancelGrep = new JButton(Messages.CANCEL);
    private final JLabel error = new JLabel(" ");
    private final JLabel status = new JLabel(Messages.LOADING);
    private final FileTableModel model = new FileTableModel();
    private final JTable table = createFileTable(model);
    private final JMenuItem darkItem = new JMenuItem(Messages.MENU_TOGGLE_THEME);
    private final FavoritesPanel favorites;
    private final JSplitPane split;
    private final javax.swing.Timer dividerSaver;
    private final javax.swing.Timer searchRenderTimer;

    private List<FileRow> browseRows = List.of();
    private LoadStatus browseStatus = new LoadStatus(0, 0, LoadStatus.Origin.FILESYSTEM, "");
    private SearchResultTab activeSearch;
    private GrepResultTab activeGrep;
    private ExcelGrepResultTab activeExcelGrep;
    private ExtensionFilter pendingSearchFilter = ExtensionFilter.all();
    private int searchTabSeq;
    private int grepTabSeq;
    private int excelGrepTabSeq;
    private boolean searchMode;
    private boolean grepMode;
    private boolean excelGrepMode;
    private boolean dark;
    private boolean captureScheduled;
    private boolean screenshotSearchStarted;
    /** True while the address bar is updated by the UI (tab sync / location), not by the user. */
    private boolean suppressAddressNavigate;
    private boolean openingInitial;
    /** When true, the next search opens a new results tab instead of reusing one. */
    private boolean pendingSearchNewTab;
    private final InputHistory inputHistory;
    private final FileContentCache fileCache;
    private final IndexCatalog indexCatalog;
    private final FolderIndexer indexer;
    private final IndexPanel indexPanel;
    private final ExcelCacheCatalog excelCatalog;
    private final ExcelFolderConverter excelConverter;
    private final ExcelCachePanel excelCachePanel;
    private final JButton excelGrepButton = new JButton(Messages.EXCEL_GREP);
    private final JTabbedPane tabs = new JTabbedPane();
    private final ExecutorService fileIo = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "fast-explorer-filecache");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean copyCancel = new AtomicBoolean();
    private volatile boolean copyRunning;
    private final AtomicBoolean grepCancel = new AtomicBoolean();
    private final Process[] grepProcess = new Process[1];
    private final ExecutorService grepIo = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "fast-explorer-grep");
        thread.setDaemon(true);
        return thread;
    });

    public MainFrame(AppConfig config, ListingCache cache, Path screenshotFile, Runnable afterCapture) {
        super(Messages.APP_NAME);
        this.config = config;
        this.cache = cache;
        this.screenshotFile = screenshotFile;
        this.afterCapture = afterCapture;
        this.dark = config.darkTheme();
        this.controller = new ExplorerController(
                new NioDirectoryLister(),
                cache,
                config.settings(),
                SwingUtilities::invokeLater,
                this);
        this.inputHistory = openHistory();
        this.fileCache = openFileCache();
        this.indexCatalog = openCatalog();
        this.indexer = new FolderIndexer(new NioDirectoryLister(), cache, indexCatalog);
        this.indexer.setListener(record -> SwingUtilities.invokeLater(() -> onIndexUpdate(record)));
        this.indexPanel = new IndexPanel(this::openIndexedFolder, this::reindexFolder, this::cancelIndex, this::deleteIndex);
        this.excelCatalog = openExcelCatalog();
        this.excelConverter = new ExcelFolderConverter(excelCatalog, config.excelCacheDirectory());
        this.excelConverter.setListener(record -> SwingUtilities.invokeLater(() -> onExcelCacheUpdate(record)));
        this.excelCachePanel = new ExcelCachePanel(
                this::openExcelCachedFolder, this::reconvertExcelFolder, this::cancelExcelConvert, this::deleteExcelCache);
        this.openingInitial = screenshotFile == null;
        this.favorites = createFavorites();
        this.split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, favorites, new JScrollPane(table));
        this.dividerSaver = new javax.swing.Timer(400, event -> saveDivider());
        this.dividerSaver.setRepeats(false);
        this.searchRenderTimer = new javax.swing.Timer(300, event -> {
            if (searchMode && activeSearch != null && activeSearch.dirty()) {
                renderActiveSearch(false);
            }
        });
        this.searchRenderTimer.setRepeats(true);
        build();
    }

    private FavoritesPanel createFavorites() {
        FavoriteTree loaded;
        String loadError = null;
        try {
            loaded = FavoritesStore.load(config.favoritesFile());
        } catch (IOException e) {
            loaded = new FavoriteTree();
            loadError = Messages.ERR_FAV_LOAD;
        }
        FavoritesPanel panel = new FavoritesPanel(
                loaded, config.favoritesFile(), this::openFavorite, this::showBanner, inputHistory);
        panel.setCurrentPathSupplier(() -> controller.currentPath() == null ? null : controller.currentPath().toString());
        panel.setOpenInExplorer(path -> openFolderInExplorer(PathStrings.parse(path, null)));
        panel.setIndexFolder(this::startIndex);
        panel.setExcelConvertFolder(this::startExcelConvert);
        if (loadError != null) {
            String message = loadError;
            SwingUtilities.invokeLater(() -> showBanner(message));
        }
        return panel;
    }

    private void openFavorite(String pathText) {
        try {
            controller.open(PathStrings.parse(pathText, null), true, false);
        } catch (RuntimeException e) {
            showBanner(Messages.ERR_BAD_PATH);
        }
    }

    public ExplorerController controller() {
        return controller;
    }

    private void build() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(760, 480));
        if (screenshotFile != null) {
            setBounds(16, 16, 1240, 760);
        } else {
            setSize(1100, 700);
            setLocationRelativeTo(null);
        }
        setIconImages(Icons.appIcons());
        setJMenuBar(menu());

        split.setContinuousLayout(true);
        split.setResizeWeight(0);
        split.setDividerLocation(config.favoritesDivider());
        split.setName("favoritesSplit");
        split.addPropertyChangeListener(JSplitPane.DIVIDER_LOCATION_PROPERTY, event -> {
            if (split.getDividerLocation() >= 120) {
                dividerSaver.restart();
            }
        });

        JPanel root = new JPanel(new BorderLayout(0, 0));
        root.add(toolbar(), BorderLayout.NORTH);
        root.add(split, BorderLayout.CENTER);
        root.add(statusBar(), BorderLayout.SOUTH);
        setContentPane(root);
        configureTable(table, model, "fileTable", false);
        tabs.addTab(Messages.TAB_LIST, wrapFileTableWithNameFilter(table, new JScrollPane(table), "listFilter"));
        tabs.addTab(Messages.TAB_INDEX, indexPanel);
        tabs.addTab(Messages.TAB_EXCEL_CACHE, excelCachePanel);
        tabs.setName("mainTabs");
        tabs.putClientProperty(FlatClientProperties.TABBED_PANE_TAB_CLOSE_CALLBACK,
                (IntConsumer) this::closeResultTabAt);
        tabs.addChangeListener(e -> {
            if (tabs.getSelectedComponent() == indexPanel) {
                refreshIndex();
            }
            if (tabs.getSelectedComponent() == excelCachePanel) {
                refreshExcelCache();
            }
            refreshStatusForSelectedTab();
        });
        tabs.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                maybeShowTabsPopup(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                maybeShowTabsPopup(e);
            }
        });
        split.setRightComponent(tabs);
        refreshIndex();
        refreshExcelCache();
        excelGrepButton.setEnabled(false);
        installKeys();
        tuneFields();
        applyBannerColors();
        updateThemeButton();
        updateCancelEnabled();
        if (screenshotFile != null) {
            javax.swing.Timer giveUp = new javax.swing.Timer(20_000, e -> {
                if (!captureScheduled) {
                    System.err.println("screenshot: listing did not finish");
                    System.exit(1);
                }
            });
            giveUp.setRepeats(false);
            giveUp.start();
        }

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                dividerSaver.stop();
                saveDivider();
                copyCancel.set(true);
                grepCancel.set(true);
                Process running = grepProcess[0];
                if (running != null) {
                    running.destroyForcibly();
                }
                indexer.shutdown();
                excelConverter.shutdown();
                fileIo.shutdownNow();
                grepIo.shutdownNow();
                fileCache.close();
                indexCatalog.close();
                excelCatalog.close();
                inputHistory.close();
                controller.shutdown();
                cache.close();
            }
        });
    }

    public void start(Path path) {
        SwingUtilities.invokeLater(() -> split.setDividerLocation(config.favoritesDivider()));
        controller.open(path, true, false);
    }

    private JMenuBar menu() {
        JMenuBar bar = new JMenuBar();
        JMenu file = new JMenu(Messages.MENU_FILE);
        JMenuItem openConfig = new JMenuItem(Messages.MENU_OPEN_CONFIG);
        openConfig.addActionListener(e -> openConfigDir());
        JMenuItem exportFavorites = new JMenuItem(Messages.MENU_FAV_EXPORT);
        exportFavorites.addActionListener(e -> favorites.exportFavorites());
        JMenuItem importFavorites = new JMenuItem(Messages.MENU_FAV_IMPORT);
        importFavorites.addActionListener(e -> favorites.importFavorites());
        JMenuItem exit = new JMenuItem(Messages.MENU_EXIT);
        exit.addActionListener(e -> dispatchEvent(new WindowEvent(this, WindowEvent.WINDOW_CLOSING)));
        file.add(exportFavorites);
        file.add(importFavorites);
        file.addSeparator();
        JMenuItem openFileCache = new JMenuItem(Messages.MENU_OPEN_FILE_CACHE);
        openFileCache.addActionListener(e -> openFileCacheFolder());
        JMenuItem clearFileCache = new JMenuItem(Messages.MENU_CLEAR_FILE_CACHE);
        clearFileCache.addActionListener(e -> clearFileCache());
        JMenuItem clearHistory = new JMenuItem(Messages.MENU_CLEAR_HISTORY);
        clearHistory.addActionListener(e -> clearInputHistory());
        file.add(openFileCache);
        file.add(clearFileCache);
        file.add(clearHistory);
        file.addSeparator();
        file.add(openConfig);
        file.addSeparator();
        file.add(exit);

        JMenu view = new JMenu(Messages.MENU_VIEW);
        JMenuItem refresh = new JMenuItem(Messages.REFRESH);
        refresh.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0));
        refresh.addActionListener(e -> controller.refresh());
        JMenuItem excelCurrent = new JMenuItem(Messages.MENU_EXCEL_CURRENT);
        excelCurrent.addActionListener(e -> {
            if (controller.currentPath() != null) {
                startExcelConvert(controller.currentPath().toString());
            }
        });
        JMenuItem indexCurrent = new JMenuItem(Messages.MENU_INDEX_CURRENT);
        indexCurrent.addActionListener(e -> {
            if (controller.currentPath() != null) {
                startIndex(controller.currentPath().toString());
            }
        });
        JMenuItem closeAllSearch = new JMenuItem(Messages.MENU_CLOSE_ALL_SEARCH);
        closeAllSearch.setName("closeAllSearchTabs");
        closeAllSearch.addActionListener(e -> closeAllSearchTabs());
        darkItem.addActionListener(e -> toggleTheme());
        view.add(refresh);
        view.add(indexCurrent);
        view.add(excelCurrent);
        view.add(closeAllSearch);
        view.add(darkItem);

        JMenu settings = new JMenu(Messages.MENU_SETTINGS);
        JMenuItem setEditor = new JMenuItem(Messages.MENU_SET_EDITOR);
        setEditor.addActionListener(e -> configureExternalEditor());
        JMenuItem setRipgrep = new JMenuItem(Messages.MENU_SET_RIPGREP);
        setRipgrep.addActionListener(e -> configureRipgrepPath());
        JMenuItem setListFileOpen = new JMenuItem(Messages.MENU_SET_LIST_FILE_OPEN);
        setListFileOpen.addActionListener(e -> configureListFileOpen());
        settings.add(setEditor);
        settings.add(setRipgrep);
        settings.add(setListFileOpen);

        JMenu help = new JMenu(Messages.MENU_HELP);
        JMenuItem about = new JMenuItem(Messages.MENU_ABOUT);
        about.addActionListener(e -> JOptionPane.showMessageDialog(
                this,
                Messages.APP_NAME + " 1.0.0\n" + Messages.SUBTITLE + "\n" + Messages.CACHE_LABEL + cache.description(),
                Messages.APP_NAME,
                JOptionPane.INFORMATION_MESSAGE));
        help.add(about);

        bar.add(file);
        bar.add(view);
        bar.add(settings);
        bar.add(help);
        return bar;
    }

    private JComponent toolbar() {
        JPanel box = new JPanel();
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setBorder(BorderFactory.createEmptyBorder(8, 10, 6, 10));

        JPanel nav = row();
        configureButton(back, Messages.TIP_BACK, e -> controller.back());
        configureButton(forward, Messages.TIP_FORWARD, e -> controller.forward());
        configureButton(up, Messages.TIP_UP, e -> controller.up());
        useArrow(back, ArrowIcon.Dir.LEFT, Messages.BACK);
        useArrow(forward, ArrowIcon.Dir.RIGHT, Messages.FORWARD);
        useArrow(up, ArrowIcon.Dir.UP, Messages.UP);
        address.setGrowHorizontally(true);
        address.setPlaceholder(Messages.ADDRESS_PLACEHOLDER);
        address.setToolTipText(Messages.TIP_ADDRESS);
        address.setName("address");
        address.setHistory(inputHistory.list(InputHistory.Bucket.PATH));
        address.setOnDelete(value -> deleteHistory(InputHistory.Bucket.PATH, value, address));
        address.setOnClear(() -> clearFieldHistory(InputHistory.Bucket.PATH, address));
        address.addActionListener(e -> {
            if (suppressAddressNavigate) {
                return;
            }
            // Tab clicks / focus loss must not navigate — that reopens the folder and forces the list tab.
            if (SearchTriggers.addressShouldNavigate(
                    e, address.isAdjusting(), address.consumeEnterCommit(), address.consumePopupCommit())) {
                goAddress();
            }
        });
        JButton go = new JButton(Messages.GO);
        configureButton(go, Messages.TIP_ADDRESS, e -> goAddress());
        JButton refresh = new JButton(Messages.REFRESH);
        configureButton(refresh, Messages.TIP_REFRESH, e -> controller.refresh());
        configureButton(theme, Messages.TIP_THEME, e -> toggleTheme());
        nav.add(back);
        nav.add(Box.createHorizontalStrut(4));
        nav.add(forward);
        nav.add(Box.createHorizontalStrut(4));
        nav.add(up);
        nav.add(Box.createHorizontalStrut(8));
        nav.add(address);
        nav.add(Box.createHorizontalStrut(6));
        nav.add(go);
        nav.add(Box.createHorizontalStrut(4));
        nav.add(refresh);
        nav.add(Box.createHorizontalStrut(4));
        nav.add(theme);

        wirePattern(includeFile, InputHistory.Bucket.INCLUDE_FILE, Messages.INCLUDE_FILE_PLACEHOLDER, Messages.TIP_INCLUDE_FILE, "includeFile");
        wirePattern(excludeFile, InputHistory.Bucket.EXCLUDE_FILE, Messages.EXCLUDE_FILE_PLACEHOLDER, Messages.TIP_EXCLUDE_FILE, "excludeFile");
        wirePattern(includeDir, InputHistory.Bucket.INCLUDE_DIR, Messages.INCLUDE_DIR_PLACEHOLDER, Messages.TIP_INCLUDE_DIR, "includeDir");
        wirePattern(excludeDir, InputHistory.Bucket.EXCLUDE_DIR, Messages.EXCLUDE_DIR_PLACEHOLDER, Messages.TIP_EXCLUDE_DIR, "excludeDir");
        wirePattern(includeExt, InputHistory.Bucket.EXTENSION, Messages.INCLUDE_EXT_PLACEHOLDER, Messages.TIP_INCLUDE_EXT, "includeExt");
        wirePattern(excludeExt, InputHistory.Bucket.EXCLUDE_EXTENSION, Messages.EXCLUDE_EXT_PLACEHOLDER, Messages.TIP_EXCLUDE_EXT, "excludeExt");
        JButton searchButton = new JButton(Messages.SEARCH);
        configureButton(searchButton, Messages.TIP_SEARCH, e -> startSearch(true, isCtrlDown(e)));
        configureButton(cancelSearch, Messages.TIP_CANCEL, e -> cancelCurrent());
        searchSubfolders.setToolTipText(Messages.TIP_SEARCH_SUBFOLDERS);
        searchSubfolders.setOpaque(false);
        searchSubfolders.setName("searchSubfolders");
        searchSubfolders.setSelected(config.searchSubfolders());
        searchSubfolders.addActionListener(e -> {
            config.setSearchSubfolders(searchSubfolders.isSelected());
            try {
                config.save();
            } catch (IOException ignored) {
                // The choice still applies for this session.
            }
        });
        JPanel patternGrid = new JPanel(new GridBagLayout());
        patternGrid.setOpaque(false);
        patternGrid.setAlignmentX(Component.LEFT_ALIGNMENT);
        addFilterRow(patternGrid, 0, Messages.INCLUDE_ROW, includeFile, includeDir, includeExt);
        GridBagConstraints includeButtons = patternConstraints(4, 0, 0);
        includeButtons.fill = GridBagConstraints.NONE;
        includeButtons.insets = new Insets(0, 4, 4, 0);
        patternGrid.add(searchButton, includeButtons);
        includeButtons.gridx = 5;
        patternGrid.add(cancelSearch, includeButtons);
        addFilterRow(patternGrid, 1, Messages.EXCLUDE_ROW, excludeFile, excludeDir, excludeExt);
        GridBagConstraints excludeExtras = patternConstraints(4, 1, 0);
        excludeExtras.gridwidth = 2;
        excludeExtras.fill = GridBagConstraints.NONE;
        excludeExtras.insets = new Insets(0, 4, 4, 0);
        patternGrid.add(searchSubfolders, excludeExtras);

        error.setOpaque(true);
        error.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        error.setVisible(false);
        error.setAlignmentX(Component.LEFT_ALIGNMENT);

        box.add(nav);
        box.add(Box.createVerticalStrut(6));
        grepPattern.setGrowHorizontally(true);
        grepPattern.setPlaceholder(Messages.GREP_PLACEHOLDER);
        grepPattern.setToolTipText(Messages.TIP_GREP);
        grepPattern.setName("grepPattern");
        grepPattern.setHistory(inputHistory.list(InputHistory.Bucket.GREP));
        grepPattern.setOnDelete(value -> deleteHistory(InputHistory.Bucket.GREP, value, grepPattern));
        grepPattern.setOnClear(() -> clearFieldHistory(InputHistory.Bucket.GREP, grepPattern));
        grepRegex.setToolTipText(Messages.TIP_GREP_REGEX);
        grepRegex.setOpaque(false);
        grepRegex.setName("grepRegex");
        grepApplyFilters.setToolTipText(Messages.TIP_GREP_APPLY_FILTERS);
        grepApplyFilters.setOpaque(false);
        grepApplyFilters.setName("grepApplyFilters");
        grepApplyFilters.setSelected(config.grepApplyFilters());
        grepApplyFilters.addActionListener(e -> {
            config.setGrepApplyFilters(grepApplyFilters.isSelected());
            try {
                config.save();
            } catch (IOException ignored) {
                // The choice still applies for this session.
            }
        });
        JButton grepButton = new JButton(Messages.GREP);
        configureButton(grepButton, Messages.TIP_GREP, e -> startGrep(true, isCtrlDown(e)));
        configureButton(excelGrepButton, Messages.TIP_EXCEL_GREP, e -> startExcelGrep(true, isCtrlDown(e)));
        excelGrepButton.setName("excelGrep");
        configureButton(cancelGrep, Messages.TIP_CANCEL_GREP, e -> cancelGrepOnly());
        cancelGrep.setEnabled(false);
        cancelGrep.setName("cancelGrep");
        JLabel grepLabel = new JLabel(Messages.GREP_LABEL);
        JPanel grepRow = row();
        grepRow.add(grepLabel);
        grepRow.add(Box.createHorizontalStrut(6));
        grepRow.add(grepPattern);
        grepRow.add(Box.createHorizontalStrut(6));
        grepRow.add(grepRegex);
        grepRow.add(Box.createHorizontalStrut(8));
        grepRow.add(grepApplyFilters);
        grepRow.add(Box.createHorizontalStrut(6));
        grepRow.add(grepButton);
        grepRow.add(Box.createHorizontalStrut(4));
        grepRow.add(excelGrepButton);
        grepRow.add(Box.createHorizontalStrut(4));
        grepRow.add(cancelGrep);
        grepRow.add(Box.createHorizontalGlue());

        patternGrid.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
        grepRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));

        JPanel searchGroup = titledGroup(Messages.SEARCH_GROUP);
        searchGroup.add(patternGrid);

        JPanel grepGroup = titledGroup(Messages.GREP_GROUP);
        grepGroup.add(grepRow);

        box.add(searchGroup);
        box.add(Box.createVerticalStrut(6));
        box.add(grepGroup);
        box.add(Box.createVerticalStrut(6));
        box.add(error);
        return box;
    }

    private static JPanel titledGroup(String title) {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(title),
                BorderFactory.createEmptyBorder(2, 6, 4, 6)));
        return panel;
    }

    private JPanel statusBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
        status.setName("statusBar");
        bar.add(status, BorderLayout.CENTER);
        return bar;
    }

    private JTable createFileTable(FileTableModel tableModel) {
        return new JTable(tableModel) {
            @Override
            public String getToolTipText(MouseEvent event) {
                int view = rowAtPoint(event.getPoint());
                if (view < 0) {
                    return null;
                }
                int modelRow = convertRowIndexToModel(view);
                if (modelRow < 0) {
                    return null;
                }
                return ListedPaths.fullDisplay(tableModel.rowAt(modelRow).path());
            }
        };
    }

    private void configureTable(JTable target, FileTableModel tableModel, String name, boolean showLocation) {
        target.setFillsViewportHeight(true);
        target.setShowVerticalLines(false);
        target.setShowHorizontalLines(true);
        target.setIntercellSpacing(new Dimension(0, 1));
        target.setRowHeight(28);
        target.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        target.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);
        target.setName(name);

        TableRowSorter<FileTableModel> sorter = new TableRowSorter<>(tableModel);
        sorter.setComparator(0, FileRow.BY_NAME);
        sorter.setComparator(1, String.CASE_INSENSITIVE_ORDER);
        sorter.setComparator(3, (Long left, Long right) -> Long.compare(left, right));
        sorter.setComparator(4, (Long left, Long right) -> Long.compare(left, right));
        sorter.setSortKeys(List.of(new javax.swing.RowSorter.SortKey(0, javax.swing.SortOrder.ASCENDING)));
        target.setRowSorter(sorter);

        target.setDefaultRenderer(FileRow.class, new NameRenderer());
        target.setDefaultRenderer(Long.class, new NumberRenderer());

        target.getColumnModel().getColumn(0).setPreferredWidth(420);
        target.getColumnModel().getColumn(1).setPreferredWidth(showLocation ? 280 : 0);
        target.getColumnModel().getColumn(2).setPreferredWidth(90);
        target.getColumnModel().getColumn(3).setPreferredWidth(110);
        target.getColumnModel().getColumn(4).setPreferredWidth(160);
        setLocationColumnVisible(target, showLocation);

        target.setDragEnabled(true);
        target.setTransferHandler(new TransferHandler() {
            @Override
            public int getSourceActions(JComponent component) {
                return COPY;
            }

            @Override
            protected java.awt.datatransfer.Transferable createTransferable(JComponent component) {
                FileRow row = selectedFileRow(target);
                if (row == null || row.kind() != EntryKind.DIRECTORY) {
                    return null;
                }
                return new StringSelection(row.path().toString());
            }
        });
        target.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) {
                    openSelected(target);
                }
            }

            @Override
            public void mousePressed(MouseEvent e) {
                showFileMenu(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                showFileMenu(e);
            }

            private void showFileMenu(MouseEvent e) {
                if (!e.isPopupTrigger()) {
                    return;
                }
                int row = target.rowAtPoint(e.getPoint());
                if (row >= 0 && !target.isRowSelected(row)) {
                    target.setRowSelectionInterval(row, row);
                }
                showContextMenu(target, e.getX(), e.getY(), selectedFileRow(target));
            }
        });
        target.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "open-row");
        target.getActionMap().put("open-row", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                openSelected(target);
            }
        });
    }

    private void installKeys() {
        var root = getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        var actions = getRootPane().getActionMap();
        bind(root, actions, "back", KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, KeyEvent.ALT_DOWN_MASK), () -> controller.back());
        bind(root, actions, "forward", KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, KeyEvent.ALT_DOWN_MASK), () -> controller.forward());
        bind(root, actions, "up", KeyStroke.getKeyStroke(KeyEvent.VK_UP, KeyEvent.ALT_DOWN_MASK), () -> controller.up());
        bind(root, actions, "refresh", KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0), () -> controller.refresh());
        bind(root, actions, "address", KeyStroke.getKeyStroke(KeyEvent.VK_L, KeyEvent.CTRL_DOWN_MASK), () -> address.focusEditor(true));
        bind(root, actions, "find", KeyStroke.getKeyStroke(KeyEvent.VK_F, KeyEvent.CTRL_DOWN_MASK), () -> includeFile.focusEditor(true));
        bind(root, actions, "search", KeyStroke.getKeyStroke(KeyEvent.VK_F3, 0), () -> startSearch(true, false));
        bind(root, actions, "search-new", KeyStroke.getKeyStroke(KeyEvent.VK_F3, KeyEvent.CTRL_DOWN_MASK), () -> startSearch(true, true));
        bind(root, actions, "grep", KeyStroke.getKeyStroke(KeyEvent.VK_F4, 0), () -> startGrep(true, false));
        bind(root, actions, "grep-new", KeyStroke.getKeyStroke(KeyEvent.VK_F4, KeyEvent.CTRL_DOWN_MASK), () -> startGrep(true, true));
        bind(root, actions, "cancel", KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), this::cancelCurrent);
        installTableUpKey(table);
    }

    private static boolean isCtrlDown(ActionEvent event) {
        return event != null && (event.getModifiers() & ActionEvent.CTRL_MASK) != 0;
    }

    private void installTableUpKey(JTable fileTable) {
        fileTable.getInputMap(JComponent.WHEN_FOCUSED)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_BACK_SPACE, 0), "up-folder");
        fileTable.getActionMap().put("up-folder", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                controller.up();
            }
        });
    }

    private static void bind(
            javax.swing.InputMap inputs,
            javax.swing.ActionMap actions,
            String name,
            KeyStroke stroke,
            Runnable runnable
    ) {
        inputs.put(stroke, name);
        actions.put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                runnable.run();
            }
        });
    }

    private void goAddress() {
        if (suppressAddressNavigate) {
            return;
        }
        String text = address.getText();
        try {
            Path parsed = PathStrings.parse(text, controller.currentPath());
            Path current = controller.currentPath();
            // Re-opening the same folder calls onLoadStarted → showListTab and steals search/index tabs.
            // Use the Refresh button to reload.
            if (current != null && PathStrings.cacheKey(current).equals(PathStrings.cacheKey(parsed))) {
                return;
            }
            controller.open(parsed, true, false);
            table.requestFocusInWindow();
        } catch (IllegalArgumentException e) {
            showBanner(text.isBlank() ? Messages.ERR_EMPTY_PATH : Messages.ERR_BAD_PATH);
        }
    }

    private void setAddressDisplay(String displayPath) {
        if (displayPath == null) {
            return;
        }
        if (Objects.equals(address.getText(), displayPath)) {
            return;
        }
        // Combo action events may fire after setText returns; keep the guard until the next EDT turn.
        suppressAddressNavigate = true;
        address.setText(displayPath);
        address.setCaretPosition(displayPath.length());
        SwingUtilities.invokeLater(() -> suppressAddressNavigate = false);
    }

    private void openSelected(JTable source) {
        FileRow row = selectedFileRow(source);
        if (row == null) {
            return;
        }
        if (row.kind() == EntryKind.DIRECTORY || row.kind() == EntryKind.SYMLINK) {
            controller.activate(row.path(), row.kind());
            return;
        }
        openFileBySetting(row);
    }

    private void openFileBySetting(FileRow row) {
        switch (config.listFileOpen()) {
            case EXTERNAL_EDITOR -> openWithExternalEditor(row);
            case LOCAL_CACHE -> openLocalCopy(row);
            case ORIGINAL -> openOriginal(row);
        }
    }

    private JTable activeFileTable() {
        SearchResultTab selected = selectedSearchTab();
        return selected != null ? selected.table() : table;
    }

    private FileTableModel modelOf(JTable source) {
        SearchResultTab tab = SearchResultTab.fromComponent(source);
        return tab != null ? tab.model() : model;
    }

    private SearchResultTab selectedSearchTab() {
        return SearchResultTab.fromComponent(tabs.getSelectedComponent());
    }

    private FileRow selectedFileRow(JTable source) {
        int view = source.getSelectedRow();
        if (view < 0) {
            return null;
        }
        return modelOf(source).rowAt(source.convertRowIndexToModel(view));
    }

    private void addSelectedFavorite() {
        FileRow row = selectedFileRow(activeFileTable());
        if (row == null || row.kind() != EntryKind.DIRECTORY) {
            return;
        }
        favorites.addFromList(row.path().toString());
    }

    private void saveDivider() {
        int location = split.getDividerLocation();
        if (location < 120) {
            return;
        }
        config.setFavoritesDivider(location);
        try {
            config.save();
        } catch (IOException ignored) {
            // The next successful save keeps the position.
        }
    }

    private void toggleTheme() {
        dark = !dark;
        config.setDarkTheme(dark);
        saveDivider();
        Theme.install(dark);
        int location = split.getDividerLocation();
        SwingUtilities.updateComponentTreeUI(this);
        favorites.restyle();
        split.setDividerLocation(location);
        tuneFields();
        applyBannerColors();
        updateThemeButton();
        table.setRowHeight(28);
        forEachSearchTab(tab -> tab.table().setRowHeight(28));
    }

    private void updateThemeButton() {
        theme.setText(dark ? Messages.THEME_LIGHT : Messages.THEME_DARK);
        darkItem.setText(dark ? Messages.THEME_LIGHT : Messages.MENU_TOGGLE_THEME);
    }

    private void tuneFields() {
        int fieldHeight = Math.max(address.getPreferredSize().height, includeFile.getPreferredSize().height);
        address.setMinimumSize(new Dimension(160, fieldHeight));
        address.setMaximumSize(new Dimension(Integer.MAX_VALUE, fieldHeight));
        for (HistoryField field : List.of(
                includeFile, excludeFile, includeDir, excludeDir, includeExt, excludeExt)) {
            field.setMinimumSize(new Dimension(120, fieldHeight));
            field.setPreferredSize(new Dimension(220, fieldHeight));
            field.setMaximumSize(new Dimension(Integer.MAX_VALUE, fieldHeight));
        }
        address.setAlignmentX(Component.LEFT_ALIGNMENT);
        includeFile.setAlignmentX(Component.LEFT_ALIGNMENT);
    }

    private void applyBannerColors() {
        if (dark) {
            error.setBackground(new Color(0x3F1D1D));
            error.setForeground(new Color(0xF5C2C2));
        } else {
            error.setBackground(new Color(0xFDECEC));
            error.setForeground(new Color(0x9B1C1C));
        }
    }

    private void showBanner(String message) {
        error.setText(message);
        error.setVisible(true);
        error.revalidate();
    }

    private void clearBanner() {
        error.setVisible(false);
        error.setText(" ");
    }

    private void setLocationColumnVisible(JTable target, boolean visible) {
        TableColumn column = target.getColumn(Messages.COL_LOCATION);
        if (visible) {
            column.setMinWidth(80);
            column.setMaxWidth(4000);
            column.setPreferredWidth(280);
        } else {
            column.setMinWidth(0);
            column.setMaxWidth(0);
            column.setPreferredWidth(0);
        }
    }

    private void showListing(Path directory, List<FileEntry> entries, LoadStatus loadStatus) {
        searchMode = false;
        updateCancelEnabled();
        clearBanner();
        String parent = directory.toString();
        List<FileRow> rows = entries.stream()
                .map(entry -> new FileRow(
                        entry.name(),
                        parent,
                        entry.kind(),
                        entry.size(),
                        entry.modifiedEpochMillis(),
                        directory.resolve(entry.name())))
                .toList();
        browseRows = rows;
        browseStatus = loadStatus;
        renderBrowse();
        selectPending();
        if (!address.isFocusOwner() && !patternFocused()) {
            table.requestFocusInWindow();
        }
        maybeCapture(loadStatus);
    }

    private void selectPending() {
        String name = controller.pendingSelection();
        if (name == null) {
            return;
        }
        for (int i = 0; i < model.getRowCount(); i++) {
            if (name.equals(model.rowAt(i).name())) {
                int view = table.convertRowIndexToView(i);
                if (view >= 0) {
                    table.getSelectionModel().setSelectionInterval(view, view);
                    table.scrollRectToVisible(table.getCellRect(view, 0, true));
                }
                return;
            }
        }
    }

    private void renderActiveSearch(boolean done) {
        if (activeSearch == null) {
            return;
        }
        if (done) {
            activeSearch.finish(activeSearch.scanned(), activeSearch.errors(), activeSearch.elapsed());
        }
        Path root = activeSearch.root() != null ? activeSearch.root() : controller.currentPath();
        activeSearch.renderTable(
                root,
                true,
                config.settings().searchMaxResults());
        if (selectedSearchTab() == activeSearch || tabs.getSelectedComponent() == activeSearch.tabComponent()) {
            status.setText(activeSearch.statusLine(config.settings().searchMaxResults()));
        }
    }

    private void rerenderAllSearchTabs() {
        int cap = config.settings().searchMaxResults();
        forEachSearchTab(tab -> {
            Path root = tab.root() != null ? tab.root() : controller.currentPath();
            tab.renderTable(root, true, cap);
        });
        refreshStatusForSelectedTab();
    }

    private void refreshStatusForSelectedTab() {
        SearchResultTab selected = selectedSearchTab();
        if (selected != null) {
            status.setText(selected.statusLine(config.settings().searchMaxResults()));
            return;
        }
        GrepResultTab grep = selectedGrepTab();
        if (grep != null) {
            status.setText(grepStatusLine(grep));
            return;
        }
        ExcelGrepResultTab excelGrep = selectedExcelGrepTab();
        if (excelGrep != null) {
            status.setText(excelGrepStatusLine(excelGrep));
            return;
        }
        if (tabs.getSelectedComponent() == indexPanel || tabs.getSelectedComponent() == excelCachePanel) {
            return;
        }
        if (!searchMode && !grepMode && !excelGrepMode) {
            renderBrowse();
        }
    }

    private static String grepStatusLine(GrepResultTab tab) {
        String base = Messages.grepHits(tab.model().hitCount(), tab.elapsed());
        if (!tab.finished()) {
            return Messages.GREPPING + " " + base;
        }
        if (tab.truncated()) {
            return Messages.GREP_DONE + " · " + base + " · " + Messages.GREP_TRUNCATED;
        }
        return Messages.GREP_DONE + " · " + base;
    }

    private static String excelGrepStatusLine(ExcelGrepResultTab tab) {
        String base = Messages.excelGrepHits(tab.model().hitCount(), tab.elapsed());
        if (!tab.finished()) {
            return Messages.EXCEL_GREPPING + " " + base;
        }
        if (tab.truncated()) {
            return Messages.EXCEL_GREP_DONE + " · " + base + " · " + Messages.GREP_TRUNCATED;
        }
        return Messages.EXCEL_GREP_DONE + " · " + base;
    }

    private void rerenderAllGrepTabs() {
        for (int i = 0; i < tabs.getTabCount(); i++) {
            GrepResultTab tab = GrepResultTab.fromComponent(tabs.getComponentAt(i));
            if (tab != null) {
                tab.setRelativePaths(true);
            }
        }
        refreshStatusForSelectedTab();
    }

    private void forEachSearchTab(java.util.function.Consumer<SearchResultTab> action) {
        for (int i = 0; i < tabs.getTabCount(); i++) {
            SearchResultTab tab = SearchResultTab.fromComponent(tabs.getComponentAt(i));
            if (tab != null) {
                action.accept(tab);
            }
        }
    }

    private SearchResultTab openNewSearchTab() {
        searchTabSeq++;
        String title = Messages.TAB_SEARCH + " " + searchTabSeq;
        FileTableModel tabModel = new FileTableModel();
        JTable tabTable = createFileTable(tabModel);
        configureTable(tabTable, tabModel, "searchTable-" + searchTabSeq, true);
        installTableUpKey(tabTable);
        JScrollPane scroll = new JScrollPane(tabTable);
        JComponent host = wrapFileTableWithNameFilter(tabTable, scroll, "searchFilter-" + searchTabSeq);
        host.putClientProperty(
                FlatClientProperties.TABBED_PANE_TAB_CLOSE_TOOLTIPTEXT,
                Messages.TIP_CLOSE_TAB);
        SearchResultTab tab = new SearchResultTab(tabModel, tabTable, scroll, host, title);
        // Keep search tabs to the right of List / Index.
        tabs.addTab(title, host);
        tabs.setSelectedComponent(host);
        return tab;
    }

    private JComponent wrapFileTableWithNameFilter(JTable table, JScrollPane scroll, String filterName) {
        JTextField nameFilter = TabFilterSupport.textField(Messages.RESULT_FILTER_NAME, filterName);
        nameFilter.setToolTipText(Messages.TIP_RESULT_FILTER_NAME);
        TabFilterSupport.onChange(nameFilter, () -> TabFilterSupport.applyFileNameFilter(table, nameFilter.getText()));
        return TabFilterSupport.wrap(TabFilterSupport.bar(nameFilter), scroll);
    }

    private void closeResultTabAt(int index) {
        if (index < 0 || index >= tabs.getTabCount()) {
            return;
        }
        java.awt.Component component = tabs.getComponentAt(index);
        SearchResultTab search = SearchResultTab.fromComponent(component);
        if (search != null) {
            cancelSearchIfClosing(search);
            if (search == activeSearch) {
                activeSearch = null;
            }
            tabs.removeTabAt(index);
            return;
        }
        GrepResultTab grep = GrepResultTab.fromComponent(component);
        if (grep != null) {
            cancelGrepIfClosing(grep);
            if (grep == activeGrep) {
                activeGrep = null;
            }
            tabs.removeTabAt(index);
            return;
        }
        ExcelGrepResultTab excelGrep = ExcelGrepResultTab.fromComponent(component);
        if (excelGrep != null) {
            cancelExcelGrepIfClosing(excelGrep);
            if (excelGrep == activeExcelGrep) {
                activeExcelGrep = null;
            }
            tabs.removeTabAt(index);
        }
    }

    private void closeAllSearchTabs() {
        boolean cancelled = false;
        if (searchMode && activeSearch != null && !activeSearch.finished()) {
            controller.cancel();
            searchMode = false;
            searchRenderTimer.stop();
            updateCancelEnabled();
            cancelled = true;
        }
        if (grepMode || excelGrepMode) {
            cancelGrepProcess();
            cancelled = true;
        }
        activeSearch = null;
        activeGrep = null;
        activeExcelGrep = null;
        for (int i = tabs.getTabCount() - 1; i >= 0; i--) {
            java.awt.Component component = tabs.getComponentAt(i);
            if (SearchResultTab.fromComponent(component) != null
                    || GrepResultTab.fromComponent(component) != null
                    || ExcelGrepResultTab.fromComponent(component) != null) {
                tabs.removeTabAt(i);
            }
        }
        if (cancelled) {
            status.setText(Messages.CANCELLED);
        }
        showListTab();
        if (!cancelled) {
            refreshStatusForSelectedTab();
        }
    }

    private void maybeShowTabsPopup(MouseEvent e) {
        if (!e.isPopupTrigger()) {
            return;
        }
        int index = tabs.indexAtLocation(e.getX(), e.getY());
        if (index >= 0) {
            tabs.setSelectedIndex(index);
        }
        boolean hasClosable = false;
        for (int i = 0; i < tabs.getTabCount(); i++) {
            java.awt.Component component = tabs.getComponentAt(i);
            if (SearchResultTab.fromComponent(component) != null
                    || GrepResultTab.fromComponent(component) != null
                    || ExcelGrepResultTab.fromComponent(component) != null) {
                hasClosable = true;
                break;
            }
        }
        JPopupMenu menu = new JPopupMenu();
        JMenuItem closeAll = new JMenuItem(Messages.MENU_CLOSE_ALL_SEARCH);
        closeAll.setEnabled(hasClosable);
        closeAll.addActionListener(ev -> closeAllSearchTabs());
        menu.add(closeAll);
        menu.show(tabs, e.getX(), e.getY());
    }

    private GrepResultTab selectedGrepTab() {
        return GrepResultTab.fromComponent(tabs.getSelectedComponent());
    }

    private GrepResultTab openNewGrepTab() {
        grepTabSeq++;
        String title = Messages.TAB_GREP + " " + grepTabSeq;
        GrepTableModel tabModel = new GrepTableModel();
        JTable tabTable = new JTable(tabModel) {
            @Override
            public String getToolTipText(MouseEvent event) {
                int view = rowAtPoint(event.getPoint());
                if (view < 0) {
                    return null;
                }
                int modelRow = convertRowIndexToModel(view);
                if (modelRow < 0) {
                    return null;
                }
                return ListedPaths.fullDisplay(tabModel.hitAt(modelRow).path());
            }
        };
        configureGrepTable(tabTable, tabModel, "grepTable-" + grepTabSeq);
        JScrollPane scroll = new JScrollPane(tabTable);
        JTextField nameFilter = TabFilterSupport.textField(
                Messages.RESULT_FILTER_NAME, "grepNameFilter-" + grepTabSeq);
        nameFilter.setToolTipText(Messages.TIP_RESULT_FILTER_NAME);
        JTextField contentFilter = TabFilterSupport.textField(
                Messages.RESULT_FILTER_CONTENT, "grepContentFilter-" + grepTabSeq);
        contentFilter.setToolTipText(Messages.TIP_RESULT_FILTER_CONTENT);
        Runnable apply = () -> TabFilterSupport.applyGrepFilters(
                tabTable, nameFilter.getText(), contentFilter.getText());
        TabFilterSupport.onChange(nameFilter, apply);
        TabFilterSupport.onChange(contentFilter, apply);
        JComponent host = TabFilterSupport.wrap(TabFilterSupport.bar(nameFilter, contentFilter), scroll);
        host.putClientProperty(
                FlatClientProperties.TABBED_PANE_TAB_CLOSE_TOOLTIPTEXT,
                Messages.TIP_CLOSE_TAB);
        GrepResultTab tab = new GrepResultTab(tabModel, tabTable, scroll, host, title);
        tabs.addTab(title, host);
        tabs.setSelectedComponent(host);
        return tab;
    }

    private void configureGrepTable(JTable target, GrepTableModel tableModel, String name) {
        target.setFillsViewportHeight(true);
        target.setShowVerticalLines(false);
        target.setShowHorizontalLines(true);
        target.setIntercellSpacing(new Dimension(0, 1));
        target.setRowHeight(28);
        target.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        target.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);
        target.setName(name);
        TableRowSorter<GrepTableModel> sorter = new TableRowSorter<>(tableModel);
        sorter.setComparator(2, Comparator.comparingInt(value -> (Integer) value));
        target.setRowSorter(sorter);
        target.getColumnModel().getColumn(0).setPreferredWidth(220);
        target.getColumnModel().getColumn(1).setPreferredWidth(280);
        target.getColumnModel().getColumn(2).setPreferredWidth(60);
        target.getColumnModel().getColumn(3).setPreferredWidth(480);
        target.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) {
                    openSelectedGrep(target);
                }
            }

            @Override
            public void mousePressed(MouseEvent e) {
                showGrepMenu(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                showGrepMenu(e);
            }

            private void showGrepMenu(MouseEvent e) {
                if (!e.isPopupTrigger()) {
                    return;
                }
                int row = target.rowAtPoint(e.getPoint());
                if (row >= 0 && !target.isRowSelected(row)) {
                    target.setRowSelectionInterval(row, row);
                }
                GrepResultTab tab = GrepResultTab.fromComponent(target);
                GrepHit hit = tab == null ? null : tab.selectedHit();
                if (hit == null && row >= 0) {
                    int modelRow = target.convertRowIndexToModel(row);
                    if (modelRow >= 0) {
                        hit = tableModel.hitAt(modelRow);
                    }
                }
                showGrepContextMenu(target, e.getX(), e.getY(), hit);
            }
        });
        target.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "open-grep-row");
        target.getActionMap().put("open-grep-row", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                openSelectedGrep(target);
            }
        });
    }

    private void openSelectedGrep(JTable source) {
        GrepResultTab tab = GrepResultTab.fromComponent(source);
        GrepHit hit = tab == null ? null : tab.selectedHit();
        if (hit == null) {
            return;
        }
        FileRow row = fileRowFor(hit);
        if (ExternalEditor.isConfigured(config.externalEditor())) {
            openWithExternalEditor(row);
        } else {
            openOriginal(row);
        }
    }

    private static FileRow fileRowFor(GrepHit hit) {
        Path path = hit.path();
        String name = ListedPaths.fileName(path);
        return new FileRow(name, "", EntryKind.FILE, -1, -1, path);
    }

    private void showGrepContextMenu(java.awt.Component owner, int x, int y, GrepHit hit) {
        if (hit == null) {
            return;
        }
        FileRow row = fileRowFor(hit);
        JPopupMenu menu = contextMenu(row);
        menu.addSeparator();
        JMenuItem copyContent = new JMenuItem(Messages.COPY_LINE_CONTENT);
        String text = hit.text();
        copyContent.addActionListener(e -> {
            java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(text), null);
            status.setText(Messages.copied(1));
        });
        menu.add(copyContent);
        menu.show(owner, x, y);
    }

    private void startGrep(boolean remember, boolean newTab) {
        String pattern = grepPattern.getText();
        if (pattern == null || pattern.isBlank()) {
            showBanner(Messages.GREP_EMPTY_PATTERN);
            return;
        }
        Path root = controller.currentPath();
        if (root == null) {
            showBanner(Messages.ERR_BAD_PATH);
            return;
        }
        if (remember) {
            inputHistory.remember(InputHistory.Bucket.GREP, pattern);
            grepPattern.setHistory(inputHistory.list(InputHistory.Bucket.GREP));
            if (grepApplyFilters.isSelected()) {
                rememberPattern(includeFile, InputHistory.Bucket.INCLUDE_FILE);
                rememberPattern(excludeFile, InputHistory.Bucket.EXCLUDE_FILE);
                rememberPattern(includeDir, InputHistory.Bucket.INCLUDE_DIR);
                rememberPattern(excludeDir, InputHistory.Bucket.EXCLUDE_DIR);
                rememberPattern(includeExt, InputHistory.Bucket.EXTENSION);
                rememberPattern(excludeExt, InputHistory.Bucket.EXCLUDE_EXTENSION);
            }
        }
        if (grepMode || excelGrepMode) {
            cancelGrepProcess();
        }
        GrepResultTab tab = resolveGrepTab(newTab);
        activeGrep = tab;
        tab.reset(root, pattern.trim(), true);
        grepCancel.set(false);
        grepMode = true;
        updateCancelEnabled();
        status.setText(Messages.GREPPING);
        boolean applyFilters = grepApplyFilters.isSelected();
        ExtensionFilter filter = applyFilters ? currentFilter() : ExtensionFilter.all();
        RipgrepRunner.Options options = new RipgrepRunner.Options(
                config.ripgrepPath(),
                pattern.trim(),
                grepRegex.isSelected(),
                root,
                searchSubfolders.isSelected(),
                applyFilters ? filter.extensions() : List.of(),
                applyFilters ? filter.excluded() : List.of(),
                applyFilters ? RipgrepRunner.splitTokens(includeFile.getText()) : List.of(),
                applyFilters ? RipgrepRunner.splitTokens(excludeFile.getText()) : List.of(),
                applyFilters ? RipgrepRunner.splitTokens(includeDir.getText()) : List.of(),
                applyFilters ? RipgrepRunner.splitTokens(excludeDir.getText()) : List.of(),
                config.excludedDirectories(),
                config.settings().searchMaxResults());
        long started = System.currentTimeMillis();
        GrepResultTab jobTab = tab;
        java.util.List<GrepHit> batch = new java.util.ArrayList<>();
        Object batchLock = new Object();
        javax.swing.Timer flush = new javax.swing.Timer(120, e -> {
            java.util.List<GrepHit> snapshot;
            synchronized (batchLock) {
                if (batch.isEmpty()) {
                    return;
                }
                snapshot = new java.util.ArrayList<>(batch);
                batch.clear();
            }
            if (activeGrep == jobTab) {
                jobTab.addHits(snapshot);
                if (selectedGrepTab() == jobTab) {
                    status.setText(grepStatusLine(jobTab));
                }
            }
        });
        flush.start();
        grepIo.submit(() -> {
            try {
                boolean truncated = RipgrepRunner.run(
                        options,
                        grepCancel::get,
                        hit -> {
                            synchronized (batchLock) {
                                batch.add(hit);
                            }
                        },
                        grepProcess);
                long elapsed = System.currentTimeMillis() - started;
                SwingUtilities.invokeLater(() -> {
                    flush.stop();
                    java.util.List<GrepHit> rest;
                    synchronized (batchLock) {
                        rest = new java.util.ArrayList<>(batch);
                        batch.clear();
                    }
                    if (activeGrep == jobTab) {
                        if (!rest.isEmpty()) {
                            jobTab.addHits(rest);
                        }
                        jobTab.complete(elapsed, truncated);
                        grepMode = false;
                        grepProcess[0] = null;
                        updateCancelEnabled();
                        if (selectedGrepTab() == jobTab) {
                            status.setText(grepStatusLine(jobTab));
                        }
                    }
                });
            } catch (CancellationException e) {
                long elapsed = System.currentTimeMillis() - started;
                SwingUtilities.invokeLater(() -> {
                    flush.stop();
                    if (activeGrep == jobTab) {
                        jobTab.complete(elapsed, false);
                        grepMode = false;
                        grepProcess[0] = null;
                        updateCancelEnabled();
                        status.setText(Messages.GREP_CANCELLED);
                    }
                });
            } catch (Exception e) {
                String detail = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                SwingUtilities.invokeLater(() -> {
                    flush.stop();
                    grepMode = false;
                    grepProcess[0] = null;
                    updateCancelEnabled();
                    showBanner(Messages.ERR_RIPGREP + ": " + detail);
                });
            }
        });
    }

    private void startExcelGrep(boolean remember, boolean newTab) {
        String pattern = grepPattern.getText();
        if (pattern == null || pattern.isBlank()) {
            showBanner(Messages.GREP_EMPTY_PATTERN);
            return;
        }
        Path root = controller.currentPath();
        if (root == null) {
            showBanner(Messages.ERR_BAD_PATH);
            return;
        }
        String pathKey = PathStrings.cacheKey(root);
        ExcelCacheRecord covering = excelCatalog.findCovering(pathKey, true).orElse(null);
        if (covering == null) {
            showBanner(Messages.EXCEL_GREP_UNAVAILABLE);
            updateExcelGrepEnabled();
            return;
        }
        Path cacheSearchRoot = ExcelCachePaths.resolveDirectory(excelConverter.cacheRoot(), root.toString());
        if (!Files.isDirectory(cacheSearchRoot)) {
            // Converted root exists but this subfolder has no mirrored cache dir yet.
            try {
                Files.createDirectories(cacheSearchRoot);
            } catch (IOException ignored) {
                // rg will simply find nothing if the path is missing.
            }
        }
        if (remember) {
            inputHistory.remember(InputHistory.Bucket.GREP, pattern);
            grepPattern.setHistory(inputHistory.list(InputHistory.Bucket.GREP));
        }
        if (grepMode || excelGrepMode) {
            cancelGrepProcess();
        }
        ExcelGrepResultTab tab = resolveExcelGrepTab(newTab);
        activeExcelGrep = tab;
        tab.reset(root, pattern.trim(), true);
        grepCancel.set(false);
        excelGrepMode = true;
        grepMode = false;
        updateCancelEnabled();
        status.setText(Messages.EXCEL_GREPPING);
        RipgrepRunner.Options options = new RipgrepRunner.Options(
                config.ripgrepPath(),
                pattern.trim(),
                grepRegex.isSelected(),
                cacheSearchRoot,
                searchSubfolders.isSelected(),
                List.of("txt"),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                config.settings().searchMaxResults());
        long started = System.currentTimeMillis();
        ExcelGrepResultTab jobTab = tab;
        Path cacheRoot = excelConverter.cacheRoot();
        java.util.List<ExcelGrepHit> batch = new java.util.ArrayList<>();
        Object batchLock = new Object();
        javax.swing.Timer flush = new javax.swing.Timer(120, e -> {
            java.util.List<ExcelGrepHit> snapshot;
            synchronized (batchLock) {
                if (batch.isEmpty()) {
                    return;
                }
                snapshot = new java.util.ArrayList<>(batch);
                batch.clear();
            }
            if (activeExcelGrep == jobTab) {
                jobTab.addHits(snapshot);
                if (selectedExcelGrepTab() == jobTab) {
                    status.setText(excelGrepStatusLine(jobTab));
                }
            }
        });
        flush.start();
        grepIo.submit(() -> {
            try {
                boolean truncated = RipgrepRunner.run(
                        options,
                        grepCancel::get,
                        hit -> {
                            ExcelGrepHit mapped = mapExcelHit(cacheRoot, hit);
                            synchronized (batchLock) {
                                batch.add(mapped);
                            }
                        },
                        grepProcess);
                long elapsed = System.currentTimeMillis() - started;
                SwingUtilities.invokeLater(() -> {
                    flush.stop();
                    java.util.List<ExcelGrepHit> rest;
                    synchronized (batchLock) {
                        rest = new java.util.ArrayList<>(batch);
                        batch.clear();
                    }
                    if (activeExcelGrep == jobTab) {
                        if (!rest.isEmpty()) {
                            jobTab.addHits(rest);
                        }
                        jobTab.complete(elapsed, truncated);
                        excelGrepMode = false;
                        grepProcess[0] = null;
                        updateCancelEnabled();
                        if (selectedExcelGrepTab() == jobTab) {
                            status.setText(excelGrepStatusLine(jobTab));
                        }
                    }
                });
            } catch (CancellationException e) {
                long elapsed = System.currentTimeMillis() - started;
                SwingUtilities.invokeLater(() -> {
                    flush.stop();
                    if (activeExcelGrep == jobTab) {
                        jobTab.complete(elapsed, false);
                        excelGrepMode = false;
                        grepProcess[0] = null;
                        updateCancelEnabled();
                        status.setText(Messages.EXCEL_GREP_CANCELLED);
                    }
                });
            } catch (Exception e) {
                String detail = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                SwingUtilities.invokeLater(() -> {
                    flush.stop();
                    excelGrepMode = false;
                    grepProcess[0] = null;
                    updateCancelEnabled();
                    showBanner(Messages.ERR_RIPGREP + ": " + detail);
                });
            }
        });
    }

    private ExcelGrepHit mapExcelHit(Path cacheRoot, GrepHit hit) {
        Path cachePath = hit.path();
        Path original = null;
        try {
            String textRel = ExcelCachePaths.relativeKey(cacheRoot, cachePath);
            ExcelFileRecord mapped = excelCatalog.findByTextRel(textRel).orElse(null);
            if (mapped != null) {
                original = PathStrings.fromCacheKey(mapped.sourceKey());
            }
        } catch (RuntimeException ignored) {
            // Fall back to cache path only.
        }
        return new ExcelGrepHit(original, cachePath, hit.line(), hit.text());
    }

    private ExcelGrepResultTab selectedExcelGrepTab() {
        return ExcelGrepResultTab.fromComponent(tabs.getSelectedComponent());
    }

    private ExcelGrepResultTab openNewExcelGrepTab() {
        excelGrepTabSeq++;
        String title = Messages.TAB_EXCEL_GREP + " " + excelGrepTabSeq;
        ExcelGrepTableModel tabModel = new ExcelGrepTableModel();
        JTable tabTable = new JTable(tabModel) {
            @Override
            public String getToolTipText(MouseEvent event) {
                int view = rowAtPoint(event.getPoint());
                if (view < 0) {
                    return null;
                }
                int modelRow = convertRowIndexToModel(view);
                if (modelRow < 0) {
                    return null;
                }
                ExcelGrepHit hit = tabModel.hitAt(modelRow);
                Path path = hit.originalPath() != null ? hit.originalPath() : hit.cachePath();
                return ListedPaths.fullDisplay(path);
            }
        };
        configureExcelGrepTable(tabTable, tabModel, "excelGrepTable-" + excelGrepTabSeq);
        JScrollPane scroll = new JScrollPane(tabTable);
        JTextField nameFilter = TabFilterSupport.textField(
                Messages.RESULT_FILTER_NAME, "excelGrepNameFilter-" + excelGrepTabSeq);
        nameFilter.setToolTipText(Messages.TIP_RESULT_FILTER_NAME);
        JTextField contentFilter = TabFilterSupport.textField(
                Messages.RESULT_FILTER_CONTENT, "excelGrepContentFilter-" + excelGrepTabSeq);
        contentFilter.setToolTipText(Messages.TIP_RESULT_FILTER_CONTENT);
        Runnable apply = () -> TabFilterSupport.applyGrepFilters(
                tabTable, nameFilter.getText(), contentFilter.getText());
        TabFilterSupport.onChange(nameFilter, apply);
        TabFilterSupport.onChange(contentFilter, apply);
        JComponent host = TabFilterSupport.wrap(TabFilterSupport.bar(nameFilter, contentFilter), scroll);
        host.putClientProperty(
                FlatClientProperties.TABBED_PANE_TAB_CLOSE_TOOLTIPTEXT,
                Messages.TIP_CLOSE_TAB);
        ExcelGrepResultTab tab = new ExcelGrepResultTab(tabModel, tabTable, scroll, host, title);
        tabs.addTab(title, host);
        tabs.setSelectedComponent(host);
        return tab;
    }

    private void configureExcelGrepTable(JTable target, ExcelGrepTableModel tableModel, String name) {
        target.setFillsViewportHeight(true);
        target.setShowVerticalLines(false);
        target.setShowHorizontalLines(true);
        target.setIntercellSpacing(new Dimension(0, 1));
        target.setRowHeight(28);
        target.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        target.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);
        target.setName(name);
        TableRowSorter<ExcelGrepTableModel> sorter = new TableRowSorter<>(tableModel);
        sorter.setComparator(2, Comparator.comparingInt(value -> (Integer) value));
        target.setRowSorter(sorter);
        target.getColumnModel().getColumn(0).setPreferredWidth(220);
        target.getColumnModel().getColumn(1).setPreferredWidth(280);
        target.getColumnModel().getColumn(2).setPreferredWidth(60);
        target.getColumnModel().getColumn(3).setPreferredWidth(480);
        target.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) {
                    openSelectedExcelGrep(target);
                }
            }

            @Override
            public void mousePressed(MouseEvent e) {
                showExcelGrepMenu(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                showExcelGrepMenu(e);
            }

            private void showExcelGrepMenu(MouseEvent e) {
                if (!e.isPopupTrigger()) {
                    return;
                }
                int row = target.rowAtPoint(e.getPoint());
                if (row >= 0 && !target.isRowSelected(row)) {
                    target.setRowSelectionInterval(row, row);
                }
                ExcelGrepResultTab tab = ExcelGrepResultTab.fromComponent(target);
                ExcelGrepHit hit = tab == null ? null : tab.selectedHit();
                if (hit == null && row >= 0) {
                    int modelRow = target.convertRowIndexToModel(row);
                    if (modelRow >= 0) {
                        hit = tableModel.hitAt(modelRow);
                    }
                }
                showExcelGrepContextMenu(target, e.getX(), e.getY(), hit);
            }
        });
        target.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "open-excel-grep-row");
        target.getActionMap().put("open-excel-grep-row", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                openSelectedExcelGrep(target);
            }
        });
    }

    private void openSelectedExcelGrep(JTable source) {
        ExcelGrepResultTab tab = ExcelGrepResultTab.fromComponent(source);
        ExcelGrepHit hit = tab == null ? null : tab.selectedHit();
        if (hit == null) {
            return;
        }
        if (hit.originalPath() != null) {
            openPath(hit.originalPath());
        } else {
            openPath(hit.cachePath());
        }
    }

    private void showExcelGrepContextMenu(java.awt.Component owner, int x, int y, ExcelGrepHit hit) {
        if (hit == null) {
            return;
        }
        JPopupMenu menu = new JPopupMenu();
        JMenuItem original = new JMenuItem(Messages.OPEN_ORIGINAL);
        original.setToolTipText(Messages.TIP_OPEN_ORIGINAL);
        original.setEnabled(hit.originalPath() != null);
        original.addActionListener(e -> openPath(hit.originalPath()));
        menu.add(original);
        JMenuItem cache = new JMenuItem(Messages.OPEN_EXCEL_CACHE_TEXT);
        cache.setToolTipText(Messages.TIP_OPEN_EXCEL_CACHE_TEXT);
        cache.addActionListener(e -> openPath(hit.cachePath()));
        menu.add(cache);
        JMenuItem downloads = new JMenuItem(Messages.COPY_EXCEL_CACHE_DOWNLOADS);
        downloads.setToolTipText(Messages.TIP_COPY_EXCEL_CACHE_DOWNLOADS);
        downloads.addActionListener(e -> copyExcelCacheToDownloads(hit));
        menu.add(downloads);
        menu.addSeparator();
        JMenuItem copyContent = new JMenuItem(Messages.COPY_LINE_CONTENT);
        String text = hit.text();
        copyContent.addActionListener(e -> {
            java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(text), null);
            status.setText(Messages.copied(1));
        });
        menu.add(copyContent);
        menu.show(owner, x, y);
    }

    private void openPath(Path path) {
        if (path == null) {
            return;
        }
        fileIo.submit(() -> {
            try {
                if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                    SwingUtilities.invokeLater(() -> showBanner(Messages.ERR_DESKTOP));
                    return;
                }
                Desktop.getDesktop().open(path.toFile());
                SwingUtilities.invokeLater(() -> status.setText(Messages.OPEN_ORIGINAL + ": " + path));
            } catch (Exception e) {
                String detail = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                SwingUtilities.invokeLater(() -> showBanner(Messages.ERR_OPEN_FILE + ": " + detail));
            }
        });
    }

    private void copyExcelCacheToDownloads(ExcelGrepHit hit) {
        if (hit == null || hit.cachePath() == null) {
            return;
        }
        Path source = hit.cachePath();
        String name = ListedPaths.fileName(source);
        copyCancel.set(false);
        copyRunning = true;
        updateCancelEnabled();
        status.setText(Messages.copying(name, 0, 0));
        fileIo.submit(() -> {
            try {
                Path downloads = downloadsFolder();
                Files.createDirectories(downloads);
                long size = Files.size(source);
                Path dest = uniqueDownloadDest(downloads, name);
                Path temp = dest.resolveSibling(dest.getFileName().toString() + ".part-" + UUID.randomUUID());
                try {
                    copyFileWithProgress(source, temp, size, name);
                    if (copyCancel.get()) {
                        throw new CancellationException();
                    }
                    try {
                        Files.move(temp, dest, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                    } catch (AtomicMoveNotSupportedException e) {
                        Files.move(temp, dest, StandardCopyOption.REPLACE_EXISTING);
                    }
                } finally {
                    Files.deleteIfExists(temp);
                }
                Path finalDest = dest;
                SwingUtilities.invokeLater(() -> status.setText(Messages.copiedToDownloads(1, finalDest.toString())));
            } catch (CancellationException e) {
                SwingUtilities.invokeLater(() -> status.setText(Messages.COPY_CANCELLED));
            } catch (Exception e) {
                String detail = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                SwingUtilities.invokeLater(() -> showBanner(Messages.ERR_DOWNLOADS + ": " + detail));
            } finally {
                copyRunning = false;
                SwingUtilities.invokeLater(this::updateCancelEnabled);
            }
        });
    }

    private void cancelGrepProcess() {
        grepCancel.set(true);
        Process process = grepProcess[0];
        if (process != null) {
            process.destroyForcibly();
        }
        grepMode = false;
        excelGrepMode = false;
    }

    private void cancelGrepOnly() {
        if (!grepMode && !excelGrepMode) {
            return;
        }
        boolean wasExcel = excelGrepMode;
        cancelGrepProcess();
        updateCancelEnabled();
        status.setText(wasExcel ? Messages.EXCEL_GREP_CANCELLED : Messages.GREP_CANCELLED);
    }

    private void updateCancelEnabled() {
        cancelSearch.setEnabled(indexer.hasRunning() || excelConverter.hasRunning()
                || searchMode || copyRunning || grepMode || excelGrepMode);
        cancelGrep.setEnabled(grepMode || excelGrepMode);
    }

    private void cancelGrepIfClosing(GrepResultTab tab) {
        if (tab == activeGrep && grepMode) {
            cancelGrepProcess();
            updateCancelEnabled();
            status.setText(Messages.GREP_CANCELLED);
        }
    }

    private void cancelExcelGrepIfClosing(ExcelGrepResultTab tab) {
        if (tab == activeExcelGrep && excelGrepMode) {
            cancelGrepProcess();
            updateCancelEnabled();
            status.setText(Messages.EXCEL_GREP_CANCELLED);
        }
    }

    private void cancelSearchIfClosing(SearchResultTab tab) {
        if (tab == activeSearch && searchMode && !tab.finished()) {
            controller.cancel();
            searchMode = false;
            searchRenderTimer.stop();
            updateCancelEnabled();
            status.setText(Messages.CANCELLED);
        }
    }

    private void maybeCapture(LoadStatus loadStatus) {
        if (screenshotFile == null || screenshotSearchStarted || captureScheduled) {
            return;
        }
        if (loadStatus.origin() == LoadStatus.Origin.REFRESHING) {
            return;
        }
        screenshotSearchStarted = true;
        javax.swing.Timer timer = new javax.swing.Timer(500, e -> beginScreenshotSearch());
        timer.setRepeats(false);
        timer.start();
    }

    private void beginScreenshotSearch() {
        captureScheduled = true;
        captureTo(screenshotFile, false);
        includeFile.setText("txt");
        startSearch(true, true);
    }

    private void captureSearchScreenshot() {
        if (controller.currentPath() != null) {
            indexer.start(controller.currentPath(), 0);
        }
        javax.swing.Timer indexShot = new javax.swing.Timer(1200, e -> {
            tabs.setSelectedComponent(indexPanel);
            refreshIndex();
            Path indexFile = screenshotFile.resolveSibling(
                    screenshotFile.getFileName().toString().replace(".png", "") + "-index.png");
            SwingUtilities.invokeLater(() -> captureTo(indexFile, true));
        });
        indexShot.setRepeats(false);
        indexShot.start();
    }

    private void scheduleCapture() {
        if (screenshotFile == null || captureScheduled) {
            return;
        }
        captureScheduled = true;
        javax.swing.Timer timer = new javax.swing.Timer(800, e -> capture());
        timer.setRepeats(false);
        timer.start();
    }

    private void capture() {
        captureTo(screenshotFile, true);
    }

    private void captureTo(Path file, boolean exitAfter) {
        try {
            toFront();
            repaint();
            java.awt.Toolkit toolkit = java.awt.Toolkit.getDefaultToolkit();
            toolkit.sync();
            java.awt.Dimension screen = toolkit.getScreenSize();
            java.awt.image.BufferedImage image = new java.awt.Robot().createScreenCapture(
                    new java.awt.Rectangle(0, 0, screen.width, screen.height));
            if (file.getParent() != null) {
                java.nio.file.Files.createDirectories(file.getParent());
            }
            javax.imageio.ImageIO.write(image, "png", file.toFile());
            System.out.println("screenshot: " + file.toAbsolutePath());
            if (exitAfter && afterCapture != null) {
                afterCapture.run();
            }
        } catch (Exception e) {
            System.err.println("screenshot failed: " + e.getMessage());
            e.printStackTrace(System.err);
            System.exit(1);
        }
    }

    private void openConfigDir() {
        Thread thread = new Thread(() -> {
            try {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                    Desktop.getDesktop().open(config.dataDir().toFile());
                } else {
                    SwingUtilities.invokeLater(() -> showBanner(Messages.ERR_DESKTOP));
                }
            } catch (Exception e) {
                String detail = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                SwingUtilities.invokeLater(() -> showBanner(Messages.ERR_OPEN_FILE + ": " + detail));
            }
        }, "open-config");
        thread.setDaemon(true);
        thread.start();
    }

    private void wirePattern(HistoryField field, InputHistory.Bucket bucket, String placeholder, String tip, String name) {
        field.setGrowHorizontally(true);
        field.setPlaceholder(placeholder);
        field.setToolTipText(tip);
        field.setName(name);
        field.setHistory(inputHistory.list(bucket));
        field.setOnDelete(value -> deleteHistory(bucket, value, field));
        field.setOnClear(() -> clearFieldHistory(bucket, field));
    }

    private void rememberPattern(HistoryField field, InputHistory.Bucket bucket) {
        inputHistory.remember(bucket, field.getText());
        field.setHistory(inputHistory.list(bucket));
    }

    private static void addFilterRow(
            JPanel grid,
            int row,
            String label,
            HistoryField file,
            HistoryField dir,
            HistoryField ext
    ) {
        JLabel caption = new JLabel(label);
        if (file.getEditor().getEditorComponent() instanceof Component editor) {
            caption.setLabelFor(editor);
        }
        grid.add(caption, patternConstraints(0, row, 0, GridBagConstraints.NONE));
        grid.add(file, patternConstraints(1, row, 1, GridBagConstraints.HORIZONTAL));
        grid.add(dir, patternConstraints(2, row, 1, GridBagConstraints.HORIZONTAL));
        grid.add(ext, patternConstraints(3, row, 1, GridBagConstraints.HORIZONTAL));
    }

    private static GridBagConstraints patternConstraints(int x, int y, double weightX, int fill) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = x;
        constraints.gridy = y;
        constraints.weightx = weightX;
        constraints.anchor = GridBagConstraints.WEST;
        constraints.insets = new Insets(0, 0, 4, 6);
        constraints.fill = fill;
        return constraints;
    }

    private static GridBagConstraints patternConstraints(int x, int y, double weightX) {
        return patternConstraints(x, y, weightX, GridBagConstraints.NONE);
    }

    private boolean patternFocused() {
        return includeFile.isFocusOwner()
                || excludeFile.isFocusOwner()
                || includeDir.isFocusOwner()
                || excludeDir.isFocusOwner()
                || includeExt.isFocusOwner()
                || excludeExt.isFocusOwner();
    }

    private NameFilter currentNames() {
        return NameFilter.parse(
                includeFile.getText(),
                excludeFile.getText(),
                includeDir.getText(),
                excludeDir.getText(),
                config.excludedDirectories());
    }

    private List<FileRow> selectedRows() {
        JTable source = activeFileTable();
        FileTableModel tableModel = modelOf(source);
        List<FileRow> rows = new ArrayList<>();
        for (int view : source.getSelectedRows()) {
            int modelRow = source.convertRowIndexToModel(view);
            if (modelRow >= 0) {
                rows.add(tableModel.rowAt(modelRow));
            }
        }
        return rows;
    }

    private void copyRows(CopyKind kind, FileRow fallback) {
        List<FileRow> rows = selectedRows();
        if (rows.isEmpty() && fallback != null) {
            rows = List.of(fallback);
        }
        if (rows.isEmpty()) {
            return;
        }
        Path root = controller.currentPath();
        boolean windows = PathStrings.isWindows();
        List<String> lines = new ArrayList<>();
        for (FileRow row : rows) {
            boolean directory = row.kind() == EntryKind.DIRECTORY;
            lines.add(switch (kind) {
                case FULL -> ListedPaths.fullDisplay(row.path());
                case RELATIVE -> root == null
                        ? ListedPaths.fullDisplay(row.path())
                        : ListedPaths.relativeDisplay(root, row.path(), windows);
                case FILE_NAME -> ListedPaths.fileName(row.path());
                case FOLDER_NAME -> ListedPaths.relativeFolderPath(root, row.path(), directory, windows);
            });
        }
        java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(ListedPaths.joinLines(lines, windows)), null);
        status.setText(Messages.copied(lines.size()));
    }

    private enum CopyKind {
        FULL, RELATIVE, FILE_NAME, FOLDER_NAME
    }

    private static JPanel row() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.X_AXIS));
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.setOpaque(false);
        return panel;
    }

    private static final class NameRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(
                JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column
        ) {
            FileRow file = value instanceof FileRow rowValue ? rowValue : null;
            Component component = super.getTableCellRendererComponent(
                    table, file == null ? "" : file.name(), isSelected, hasFocus, row, column);
            if (component instanceof JLabel label && file != null) {
                label.setIcon(Icons.forKind(file.kind()));
                label.setIconTextGap(8);
            }
            return component;
        }
    }

    private static final class NumberRenderer extends DefaultTableCellRenderer {
        private NumberRenderer() {
            setHorizontalAlignment(SwingConstants.RIGHT);
        }

        @Override
        public Component getTableCellRendererComponent(
                JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column
        ) {
            int modelColumn = table.convertColumnIndexToModel(column);
            String text = "";
            if (value instanceof Long number) {
                text = modelColumn == 3 ? Formatters.size(number) : (number <= 0 ? "" : Formatters.time(number));
            }
            return super.getTableCellRendererComponent(table, text, isSelected, hasFocus, row, column);
        }
    }

    private InputHistory openHistory() {
        try {
            return InputHistory.open(config.historyDatabaseFile(), config.historyMaxEntries());
        } catch (RuntimeException e) {
            return InputHistory.inMemory("history-fallback", config.historyMaxEntries());
        }
    }

    private FileContentCache openFileCache() {
        try {
            return FileContentCache.open(config.fileCacheDirectory(), config.fileCacheMaxBytes());
        } catch (RuntimeException e) {
            return FileContentCache.inMemory("filecache-fallback", config.fileCacheDirectory(), config.fileCacheMaxBytes(), System::currentTimeMillis);
        }
    }

    private IndexCatalog openCatalog() {
        try {
            return IndexCatalog.open(config.indexDatabaseFile());
        } catch (RuntimeException e) {
            return IndexCatalog.inMemory("index-fallback");
        }
    }

    private ExcelCacheCatalog openExcelCatalog() {
        try {
            return ExcelCacheCatalog.open(config.excelCacheDatabaseFile());
        } catch (RuntimeException e) {
            return ExcelCacheCatalog.inMemory("excel-fallback");
        }
    }

    private void useArrow(JButton button, ArrowIcon.Dir direction, String accessibleName) {
        button.setText("");
        button.setIcon(new ArrowIcon(direction));
        button.setMargin(new java.awt.Insets(2, 6, 2, 6));
        Dimension size = new Dimension(34, 28);
        button.setPreferredSize(size);
        button.setMinimumSize(size);
        button.setMaximumSize(size);
        button.getAccessibleContext().setAccessibleName(accessibleName);
    }

    private void showContextMenu(java.awt.Component owner, int x, int y, FileRow row) {
        contextMenu(row).show(owner, x, y);
    }

    private JPopupMenu contextMenu(FileRow row) {
        JPopupMenu menu = new JPopupMenu();
        menu.setLightWeightPopupEnabled(true);
        boolean directory = row != null && row.kind() == EntryKind.DIRECTORY;
        boolean file = row != null && !directory;
        boolean windows = WindowsExplorer.available();
        if (directory) {
            JMenuItem favorite = new JMenuItem(Messages.FAV_ADD_SELECTED);
            favorite.addActionListener(e -> addSelectedFavorite());
            menu.add(favorite);
            JMenuItem explorer = new JMenuItem(Messages.OPEN_IN_EXPLORER);
            explorer.setEnabled(windows);
            explorer.setToolTipText(windows ? null : Messages.TIP_EXPLORER_WINDOWS);
            explorer.addActionListener(e -> openFolderInExplorer(row.path()));
            menu.add(explorer);
            JMenuItem index = new JMenuItem(Messages.INDEX_BUILD);
            index.addActionListener(e -> startIndex(row.path().toString()));
            menu.add(index);
            JMenuItem excel = new JMenuItem(Messages.EXCEL_CONVERT);
            excel.addActionListener(e -> startExcelConvert(row.path().toString()));
            menu.add(excel);
        }
        if (file) {
            JMenuItem reveal = new JMenuItem(Messages.REVEAL_IN_EXPLORER);
            reveal.setEnabled(windows);
            reveal.setToolTipText(windows ? null : Messages.TIP_EXPLORER_WINDOWS);
            reveal.addActionListener(e -> revealFileInExplorer(row.path()));
            menu.add(reveal);
            JMenuItem original = new JMenuItem(Messages.OPEN_ORIGINAL);
            original.setToolTipText(Messages.TIP_OPEN_ORIGINAL);
            original.addActionListener(e -> openOriginal(row));
            menu.add(original);
            JMenuItem editor = new JMenuItem(Messages.OPEN_EXTERNAL_EDITOR);
            editor.setToolTipText(Messages.TIP_EXTERNAL_EDITOR);
            editor.addActionListener(e -> openWithExternalEditor(row));
            menu.add(editor);
            JMenuItem cache = new JMenuItem(Messages.OPEN_LOCAL_CACHE);
            cache.setToolTipText(Messages.TIP_LOCAL_CACHE);
            cache.addActionListener(e -> openLocalCopy(row));
            menu.add(cache);
            JMenuItem downloads = new JMenuItem(Messages.COPY_TO_DOWNLOADS);
            downloads.setToolTipText(Messages.TIP_COPY_TO_DOWNLOADS);
            downloads.addActionListener(e -> copyToDownloads(row));
            menu.add(downloads);
        }
        if (row != null) {
            menu.addSeparator();
            JMenu copy = new JMenu(Messages.MENU_COPY);
            copy.add(copyItem(Messages.COPY_FULL, row, CopyKind.FULL));
            copy.add(copyItem(Messages.COPY_RELATIVE, row, CopyKind.RELATIVE));
            copy.add(copyItem(Messages.COPY_FILE_NAME, row, CopyKind.FILE_NAME));
            copy.add(copyItem(Messages.COPY_FOLDER_NAME, row, CopyKind.FOLDER_NAME));
            copy.addSeparator();
            List<FileRow> selected = selectedRows();
            if (selected.isEmpty()) {
                selected = List.of(row);
            }
            boolean hasFiles = selected.stream().anyMatch(r -> r.kind() != EntryKind.DIRECTORY);
            boolean hasJars = selected.stream().anyMatch(r -> JarCoordinates.isJar(r.path()));
            JMenuItem sha1 = new JMenuItem(Messages.COPY_SHA1);
            sha1.setEnabled(hasFiles);
            sha1.addActionListener(e -> copySha1(row));
            copy.add(sha1);
            JMenuItem gav = new JMenuItem(Messages.COPY_GAV);
            gav.setEnabled(hasJars);
            gav.addActionListener(e -> copyGav(row));
            copy.add(gav);
            menu.add(copy);
            JMenuItem combined = new JMenuItem(Messages.COPY_NAME_PATH_SHA1_GAV);
            combined.setEnabled(hasFiles);
            combined.addActionListener(e -> copyNamePathSha1Gav(row));
            menu.add(combined);
        }
        return menu;
    }

    private JMenuItem copyItem(String label, FileRow row, CopyKind kind) {
        JMenuItem item = new JMenuItem(label);
        item.addActionListener(e -> copyRows(kind, row));
        return item;
    }

    private void copySha1(FileRow fallback) {
        List<FileRow> targets = selectedFiles(fallback);
        if (targets.isEmpty()) {
            return;
        }
        copyCancel.set(false);
        copyRunning = true;
        updateCancelEnabled();
        status.setText(Messages.HASHING);
        fileIo.submit(() -> {
            try {
                boolean windows = PathStrings.isWindows();
                List<String> lines = new ArrayList<>();
                for (FileRow target : targets) {
                    if (copyCancel.get()) {
                        throw new CancellationException();
                    }
                    try {
                        lines.add(FileDigests.sha1Hex(target.path(), copyCancel::get));
                    } catch (CancellationException e) {
                        throw e;
                    } catch (Exception e) {
                        lines.add(Messages.HASH_UNREADABLE);
                    }
                }
                if (copyCancel.get()) {
                    throw new CancellationException();
                }
                String text = ListedPaths.joinLines(lines, windows);
                SwingUtilities.invokeLater(() -> {
                    java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                            .setContents(new StringSelection(text), null);
                    status.setText(Messages.copiedLines(lines));
                });
            } catch (CancellationException e) {
                SwingUtilities.invokeLater(() -> status.setText(Messages.HASH_CANCELLED));
            } catch (Exception e) {
                String detail = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                SwingUtilities.invokeLater(() -> showBanner(Messages.ERR_OPEN_FILE + ": " + detail));
            } finally {
                copyRunning = false;
            }
        });
    }

    private void copyGav(FileRow fallback) {
        List<FileRow> targets = selectedJars(fallback);
        if (targets.isEmpty()) {
            return;
        }
        copyCancel.set(false);
        copyRunning = true;
        updateCancelEnabled();
        status.setText(Messages.READING_GAV);
        fileIo.submit(() -> {
            try {
                boolean windows = PathStrings.isWindows();
                List<String> lines = new ArrayList<>();
                for (FileRow target : targets) {
                    if (copyCancel.get()) {
                        throw new CancellationException();
                    }
                    try {
                        lines.add(JarCoordinates.mavenGav(target.path()).orElse(Messages.GAV_MISSING));
                    } catch (CancellationException e) {
                        throw e;
                    } catch (Exception e) {
                        lines.add(Messages.HASH_UNREADABLE);
                    }
                }
                if (copyCancel.get()) {
                    throw new CancellationException();
                }
                String text = ListedPaths.joinLines(lines, windows);
                SwingUtilities.invokeLater(() -> {
                    java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                            .setContents(new StringSelection(text), null);
                    status.setText(Messages.copiedLines(lines));
                });
            } catch (CancellationException e) {
                SwingUtilities.invokeLater(() -> status.setText(Messages.GAV_CANCELLED));
            } catch (Exception e) {
                String detail = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                SwingUtilities.invokeLater(() -> showBanner(Messages.ERR_OPEN_FILE + ": " + detail));
            } finally {
                copyRunning = false;
            }
        });
    }

    private void copyNamePathSha1Gav(FileRow fallback) {
        List<FileRow> targets = selectedFiles(fallback);
        if (targets.isEmpty()) {
            return;
        }
        copyCancel.set(false);
        copyRunning = true;
        updateCancelEnabled();
        status.setText(Messages.READING_FILE_INFO);
        fileIo.submit(() -> {
            try {
                boolean windows = PathStrings.isWindows();
                Path root = controller.currentPath();
                List<String> lines = new ArrayList<>();
                for (FileRow target : targets) {
                    if (copyCancel.get()) {
                        throw new CancellationException();
                    }
                    String name = ListedPaths.fileName(target.path());
                    boolean directory = target.kind() == EntryKind.DIRECTORY;
                    String path = ListedPaths.relativeFolderPath(root, target.path(), directory, windows);
                    String sha1;
                    try {
                        sha1 = FileDigests.sha1Hex(target.path(), copyCancel::get);
                    } catch (CancellationException e) {
                        throw e;
                    } catch (Exception e) {
                        sha1 = Messages.HASH_UNREADABLE;
                    }
                    String gav = "";
                    if (JarCoordinates.isJar(target.path())) {
                        try {
                            gav = JarCoordinates.mavenGav(target.path()).orElse(Messages.GAV_MISSING);
                        } catch (Exception e) {
                            gav = Messages.HASH_UNREADABLE;
                        }
                    }
                    lines.add(String.join("\t", name, path, sha1, gav));
                }
                if (copyCancel.get()) {
                    throw new CancellationException();
                }
                String text = ListedPaths.joinLines(lines, windows);
                SwingUtilities.invokeLater(() -> {
                    java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                            .setContents(new StringSelection(text), null);
                    status.setText(Messages.copied(lines.size()));
                });
            } catch (CancellationException e) {
                SwingUtilities.invokeLater(() -> status.setText(Messages.FILE_INFO_CANCELLED));
            } catch (Exception e) {
                String detail = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                SwingUtilities.invokeLater(() -> showBanner(Messages.ERR_OPEN_FILE + ": " + detail));
            } finally {
                copyRunning = false;
            }
        });
    }

    private List<FileRow> selectedFiles(FileRow fallback) {
        List<FileRow> rows = selectedRows();
        if (rows.isEmpty() && fallback != null) {
            rows = List.of(fallback);
        }
        List<FileRow> files = new ArrayList<>();
        for (FileRow row : rows) {
            if (row.kind() != EntryKind.DIRECTORY) {
                files.add(row);
            }
        }
        return files;
    }

    private List<FileRow> selectedJars(FileRow fallback) {
        List<FileRow> rows = selectedRows();
        if (rows.isEmpty() && fallback != null) {
            rows = List.of(fallback);
        }
        List<FileRow> jars = new ArrayList<>();
        for (FileRow row : rows) {
            if (JarCoordinates.isJar(row.path())) {
                jars.add(row);
            }
        }
        return jars;
    }

    private void cancelCurrent() {
        if (copyRunning) {
            copyCancel.set(true);
            return;
        }
        if (grepMode || excelGrepMode) {
            cancelGrepOnly();
            return;
        }
        // Search cancel must not be skipped when an index job is also running.
        if (searchMode) {
            if (indexer.hasRunning()) {
                indexer.cancelAll();
            }
            if (excelConverter.hasRunning()) {
                excelConverter.cancelAll();
            }
            // Invalidate first so already-queued UI updates become no-ops, then refresh the listing.
            controller.cancel();
            searchRenderTimer.stop();
            searchMode = false;
            if (activeSearch != null) {
                activeSearch.markCancelled();
                Path root = activeSearch.root() != null ? activeSearch.root() : controller.currentPath();
                activeSearch.renderTable(
                        root,
                        true,
                        config.settings().searchMaxResults());
            }
            updateCancelEnabled();
            status.setText(Messages.CANCELLED);
            controller.cancelAndReload();
            return;
        }
        if (indexer.hasRunning()) {
            indexer.cancelAll();
            return;
        }
        if (excelConverter.hasRunning()) {
            excelConverter.cancelAll();
            return;
        }
        controller.cancelAndReload();
    }

    private void rememberPath(Path directory) {
        if (directory == null) {
            return;
        }
        String text = directory.toString();
        inputHistory.remember(InputHistory.Bucket.PATH, text);
        address.setHistory(inputHistory.list(InputHistory.Bucket.PATH));
        config.setLastPath(text);
        try {
            config.save();
        } catch (IOException ignored) {
            // The folder is still open. The path is saved on the next success.
        }
    }

    private void deleteHistory(InputHistory.Bucket bucket, String value, HistoryField field) {
        inputHistory.delete(bucket, value);
        field.setHistory(inputHistory.list(bucket));
    }

    private void clearFieldHistory(InputHistory.Bucket bucket, HistoryField field) {
        inputHistory.clear(bucket);
        field.setHistory(List.of());
    }

    private void clearInputHistory() {
        inputHistory.clearAll();
        address.setHistory(List.of());
        includeFile.setHistory(List.of());
        excludeFile.setHistory(List.of());
        includeDir.setHistory(List.of());
        excludeDir.setHistory(List.of());
        includeExt.setHistory(List.of());
        excludeExt.setHistory(List.of());
        grepPattern.setHistory(List.of());
        favorites.clearFilterHistory();
        status.setText(Messages.HISTORY_CLEARED);
    }

    private void openFolderInExplorer(Path path) {
        if (path == null) {
            return;
        }
        fileIo.submit(() -> {
            try {
                WindowsExplorer.openFolder(ListedPaths.fullDisplay(path));
            } catch (IOException e) {
                SwingUtilities.invokeLater(() -> showBanner(e.getMessage()));
            }
        });
    }

    private void revealFileInExplorer(Path path) {
        if (path == null) {
            return;
        }
        fileIo.submit(() -> {
            try {
                String display = ListedPaths.fullDisplay(path);
                // Prefer the absolute display path (backslash UNC). Search rows rebuild Path from
                // lowercased cache keys; File/Desktop APIs accept that form on Windows SMB.
                if (java.nio.file.Files.isRegularFile(path) || java.nio.file.Files.exists(path)) {
                    WindowsExplorer.selectFile(display);
                    return;
                }
                Path parent = path.getParent();
                if (parent != null) {
                    WindowsExplorer.openFolder(ListedPaths.fullDisplay(parent));
                    SwingUtilities.invokeLater(() ->
                            showBanner(Messages.ERR_NOT_FOUND + ": " + display));
                    return;
                }
                SwingUtilities.invokeLater(() -> showBanner(Messages.ERR_NOT_FOUND + ": " + display));
            } catch (IOException e) {
                SwingUtilities.invokeLater(() -> showBanner(e.getMessage()));
            }
        });
    }

    private void openOriginal(FileRow row) {
        if (row == null) {
            return;
        }
        fileIo.submit(() -> {
            try {
                if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                    SwingUtilities.invokeLater(() -> showBanner(Messages.ERR_DESKTOP));
                    return;
                }
                Desktop.getDesktop().open(row.path().toFile());
                SwingUtilities.invokeLater(() -> status.setText(Messages.OPEN_ORIGINAL + ": " + row.path()));
            } catch (Exception e) {
                String detail = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                SwingUtilities.invokeLater(() -> showBanner(Messages.ERR_OPEN_FILE + ": " + detail));
            }
        });
    }

    private void openWithExternalEditor(FileRow row) {
        if (row == null) {
            return;
        }
        if (!ExternalEditor.isConfigured(config.externalEditor())) {
            JOptionPane.showMessageDialog(this, Messages.EDITOR_NOT_SET, Messages.MENU_SET_EDITOR,
                    JOptionPane.INFORMATION_MESSAGE);
            configureExternalEditor();
            if (!ExternalEditor.isConfigured(config.externalEditor())) {
                return;
            }
        }
        String editor = config.externalEditor();
        fileIo.submit(() -> {
            try {
                ExternalEditor.open(editor, row.path());
                SwingUtilities.invokeLater(() -> status.setText(Messages.OPEN_EXTERNAL_EDITOR + ": " + row.path()));
            } catch (Exception e) {
                String detail = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                SwingUtilities.invokeLater(() -> showBanner(Messages.ERR_OPEN_FILE + ": " + detail));
            }
        });
    }

    private void configureExternalEditor() {
        JTextField field = new JTextField(config.externalEditor(), 36);
        field.setToolTipText(Messages.EDITOR_HINT);
        if (!showExecutablePathDialog(
                field, Messages.MENU_SET_EDITOR, Messages.EDITOR_PROMPT, Messages.EDITOR_HINT)) {
            return;
        }
        config.setExternalEditor(field.getText());
        try {
            config.save();
            status.setText(Messages.EDITOR_SAVED);
        } catch (IOException e) {
            showBanner(Messages.ERR_OPEN_FILE + ": " + e.getMessage());
        }
    }

    private void configureRipgrepPath() {
        JTextField field = new JTextField(config.ripgrepPath(), 36);
        field.setToolTipText(Messages.RIPGREP_HINT);
        if (!showExecutablePathDialog(
                field, Messages.MENU_SET_RIPGREP, Messages.RIPGREP_PROMPT, Messages.RIPGREP_HINT)) {
            return;
        }
        config.setRipgrepPath(field.getText());
        try {
            config.save();
            status.setText(Messages.RIPGREP_SAVED);
        } catch (IOException e) {
            showBanner(Messages.ERR_OPEN_FILE + ": " + e.getMessage());
        }
    }

    private void configureListFileOpen() {
        JRadioButton original = new JRadioButton(Messages.LIST_FILE_OPEN_ORIGINAL);
        JRadioButton editor = new JRadioButton(Messages.LIST_FILE_OPEN_EDITOR);
        JRadioButton localCache = new JRadioButton(Messages.LIST_FILE_OPEN_LOCAL_CACHE);
        ButtonGroup group = new ButtonGroup();
        group.add(original);
        group.add(editor);
        group.add(localCache);
        switch (config.listFileOpen()) {
            case EXTERNAL_EDITOR -> editor.setSelected(true);
            case LOCAL_CACHE -> localCache.setSelected(true);
            case ORIGINAL -> original.setSelected(true);
        }
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.add(new JLabel(Messages.LIST_FILE_OPEN_PROMPT));
        panel.add(Box.createVerticalStrut(8));
        panel.add(original);
        panel.add(editor);
        panel.add(localCache);
        int answer = JOptionPane.showConfirmDialog(
                this,
                panel,
                Messages.MENU_SET_LIST_FILE_OPEN,
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE);
        if (answer != JOptionPane.OK_OPTION) {
            return;
        }
        ListFileOpen selected = ListFileOpen.ORIGINAL;
        if (editor.isSelected()) {
            selected = ListFileOpen.EXTERNAL_EDITOR;
        } else if (localCache.isSelected()) {
            selected = ListFileOpen.LOCAL_CACHE;
        }
        config.setListFileOpen(selected);
        try {
            config.save();
            status.setText(Messages.LIST_FILE_OPEN_SAVED);
        } catch (IOException e) {
            showBanner(Messages.ERR_OPEN_FILE + ": " + e.getMessage());
        }
    }

    private boolean showExecutablePathDialog(JTextField field, String title, String prompt, String hint) {
        JButton browse = new JButton(Messages.EDITOR_BROWSE);
        browse.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle(title);
            chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
            if (PathStrings.isWindows()) {
                chooser.setFileFilter(new FileNameExtensionFilter(Messages.EXECUTABLE_FILTER, "exe", "bat", "cmd"));
            }
            String current = field.getText().trim();
            if (!current.isEmpty()) {
                Path currentPath = Path.of(current);
                if (java.nio.file.Files.isRegularFile(currentPath)) {
                    chooser.setSelectedFile(currentPath.toFile());
                } else if (currentPath.getParent() != null && java.nio.file.Files.isDirectory(currentPath.getParent())) {
                    chooser.setCurrentDirectory(currentPath.getParent().toFile());
                }
            }
            if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                field.setText(chooser.getSelectedFile().getAbsolutePath());
            }
        });
        JPanel row = new JPanel(new BorderLayout(8, 0));
        row.add(field, BorderLayout.CENTER);
        row.add(browse, BorderLayout.EAST);
        JPanel panel = new JPanel(new BorderLayout(0, 6));
        panel.add(new JLabel(prompt), BorderLayout.NORTH);
        panel.add(row, BorderLayout.CENTER);
        panel.add(new JLabel(hint), BorderLayout.SOUTH);
        int answer = JOptionPane.showConfirmDialog(
                this, panel, title, JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        return answer == JOptionPane.OK_OPTION;
    }

    private void openLocalCopy(FileRow row) {
        if (row == null) {
            return;
        }
        copyCancel.set(false);
        copyRunning = true;
        updateCancelEnabled();
        String name = row.name();
        status.setText(Messages.copying(name, 0, Math.max(0, row.size())));
        fileIo.submit(() -> {
            try {
                long size = row.size();
                long modified = row.modifiedEpochMillis();
                if (size < 0) {
                    var attrs = Files.readAttributes(row.path(), java.nio.file.attribute.BasicFileAttributes.class);
                    size = attrs.size();
                    modified = attrs.lastModifiedTime().toMillis();
                }
                Path local = fileCache.materialize(row.path(), row.path().toString(), size, modified, false,
                        copyCancel::get,
                        (copied, total) -> SwingUtilities.invokeLater(() -> {
                            if (copyRunning) {
                                status.setText(Messages.copying(name, copied, total));
                            }
                        }));
                if (copyCancel.get()) {
                    SwingUtilities.invokeLater(() -> status.setText(Messages.COPY_CANCELLED));
                    return;
                }
                if (java.awt.Desktop.isDesktopSupported()) {
                    java.awt.Desktop.getDesktop().open(local.toFile());
                }
                SwingUtilities.invokeLater(() -> status.setText(Messages.openedWritable(local.toString())));
            } catch (CancellationException e) {
                SwingUtilities.invokeLater(() -> status.setText(Messages.COPY_CANCELLED));
            } catch (Exception e) {
                String detail = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                SwingUtilities.invokeLater(() -> showBanner(Messages.ERR_OPEN_FILE + ": " + detail));
            } finally {
                copyRunning = false;
            }
        });
    }

    private void copyToDownloads(FileRow fallback) {
        List<FileRow> targets = selectedFiles(fallback);
        if (targets.isEmpty()) {
            return;
        }
        copyCancel.set(false);
        copyRunning = true;
        updateCancelEnabled();
        status.setText(Messages.copying(targets.get(0).name(), 0, Math.max(0, targets.get(0).size())));
        fileIo.submit(() -> {
            Path lastDest = null;
            int copiedFiles = 0;
            try {
                Path downloads = downloadsFolder();
                Files.createDirectories(downloads);
                for (FileRow target : targets) {
                    if (copyCancel.get()) {
                        throw new CancellationException();
                    }
                    String name = target.name();
                    long size = target.size();
                    if (size < 0) {
                        size = Files.size(target.path());
                    }
                    long total = Math.max(0, size);
                    Path dest = uniqueDownloadDest(downloads, name);
                    Path temp = dest.resolveSibling(dest.getFileName().toString() + ".part-" + UUID.randomUUID());
                    try {
                        copyFileWithProgress(target.path(), temp, total, name);
                        if (copyCancel.get()) {
                            Files.deleteIfExists(temp);
                            throw new CancellationException();
                        }
                        moveIntoPlace(temp, dest);
                    } catch (Exception e) {
                        Files.deleteIfExists(temp);
                        throw e;
                    }
                    lastDest = dest;
                    copiedFiles++;
                }
                Path shown = lastDest;
                int count = copiedFiles;
                SwingUtilities.invokeLater(() -> status.setText(
                        Messages.copiedToDownloads(count, shown == null ? downloads.toString() : shown.toString())));
            } catch (CancellationException e) {
                SwingUtilities.invokeLater(() -> status.setText(Messages.COPY_CANCELLED));
            } catch (Exception e) {
                String detail = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                SwingUtilities.invokeLater(() -> showBanner(Messages.ERR_DOWNLOADS + ": " + detail));
            } finally {
                copyRunning = false;
                SwingUtilities.invokeLater(this::updateCancelEnabled);
            }
        });
    }

    private void copyFileWithProgress(Path source, Path dest, long total, String name) throws IOException {
        try (InputStream in = Files.newInputStream(source);
             OutputStream out = Files.newOutputStream(dest)) {
            byte[] buffer = new byte[256 * 1024];
            long copied = 0;
            int read;
            while ((read = in.read(buffer)) >= 0) {
                if (copyCancel.get()) {
                    throw new CancellationException("Copy cancelled");
                }
                out.write(buffer, 0, read);
                copied += read;
                long progress = copied;
                SwingUtilities.invokeLater(() -> {
                    if (copyRunning) {
                        status.setText(Messages.copying(name, progress, total));
                    }
                });
            }
        }
    }

    private static Path downloadsFolder() {
        return Path.of(System.getProperty("user.home"), "Downloads");
    }

    private static Path uniqueDownloadDest(Path downloads, String fileName) {
        Path dest = downloads.resolve(fileName);
        if (!Files.exists(dest)) {
            return dest;
        }
        String base = fileName;
        String extension = "";
        int dot = fileName.lastIndexOf('.');
        if (dot > 0) {
            base = fileName.substring(0, dot);
            extension = fileName.substring(dot);
        }
        for (int i = 1; ; i++) {
            Path candidate = downloads.resolve(base + " (" + i + ")" + extension);
            if (!Files.exists(candidate)) {
                return candidate;
            }
        }
    }

    private static void moveIntoPlace(Path temp, Path dest) throws IOException {
        try {
            Files.move(temp, dest, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, dest, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void openFileCacheFolder() {
        fileIo.submit(() -> {
            try {
                java.nio.file.Files.createDirectories(fileCache.root());
                if (java.awt.Desktop.isDesktopSupported()) {
                    java.awt.Desktop.getDesktop().open(fileCache.root().toFile());
                }
            } catch (Exception e) {
                SwingUtilities.invokeLater(() -> showBanner(Messages.ERR_OPEN_FILE + ": " + e.getMessage()));
            }
        });
    }

    private void clearFileCache() {
        int answer = JOptionPane.showConfirmDialog(this, Messages.CLEAR_CACHE_CONFIRM, Messages.MENU_CLEAR_FILE_CACHE,
                JOptionPane.OK_CANCEL_OPTION);
        if (answer != JOptionPane.OK_OPTION) {
            return;
        }
        fileIo.submit(() -> {
            try {
                fileCache.clear();
                SwingUtilities.invokeLater(() -> status.setText(Messages.FILE_CACHE_CLEARED));
            } catch (Exception e) {
                SwingUtilities.invokeLater(() -> showBanner(e.getMessage()));
            }
        });
    }

    private void startIndex(String pathText) {
        try {
            Path path = PathStrings.parse(pathText, controller.currentPath());
            if (!indexer.start(path, config.indexMaxDepth(), currentNames())) {
                status.setText(Messages.INDEX_BUSY);
                return;
            }
            tabs.setSelectedComponent(indexPanel);
            status.setText(Messages.indexing(path.toString(), 0, 0, 0));
        } catch (RuntimeException e) {
            showBanner(Messages.ERR_BAD_PATH);
        }
    }

    private void onIndexUpdate(IndexRecord record) {
        refreshIndex();
        status.setText(switch (record.status()) {
            case RUNNING -> Messages.indexing(record.displayPath(), record.folderCount(), record.fileCount(), record.durationMs());
            case DONE -> Messages.indexDone(record.displayPath(), record.folderCount(), record.fileCount());
            case CANCELLED -> Messages.indexCancelled(record.displayPath());
            case ERROR -> Messages.indexFailed(record.message());
        });
    }

    private void refreshIndex() {
        indexPanel.setRecords(indexCatalog.list());
    }

    private void openIndexedFolder(IndexRecord record) {
        try {
            controller.open(PathStrings.parse(record.displayPath(), null), true, false);
            tabs.setSelectedIndex(0);
        } catch (RuntimeException e) {
            showBanner(Messages.ERR_BAD_PATH);
        }
    }

    private void reindexFolder(IndexRecord record) {
        startIndex(record.displayPath());
    }

    private void cancelIndex(IndexRecord record) {
        indexer.cancel(record.rootKey());
    }

    private void deleteIndex(IndexRecord record) {
        int answer = JOptionPane.showConfirmDialog(this, Messages.DELETE_INDEX_CONFIRM, Messages.TAB_INDEX,
                JOptionPane.OK_CANCEL_OPTION);
        if (answer != JOptionPane.OK_OPTION) {
            return;
        }
        indexer.cancel(record.rootKey());
        indexCatalog.delete(record.rootKey());
        cache.deleteUnder(record.rootKey());
        refreshIndex();
    }

    private void startExcelConvert(String pathText) {
        try {
            Path path = PathStrings.parse(pathText, controller.currentPath());
            if (!excelConverter.start(path, currentNames())) {
                status.setText(Messages.EXCEL_BUSY);
                return;
            }
            tabs.setSelectedComponent(excelCachePanel);
            status.setText(Messages.convertingExcel(path.toString(), 0, 0, 0));
            updateCancelEnabled();
            updateExcelGrepEnabled();
        } catch (RuntimeException e) {
            showBanner(Messages.ERR_BAD_PATH);
        }
    }

    private void onExcelCacheUpdate(ExcelCacheRecord record) {
        refreshExcelCache();
        updateExcelGrepEnabled();
        updateCancelEnabled();
        status.setText(switch (record.status()) {
            case RUNNING -> Messages.convertingExcel(
                    record.displayPath(), record.folderCount(), record.excelCount(), record.durationMs());
            case DONE -> Messages.excelConvertDone(record.displayPath(), record.folderCount(), record.excelCount());
            case CANCELLED -> Messages.excelConvertCancelled(record.displayPath());
            case ERROR -> Messages.excelConvertFailed(record.message());
        });
    }

    private void refreshExcelCache() {
        excelCachePanel.setRecords(excelCatalog.list());
    }

    private void openExcelCachedFolder(ExcelCacheRecord record) {
        try {
            controller.open(PathStrings.parse(record.displayPath(), null), true, false);
            tabs.setSelectedIndex(0);
        } catch (RuntimeException e) {
            showBanner(Messages.ERR_BAD_PATH);
        }
    }

    private void reconvertExcelFolder(ExcelCacheRecord record) {
        startExcelConvert(record.displayPath());
    }

    private void cancelExcelConvert(ExcelCacheRecord record) {
        excelConverter.cancel(record.rootKey());
    }

    private void deleteExcelCache(ExcelCacheRecord record) {
        int answer = JOptionPane.showConfirmDialog(this, Messages.DELETE_EXCEL_CONFIRM, Messages.TAB_EXCEL_CACHE,
                JOptionPane.OK_CANCEL_OPTION);
        if (answer != JOptionPane.OK_OPTION) {
            return;
        }
        excelConverter.cancel(record.rootKey());
        excelConverter.deleteRoot(record.rootKey());
        refreshExcelCache();
        updateExcelGrepEnabled();
    }

    private void updateExcelGrepEnabled() {
        Path current = controller.currentPath();
        boolean enabled = false;
        if (current != null) {
            enabled = excelCatalog.findCovering(PathStrings.cacheKey(current), true).isPresent();
        }
        excelGrepButton.setEnabled(enabled);
    }

    private static void configureButton(JButton button, String tip, java.awt.event.ActionListener action) {
        button.setToolTipText(tip);
        button.addActionListener(action);
        button.setFocusable(false);
    }

    private void showListTab() {
        if (tabs.getTabCount() > 0 && tabs.getSelectedIndex() != 0) {
            tabs.setSelectedIndex(0);
        }
    }

    @Override
    public void onLoadStarted(Path directory) {
        showListTab();
        if (searchMode && activeSearch != null) {
            activeSearch.markCancelled();
        }
        searchMode = false;
        searchRenderTimer.stop();
        updateCancelEnabled();
        clearBanner();
        status.setText(Messages.LOADING);
        setTitle(Messages.APP_NAME + " — " + directory);
    }

    @Override
    public void onLocation(String displayPath, boolean canBack, boolean canForward, boolean canUp) {
        setAddressDisplay(displayPath);
        back.setEnabled(canBack);
        forward.setEnabled(canForward);
        up.setEnabled(canUp);
        setTitle(Messages.APP_NAME + " — " + displayPath);
        updateExcelGrepEnabled();
    }

    @Override
    public void onListing(Path directory, List<FileEntry> entries, LoadStatus loadStatus) {
        openingInitial = false;
        showListing(directory, entries, loadStatus);
        rememberPath(directory);
    }

    @Override
    public void onError(String message, boolean keepRows) {
        showBanner(message);
        if (!keepRows) {
            if (searchMode && activeSearch != null) {
                activeSearch.model().setRows(List.of());
            } else {
                model.setRows(List.of());
            }
        }
        if (!searchMode) {
            status.setText(message);
        }
        if (StartupFolder.shouldFallbackHome(openingInitial, keepRows)) {
            openingInitial = false;
            Path home = Path.of(System.getProperty("user.home"));
            Path current = controller.currentPath();
            if (current != null && !PathStrings.cacheKey(current).equals(PathStrings.cacheKey(home))) {
                showBanner(Messages.START_FALLBACK + " " + message);
                controller.open(home, true, false);
            }
        }
    }

    @Override
    public void onSearchStarted(String query) {
        if (searchMode && activeSearch != null && !activeSearch.finished()) {
            activeSearch.markCancelled();
        }
        activeSearch = resolveSearchTab(pendingSearchNewTab);
        pendingSearchNewTab = false;
        activeSearch.reset(pendingSearchFilter, controller.currentPath());
        searchMode = true;
        updateCancelEnabled();
        clearBanner();
        status.setText(activeSearch.statusLine(config.settings().searchMaxResults()));
        if (!searchRenderTimer.isRunning()) {
            searchRenderTimer.start();
        }
    }

    @Override
    public void onSearchHits(List<SearchHit> cacheHits, long elapsedMillis) {
        if (!searchMode || activeSearch == null) {
            return;
        }
        activeSearch.replaceHits(cacheHits, elapsedMillis, config.settings().searchMaxResults());
        status.setText(activeSearch.statusLine(config.settings().searchMaxResults()));
    }

    @Override
    public void onSearchDirectory(String dirKey, List<SearchHit> matches, long elapsedMillis) {
        if (!searchMode || activeSearch == null) {
            return;
        }
        activeSearch.updateDirectory(dirKey, matches, elapsedMillis, config.settings().searchMaxResults());
    }

    @Override
    public void onSearchProgress(int scannedDirs, int errors, long elapsedMillis) {
        if (!searchMode || activeSearch == null) {
            return;
        }
        activeSearch.updateProgress(scannedDirs, errors, elapsedMillis);
        status.setText(activeSearch.statusLine(config.settings().searchMaxResults()));
    }

    @Override
    public void onSearchFinished(int scannedDirs, int errors, long elapsedMillis) {
        if (!searchMode || activeSearch == null) {
            return;
        }
        activeSearch.updateProgress(scannedDirs, errors, elapsedMillis);
        updateCancelEnabled();
        searchRenderTimer.stop();
        searchMode = false;
        renderActiveSearch(true);
        if (screenshotFile != null) {
            javax.swing.Timer timer = new javax.swing.Timer(700, e -> captureSearchScreenshot());
            timer.setRepeats(false);
            timer.start();
            return;
        }
        scheduleCapture();
    }

    private void startSearch(boolean remember, boolean newTab) {
        if (remember) {
            rememberPattern(includeFile, InputHistory.Bucket.INCLUDE_FILE);
            rememberPattern(excludeFile, InputHistory.Bucket.EXCLUDE_FILE);
            rememberPattern(includeDir, InputHistory.Bucket.INCLUDE_DIR);
            rememberPattern(excludeDir, InputHistory.Bucket.EXCLUDE_DIR);
            rememberPattern(includeExt, InputHistory.Bucket.EXTENSION);
            rememberPattern(excludeExt, InputHistory.Bucket.EXCLUDE_EXTENSION);
        }
        pendingSearchFilter = currentFilter();
        pendingSearchNewTab = newTab;
        controller.search(
                currentNames(),
                pendingSearchFilter,
                searchSubfolders.isSelected(),
                true);
    }

    private SearchResultTab resolveSearchTab(boolean newTab) {
        if (!newTab) {
            SearchResultTab existing = findReusableSearchTab();
            if (existing != null) {
                tabs.setSelectedComponent(existing.tabComponent());
                return existing;
            }
        }
        return openNewSearchTab();
    }

    private SearchResultTab findReusableSearchTab() {
        if (isSearchTabOpen(activeSearch)) {
            return activeSearch;
        }
        SearchResultTab selected = selectedSearchTab();
        if (selected != null) {
            return selected;
        }
        for (int i = tabs.getTabCount() - 1; i >= 0; i--) {
            SearchResultTab tab = SearchResultTab.fromComponent(tabs.getComponentAt(i));
            if (tab != null) {
                return tab;
            }
        }
        return null;
    }

    private boolean isSearchTabOpen(SearchResultTab tab) {
        if (tab == null) {
            return false;
        }
        for (int i = 0; i < tabs.getTabCount(); i++) {
            if (SearchResultTab.fromComponent(tabs.getComponentAt(i)) == tab) {
                return true;
            }
        }
        return false;
    }

    private GrepResultTab resolveGrepTab(boolean newTab) {
        if (!newTab) {
            GrepResultTab existing = findReusableGrepTab();
            if (existing != null) {
                tabs.setSelectedComponent(existing.tabComponent());
                return existing;
            }
        }
        return openNewGrepTab();
    }

    private GrepResultTab findReusableGrepTab() {
        if (isGrepTabOpen(activeGrep)) {
            return activeGrep;
        }
        GrepResultTab selected = selectedGrepTab();
        if (selected != null) {
            return selected;
        }
        for (int i = tabs.getTabCount() - 1; i >= 0; i--) {
            GrepResultTab tab = GrepResultTab.fromComponent(tabs.getComponentAt(i));
            if (tab != null) {
                return tab;
            }
        }
        return null;
    }

    private boolean isGrepTabOpen(GrepResultTab tab) {
        if (tab == null) {
            return false;
        }
        for (int i = 0; i < tabs.getTabCount(); i++) {
            if (GrepResultTab.fromComponent(tabs.getComponentAt(i)) == tab) {
                return true;
            }
        }
        return false;
    }

    private ExcelGrepResultTab resolveExcelGrepTab(boolean newTab) {
        if (!newTab) {
            ExcelGrepResultTab existing = findReusableExcelGrepTab();
            if (existing != null) {
                tabs.setSelectedComponent(existing.tabComponent());
                return existing;
            }
        }
        return openNewExcelGrepTab();
    }

    private ExcelGrepResultTab findReusableExcelGrepTab() {
        if (isExcelGrepTabOpen(activeExcelGrep)) {
            return activeExcelGrep;
        }
        ExcelGrepResultTab selected = selectedExcelGrepTab();
        if (selected != null) {
            return selected;
        }
        for (int i = tabs.getTabCount() - 1; i >= 0; i--) {
            ExcelGrepResultTab tab = ExcelGrepResultTab.fromComponent(tabs.getComponentAt(i));
            if (tab != null) {
                return tab;
            }
        }
        return null;
    }

    private boolean isExcelGrepTabOpen(ExcelGrepResultTab tab) {
        if (tab == null) {
            return false;
        }
        for (int i = 0; i < tabs.getTabCount(); i++) {
            if (ExcelGrepResultTab.fromComponent(tabs.getComponentAt(i)) == tab) {
                return true;
            }
        }
        return false;
    }

    private void renderBrowse() {
        model.setRows(browseRows);
        String source = switch (browseStatus.origin()) {
            case CACHE -> Messages.SOURCE_CACHE;
            case REFRESHING -> Messages.SOURCE_REFRESHING;
            case FILESYSTEM -> Messages.SOURCE_FS;
            case SEARCH -> Messages.SOURCE_SEARCH;
        };
        String detail = browseStatus.detail();
        String line = Messages.items(browseRows.size(), browseStatus.elapsedMillis(), source, detail);
        if (browseRows.isEmpty() && browseStatus.origin() != LoadStatus.Origin.REFRESHING) {
            line += " · " + Messages.EMPTY_FOLDER;
        }
        status.setText(line);
    }

    private ExtensionFilter currentFilter() {
        return ExtensionFilter.parse(includeExt.getText(), excludeExt.getText());
    }
}

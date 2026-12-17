package com.fastexplorer;

import java.util.List;

/**
 * English UI copy. Code identifiers stay in English.
 */
public final class Messages {
    private Messages() {
    }

    public static final String APP_NAME = "Fast Explorer";
    public static final String SUBTITLE = "Quickly list shared folders with names and basic attributes only";

    public static final String BACK = "Back";
    public static final String FORWARD = "Forward";
    public static final String UP = "Up";
    public static final String GO = "Go";
    public static final String REFRESH = "Refresh";
    public static final String SEARCH = "Search";
    public static final String SEARCH_GROUP = "Search";
    public static final String GREP = "Grep";
    public static final String GREP_GROUP = "Grep";
    public static final String GREP_LABEL = "Content";
    public static final String GREP_PLACEHOLDER = "Search file contents (ripgrep)";
    public static final String TIP_GREP = "Search the current folder with ripgrep (F4). Ctrl+F4 or Ctrl+click opens a new tab";
    public static final String GREP_REGEX = "Regex";
    public static final String TIP_GREP_REGEX = "When off, search as a fixed string (rg -F)";
    public static final String GREP_APPLY_FILTERS = "Apply search filters";
    public static final String TIP_GREP_APPLY_FILTERS = "When on, Grep uses the include/exclude filters above (file, folder, extension)";
    public static final String TIP_CANCEL_GREP = "Cancel the running Grep (Esc)";
    public static final String GREPPING = "Grepping…";
    public static final String GREP_CANCELLED = "Grep cancelled";
    public static final String GREP_DONE = "Grep done";
    public static final String GREP_TRUNCATED = "Stopped at the result limit";
    public static final String GREP_EMPTY_PATTERN = "Enter text to search for";
    public static final String ERR_RIPGREP = "Could not run ripgrep (rg)";
    public static final String EXCEL_GREP = "Excel Grep";
    public static final String TIP_EXCEL_GREP = "Search Excel text cache for the current folder with ripgrep. Enabled when this folder has been converted";
    public static final String EXCEL_GREPPING = "Excel Grepping…";
    public static final String EXCEL_GREP_CANCELLED = "Excel Grep cancelled";
    public static final String EXCEL_GREP_DONE = "Excel Grep done";
    public static final String EXCEL_GREP_UNAVAILABLE = "Convert this folder to Excel text first (folder right-click → Convert Excel to text)";
    public static final String EXCEL_CONVERT = "Convert Excel to text";
    public static final String EXCEL_BUSY = "This path is already being converted";
    public static final String EXCEL_RECONVERT = "Reconvert";
    public static final String EXCEL_DELETE_MENU = "Delete Excel cache";
    public static final String DELETE_EXCEL_CONFIRM = "Delete the Excel text cache for this folder. Local text files are removed; originals are kept.";
    public static final String EXCEL_FILTER_PLACEHOLDER = "Filter by path";
    public static final String EXCEL_COL_LAST = "Last converted";
    public static final String EXCEL_COL_FILES = "Excel files";
    public static final String OPEN_EXCEL_CACHE_TEXT = "Open local cache";
    public static final String TIP_OPEN_EXCEL_CACHE_TEXT = "Open the local text cache for this workbook";
    public static final String COPY_EXCEL_CACHE_DOWNLOADS = "Copy cache to Downloads folder";
    public static final String TIP_COPY_EXCEL_CACHE_DOWNLOADS = "Copy the local text cache into your Downloads folder";
    public static final String SEARCH_SUBFOLDERS = "Search subfolders";
    public static final String TIP_SEARCH_SUBFOLDERS = "When off, only the current folder is searched";
    public static final String CANCEL = "Cancel";
    public static final String CANCELLED = "Cancelled";
    public static final String THEME_DARK = "Dark";
    public static final String THEME_LIGHT = "Light";

    public static final String ADDRESS_PLACEHOLDER = "\\\\server\\share\\folder  or  D:\\data";
    public static final String INCLUDE_ROW = "Include";
    public static final String EXCLUDE_ROW = "Exclude";
    public static final String INCLUDE_FILE = "Include (file)";
    public static final String EXCLUDE_FILE = "Exclude (file)";
    public static final String INCLUDE_DIR = "Include (folder)";
    public static final String EXCLUDE_DIR = "Exclude (folder)";
    public static final String INCLUDE_FILE_PLACEHOLDER = "Files: *.java, report*";
    public static final String EXCLUDE_FILE_PLACEHOLDER = "Files: *.tmp, ~$*";
    public static final String INCLUDE_DIR_PLACEHOLDER = "Folders: src, src/main, src\\main";
    public static final String EXCLUDE_DIR_PLACEHOLDER = "Folders: node_modules, .git, vendor\\*";
    public static final String INCLUDE_EXT_PLACEHOLDER = "Extensions: java, xml, txt";
    public static final String EXCLUDE_EXT_PLACEHOLDER = "Extensions: tmp, bak, class";
    public static final String TIP_INCLUDE_FILE = "File names. Empty means all. Separate with commas, spaces, or semicolons. * and ? wildcards (case-insensitive)";
    public static final String TIP_EXCLUDE_FILE = "Exclude files with these names. Separate with commas, spaces, or semicolons. * and ? wildcards";
    public static final String TIP_INCLUDE_DIR = "Folder names on the relative path. Empty means all. Separate with commas, spaces, or semicolons. * and ?, and paths like src/main or src\\main (/ and \\ are the same)";
    public static final String TIP_EXCLUDE_DIR = "These folders are omitted from results and are not entered during search, Grep, or indexing. Defaults like .git can also be changed via search.exclude.dirs. Separate with commas, spaces, or semicolons. / and \\ both work";
    public static final String TIP_INCLUDE_EXT = "Extensions to include. Empty means all. Separate with commas, spaces, or semicolons. Leading dots are optional";
    public static final String TIP_EXCLUDE_EXT = "Extensions to exclude. Separate with commas, spaces, or semicolons. Leading dots are optional";
    public static final String MENU_COPY = "Copy path";
    public static final String COPY_FULL = "Copy full path";
    public static final String COPY_RELATIVE = "Copy relative path";
    public static final String COPY_FILE_NAME = "Copy file name";
    public static final String COPY_FOLDER_NAME = "Copy folder path";
    public static final String COPY_SHA1 = "Copy SHA1";
    public static final String COPY_GAV = "Copy GAV";
    public static final String COPY_NAME_PATH_SHA1_GAV = "Copy name, path, SHA1, GAV";
    public static final String HASHING = "Computing SHA1…";
    public static final String READING_GAV = "Reading GAV…";
    public static final String READING_FILE_INFO = "Reading file info…";
    public static final String HASH_CANCELLED = "SHA1 cancelled";
    public static final String GAV_CANCELLED = "GAV cancelled";
    public static final String FILE_INFO_CANCELLED = "File info cancelled";
    public static final String HASH_UNREADABLE = "(unreadable)";
    public static final String GAV_MISSING = "(unavailable)";
    public static final String COL_NAME = "Name";
    public static final String COL_LOCATION = "Location";
    public static final String COL_KIND = "Kind";
    public static final String COL_SIZE = "Size";
    public static final String COL_MODIFIED = "Modified";
    public static final String COL_FILE = "File";
    public static final String COL_LINE = "Line";
    public static final String COL_CONTENT = "Content";
    public static final String COPY_LINE_CONTENT = "Copy line content";

    public static final String KIND_DIR = "Folder";
    public static final String KIND_FILE = "File";
    public static final String KIND_LINK = "Link";

    public static final String LOADING = "Loading…";
    public static final String SEARCHING = "Searching…";
    public static final String EMPTY_FOLDER = "This folder is empty";
    public static final String NO_HITS = "No matching files";

    public static final String MENU_FILE = "File";
    public static final String MENU_VIEW = "View";
    public static final String MENU_SETTINGS = "Settings";
    public static final String MENU_HELP = "Help";
    public static final String MENU_OPEN_CONFIG = "Open settings folder";
    public static final String MENU_EXIT = "Exit";
    public static final String MENU_ABOUT = "About";
    public static final String MENU_TOGGLE_THEME = "Dark mode";
    public static final String MENU_FAV_EXPORT = "Export favorites…";
    public static final String MENU_FAV_IMPORT = "Import favorites…";
    public static final String MENU_OPEN_FILE_CACHE = "Open local cache";
    public static final String MENU_CLEAR_FILE_CACHE = "Clear local cache";
    public static final String MENU_CLEAR_HISTORY = "Clear input history";
    public static final String MENU_INDEX_CURRENT = "Index this folder";
    public static final String MENU_EXCEL_CURRENT = "Convert Excel in this folder";
    public static final String MENU_CLOSE_ALL_SEARCH = "Close all search tabs";
    public static final String MENU_SET_EDITOR = "Set external editor…";
    public static final String MENU_SET_RIPGREP = "Set ripgrep path…";
    public static final String MENU_SET_LIST_FILE_OPEN = "File open on double-click…";
    public static final String LIST_FILE_OPEN_PROMPT = "When double-clicking or pressing Enter on a file in List / name search:";
    public static final String LIST_FILE_OPEN_ORIGINAL = "Open original (associated application)";
    public static final String LIST_FILE_OPEN_EDITOR = "Open in external editor";
    public static final String LIST_FILE_OPEN_LOCAL_CACHE = "Open local cache copy";
    public static final String LIST_FILE_OPEN_SAVED = "File open action saved";
    public static final String EDITOR_BROWSE = "Browse…";
    public static final String EDITOR_PROMPT = "External editor executable";
    public static final String EDITOR_HINT = "Example: C:\\Program Files\\Microsoft VS Code\\Code.exe";
    public static final String EDITOR_NOT_SET = "External editor is not set. Choose one from the Settings menu.";
    public static final String EDITOR_SAVED = "External editor saved";
    public static final String RIPGREP_PROMPT = "ripgrep (rg) executable";
    public static final String RIPGREP_HINT = "Leave empty to use rg on PATH. Example: C:\\tools\\rg.exe";
    public static final String RIPGREP_SAVED = "ripgrep path saved";
    public static final String EXECUTABLE_FILTER = "Executables (*.exe;*.bat;*.cmd)";
    public static final String HISTORY_CLEARED = "Input history cleared";
    public static final String FILE_CACHE_CLEARED = "Local cache cleared";
    public static final String CACHE_LABEL = "Cache: ";
    public static final String HISTORY_DELETE_ITEM = "Remove this history entry";
    public static final String HISTORY_CLEAR_FIELD = "Clear history";
    public static final String UNNAMED = "Untitled";

    public static final String TAB_LIST = "List";
    public static final String TAB_SEARCH = "Search";
    public static final String TAB_GREP = "Grep";
    public static final String TAB_EXCEL_GREP = "Excel Grep";
    public static final String TAB_INDEX = "Index";
    public static final String TAB_EXCEL_CACHE = "Excel Cache";
    public static final String TIP_CLOSE_TAB = "Close tab";
    public static final String RESULT_FILTER_NAME = "Filter by file name";
    public static final String RESULT_FILTER_CONTENT = "Filter by content";
    public static final String TIP_RESULT_FILTER_NAME = "Filter the current list by file name (case-insensitive)";
    public static final String TIP_RESULT_FILTER_CONTENT = "Filter Grep hits by line content (case-insensitive)";

    public static final String OPEN_IN_EXPLORER = "Open in Explorer";
    public static final String REVEAL_IN_EXPLORER = "Reveal in Explorer";
    public static final String OPEN_ORIGINAL = "Open original";
    public static final String OPEN_EXTERNAL_EDITOR = "Open in external editor";
    public static final String OPEN_LOCAL_CACHE = "Open local cache copy";
    public static final String COPY_TO_DOWNLOADS = "Copy to Downloads folder";
    public static final String INDEX_BUILD = "Build index";
    public static final String TIP_EXPLORER_WINDOWS = "This action is available on Windows only";
    public static final String TIP_OPEN_ORIGINAL = "Open the file on the server with its associated application";
    public static final String TIP_EXTERNAL_EDITOR = "Open the file on the server with the configured external editor";
    public static final String TIP_LOCAL_CACHE = "Copy the shared file locally and open it. Edits are not written back to the server";
    public static final String TIP_COPY_TO_DOWNLOADS = "Copy the selected file(s) into your Downloads folder";
    public static final String START_FALLBACK = "Could not open the previous folder. Showing home.";
    public static final String INDEX_BUSY = "This path is already being indexed";
    public static final String CLEAR_CACHE_CONFIRM = "Delete locally copied files. Files on the server are not removed.";
    public static final String DELETE_INDEX_CONFIRM = "Delete the index for this folder. Matching search-cache entries are removed too.";
    public static final String COPY_CANCELLED = "Local copy cancelled";
    public static final String ERR_DOWNLOADS = "Could not copy to Downloads";

    public static final String INDEX_FILTER_PLACEHOLDER = "Filter by path";
    public static final String INDEX_OPEN = "Open";
    public static final String INDEX_REINDEX = "Reindex";
    public static final String INDEX_DELETE = "Delete";
    public static final String INDEX_DELETE_MENU = "Delete index";
    public static final String INDEX_COL_PATH = "Path";
    public static final String INDEX_COL_STATUS = "Status";
    public static final String INDEX_COL_LAST = "Last indexed";
    public static final String INDEX_COL_FOLDERS = "Folders";
    public static final String INDEX_COL_FILES = "Files";
    public static final String INDEX_COL_DURATION = "Duration";
    public static final String INDEX_STATUS_RUNNING = "Running";
    public static final String INDEX_STATUS_DONE = "Done";
    public static final String INDEX_STATUS_CANCELLED = "Cancelled";
    public static final String INDEX_STATUS_ERROR = "Error";

    public static final String FAVORITES = "Favorites";
    public static final String FAV_FILTER = "Filter favorites";
    public static final String FAV_ADD_CURRENT = "Add current";
    public static final String FAV_ADD_GROUP = "Group";
    public static final String FAV_COLLAPSE_ALL = "Collapse all";
    public static final String FAV_EXPAND_UNDER = "Expand all under";
    public static final String FAV_ADD_SELECTED = "Add to favorites";
    public static final String FAV_RENAME = "Rename";
    public static final String FAV_DELETE = "Delete";
    public static final String FAV_MOVE_TO = "Move";
    public static final String FAV_MOVE_ROOT = "Top level";
    public static final String FAV_NEW_GROUP = "New group";
    public static final String FAV_UP = "Move up";
    public static final String FAV_DOWN = "Move down";
    public static final String FAV_DELETE_GROUP = "Delete this group and everything inside it.";
    public static final String FAV_IMPORT_CONFIRM = "Replace current favorites with the file contents.";
    public static final String FAV_NONE = "No matching favorites";

    public static final String TIP_FAV_ADD = "Add the current folder to favorites (or into the selected group)";
    public static final String TIP_FAV_GROUP = "Create a group";
    public static final String TIP_FAV_COLLAPSE_ALL = "Collapse the entire favorites tree";
    public static final String TIP_FAV_EXPAND_UNDER = "Expand everything under this group";
    public static final String TIP_FAV_FILTER = "Filter by display name and path";

    public static final String ERR_FAV_LOAD = "Could not load favorites. Starting with an empty list";
    public static final String ERR_FAV_SAVE = "Could not save favorites";
    public static final String ERR_FAV_MOVE = "Cannot move there";
    public static final String ERR_FAV_NAME = "Enter a name";

    public static final String ERR_NOT_FOUND = "Path not found";
    public static final String ERR_NOT_DIR = "Not a folder";
    public static final String ERR_DENIED = "Access denied";
    public static final String ERR_TIMEOUT = "Timed out. The server may be unresponsive";
    public static final String ERR_UNREACHABLE = "Cannot reach the server";
    public static final String ERR_IO = "Cannot read";
    public static final String ERR_REFRESH_PREFIX = "Refresh failed (showing cache): ";
    public static final String ERR_CACHE_FALLBACK = "Could not open the cache file; using an in-memory cache for this session";
    public static final String ERR_OPEN_FILE = "Could not open the file";
    public static final String ERR_DESKTOP = "This environment cannot open files with associations";
    public static final String ERR_EMPTY_PATH = "Enter a path";
    public static final String ERR_BAD_PATH = "Cannot parse the path";
    public static final String ERR_HEADLESS = "No display available for the GUI. --self-check still works.";
    public static final String ERR_PARTIAL = "Some folders could not be read";

    public static final String TIP_BACK = "Back (Alt+←)";
    public static final String TIP_FORWARD = "Forward (Alt+→)";
    public static final String TIP_UP = "Parent folder (Alt+↑ or Backspace)";
    public static final String TIP_REFRESH = "Reload without using cache (F5)";
    public static final String TIP_ADDRESS = "UNC or local path (Ctrl+L)";
    public static final String TIP_SEARCH = "Run search (F3). Ctrl+F3 or Ctrl+click opens a new tab";
    public static final String TIP_THEME = "Toggle light and dark";
    public static final String TIP_CANCEL = "Cancel the running search, Grep, or index (Esc)";

    public static final String SOURCE_CACHE = "Cache";
    public static final String SOURCE_REFRESHING = "Cache · refreshing";
    public static final String SOURCE_FS = "File system";
    public static final String SOURCE_SEARCH = "Search";
    public static final String SEARCH_FROM_CACHE = "From cache";
    public static final String SEARCH_DONE = "Done";
    public static final String SEARCH_TARGET = "Target";
    public static final String SEARCH_SCANNED = "scanned";
    public static final String SEARCH_FAILED = "failed";
    public static final String FOLDERS_WORD = "folders";
    public static final String FILES_WORD = "files";
    public static final String HITS_WORD = "hits";
    public static final String EXT_PREFIX = "ext ";
    public static final String EXCLUDE_PREFIX = "exclude ";
    public static final String NO_FOLDERS = "no folders";
    public static final String MEMORY = "memory";

    public static String items(int count, long millis, String source, String detail) {
        String line = count + " items · " + millis + " ms · " + source;
        if (detail != null && !detail.isEmpty()) {
            line += " · " + detail;
        }
        return line;
    }

    public static String partialRead(int errors) {
        return ERR_PARTIAL + " (" + errors + ")";
    }

    public static String attributeStats(int cacheHits, int reads) {
        return "attr cache " + cacheHits + " / reads " + reads;
    }

    public static String copying(String name, long copied, long total) {
        return "Copying locally… " + name + "  " + com.fastexplorer.ui.Formatters.size(copied)
                + " / " + com.fastexplorer.ui.Formatters.size(Math.max(copied, total));
    }

    public static String openedWritable(String path) {
        return "Opened local copy. Edits to this copy are not written back to the server: " + path;
    }

    public static String copiedToDownloads(int count, String path) {
        if (count <= 1) {
            return "Copied to Downloads: " + path;
        }
        return "Copied " + count + " files to Downloads: " + path;
    }

    public static String copied(int count) {
        return "Copied " + count;
    }

    /** Status text after copying digest / GAV lines: show the value when there is only one. */
    public static String copiedLines(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return copied(0);
        }
        if (lines.size() == 1) {
            return lines.get(0);
        }
        return copied(lines.size()) + " · " + lines.get(0);
    }

    public static String indexing(String path, int folders, int files, long millis) {
        return "Indexing… " + path + " · " + FOLDERS_WORD + " " + folders
                + " · " + FILES_WORD + " " + files + " · " + millis + " ms";
    }

    public static String indexDone(String path, int folders, int files) {
        return "Index done · " + path + " · " + FOLDERS_WORD + " " + folders + " · " + FILES_WORD + " " + files;
    }

    public static String indexCancelled(String path) {
        return "Index cancelled · " + path;
    }

    public static String indexFailed(String message) {
        return "Index failed · " + message;
    }

    public static String convertingExcel(String path, int folders, int excelFiles, long millis) {
        return "Converting Excel… " + path + " · " + FOLDERS_WORD + " " + folders
                + " · Excel " + excelFiles + " · " + millis + " ms";
    }

    public static String excelConvertDone(String path, int folders, int excelFiles) {
        return "Excel convert done · " + path + " · " + FOLDERS_WORD + " " + folders
                + " · Excel " + excelFiles;
    }

    public static String excelConvertCancelled(String path) {
        return "Excel convert cancelled · " + path;
    }

    public static String excelConvertFailed(String message) {
        return "Excel convert failed · " + message;
    }

    public static String grepHits(int hits, long millis) {
        return TAB_GREP + " · " + hits + " " + HITS_WORD + " · " + millis + " ms";
    }

    public static String excelGrepHits(int hits, long millis) {
        return TAB_EXCEL_GREP + " · " + hits + " " + HITS_WORD + " · " + millis + " ms";
    }

    public static String scannedFolders(int scanned) {
        return SEARCH_SCANNED + " " + scanned + " " + FOLDERS_WORD;
    }
}

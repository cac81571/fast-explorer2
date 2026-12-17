# Fast Explorer

A lightweight file explorer for Windows file servers (UNC / SMB). It lists folders faster than Explorer by reading names and basic attributes only, closer to PowerShell `Get-ChildItem`.

## Why Windows Explorer is slow

When Explorer opens a folder, reading directory entries is only the start. Extra work runs around the listing:

- **Shell extensions.** Context menus, extra columns, and info tips load COM extensions per folder. On network shares, that load alone means round trips.
- **Thumbnails and previews.** Images, PDFs, and Office files are opened to build thumbnails. On shares that adds unread-for-listing traffic per file.
- **Property handlers.** Details beyond size and modified time (tags, capture date, page count, …) are fetched by per-type handlers.
- **Icon resolution and the icon cache.** Each file pulls its association icon — the same class of cost as calling `FileSystemView.getSystemIcon` one by one.

On high-latency shares, those per-file round trips become wait time. `Get-ChildItem` only uses `FindFirstFile` / `FindNextFile` for name and basic attributes, so it feels different. Fast Explorer follows that approach.

## Design

- Listings use Java NIO `DirectoryStream` (`Files.newDirectoryStream`) only. No `File.listFiles`, no shell extensions.
- Icons are generic folder / file / link images only. No per-file icon resolution, thumbnails, or property handlers.
- Attributes come from one `BasicFileAttributes` snapshot. On Windows, `DirectoryStream` attaches `FindNextFile`’s `WIN32_FIND_DATA` as an internal `BasicFileAttributesHolder` on the path. `Files.readAttributes` does not use that cache, so the JVM is started with `--add-opens java.base/sun.nio.fs=ALL-UNNAMED` and the holder is read directly. Only entries without it (`FindFirstFile`’s first entry, Linux, or a launch without the flag) call `Files.readAttributes` once. Size is stored for regular files only; directories show “—”.
- Results are stored in embedded H2 under the user home (`~/.fastexplorer`). File names are indexed in a lowercased `name_lower` column.
  - **Within TTL:** show the cache and stop.
  - **Expired:** show the cache immediately, refresh in the background, then swap the table (stale-while-revalidate). On refresh failure, keep the cache and show an error.
- Search first queries H2 with `LIKE` on indexed `name_lower` under the current folder and shows hits immediately. With extensions set, it also filters on the lowercased indexed `ext` column. Then it walks only uncached or expired folders in the background, writing matching hits to the cache and streaming them into the table. Search can be cancelled.
- Filesystem and DB work run on background threads. Navigating away discards the previous listing by generation. The status bar shows count, elapsed time, and cache vs file system.
- The left favorites panel is a tree of groups (nestable) and folders. Click opens that path. UNC opens also run in the background so the UI stays responsive. Content is saved in `favorites.json`.
- Access denied, missing paths, unreachable servers, and timeouts use on-screen messages instead of blocking dialogs. Even when a native call cannot be interrupted, the waiter returns on timeout (leftover work stays on a daemon thread).

## Requirements

- JDK 21
- Maven 3.8+
- Windows 10 / 11 (for UNC)

Linux builds, tests, and local-disk runs work. UNC is aimed at Windows.

## Build

```bat
mvn test
mvn -DskipTests package
```

The fat JAR is `target\fast-explorer.jar`.

## Run (Windows)

Command Prompt:

```bat
java --add-opens java.base/sun.nio.fs=ALL-UNNAMED --add-exports java.base/sun.nio.fs=ALL-UNNAMED -jar target\fast-explorer.jar
```

Open a share directly:

```bat
java --add-opens java.base/sun.nio.fs=ALL-UNNAMED --add-exports java.base/sun.nio.fs=ALL-UNNAMED -jar target\fast-explorer.jar \\fileserver\share\projects
```

`run.bat` starts the JAR with the same flags:

```bat
run.bat \\fileserver\share\projects
```

`--add-opens` lets the app read attribute caches attached during enumeration. Double-clicking the JAR on Windows relaunches once with the flags. Without them it still runs, but calls `readAttributes` per entry.

Linux / macOS:

```bash
./run.sh
./run.sh /path/to/folder
```

### VS Code

Open the folder and load it as a Maven project with Extension Pack for Java. Run **Fast Explorer** from `.vscode/launch.json` for the JVM flags above. Test flags live in `.vscode/settings.json`.

## Usage

- Enter `\\server\share\folder` or `D:\data` in the address bar and press Enter (relative paths are based on the current folder)
- Double-click or Enter opens a folder. For files, the action is configurable under **Settings → File open on double-click** (Open original / external editor / local cache copy; default is Open original via `Desktop.open`)
- Back / Forward / Up (Alt+← / Alt+→ / Alt+↑; Backspace goes up when the list has focus)
- F5 or Refresh shows the cache then reloads
- Search filters: Include/Exclude for file, folder, and extension. Separate with commas, spaces, or semicolons (case-insensitive). `*` and `?` are wildcards; otherwise substring match. Empty include means everything. File rules match file names only. Folder rules match folder names on the relative path from the search root (`src/main` matches the whole path segment). Exclude folders such as `node_modules`, `.git`, and `target` are omitted from results and are not entered during search or indexing
- Grep uses ripgrep on the current folder (F4). Optionally apply the same include/exclude filters. F3 runs name search. Esc cancels. Hold Ctrl with F3/F4 or the button to open a new tab; otherwise the current search/grep tab is reused
- Location in search results is relative to the search root by default. Hover a row for the full path. The location column sorts by the displayed string
- Context menu **Copy path** can copy full path, relative path, file name, or folder path. Multi-select copies one entry per line (CRLF on Windows)
- Extension fields accept `java, xml, .txt` (comma/space separated). Empty means all. Only the suffix after the last dot counts (`archive.tar.gz` → `gz`; `.gitignore` has no extension). Case-insensitive
- Dark / Light theme toggle (saved in settings)
- Ctrl+L focuses the address bar
- Back / Forward / Up are arrow buttons and dim when unavailable

### Context menu

Works on list and search results.

- Folder: **Open in Explorer**, **Build index**. Same actions on favorite folders
- File: **Reveal in Explorer** (`explorer.exe /select,"path"`, works on UNC)
- File: **Open original** with the associated app on the server; **Open in external editor** with the configured editor (Settings → Set external editor)
- File: **Open local cache copy**. Copies from the share into `filecache`, then opens with the association. Same size and modified time skips the copy. Writes go to a temp file then replace; nothing is written back to the server
- **Copy path** for full / relative / name / folder path
- Explorer actions are Windows-only (menu stays, items disabled elsewhere)

While copying, the status bar shows progress; **Cancel** stops it. **Open local cache** / **Clear local cache** in the menu open the store or purge old copies. Over the size limit, unused copies are removed first.

### Index

Folder context menu, favorites, or **View → Index this folder** walks that tree into H2 so later searches hit the index more often. Indexing uses one dedicated thread and does not block the UI or normal navigation. Unreachable folders are skipped. Overlapping jobs for the same path or a parent/child are not started. On reindex, folders that match name/kind/size/modified in the cache skip the H2 write. Progress metadata saves are throttled.

The **Index** tab shows path, status (Done / Running / Cancelled / Error), last run time, folder count, file count, and duration. Counts update while running. Double-click opens the folder. Reindex, cancel, and delete (with confirm; also clears matching search cache) are available.

### Input history and last folder

Address, search filters, extensions, and Grep have history fields. Newest first; duplicates merge case-insensitively. Typing completes from history. Open the dropdown and press Delete, or use **Remove this history entry** on the context menu. **File → Clear input history** clears all. Cap is `history.max.entries` (default 50).

On launch, the last opened folder loads in the background. A CLI path wins. If the previous folder does not respond, cached data is shown when available, otherwise home. Startup does not wait.

### Favorites

Tree on the left. Drag the divider to resize; position is saved.

- **Add current** adds the open folder (into the selected group if any)
- Right-click a list folder → **Add to favorites**, or drag onto the tree
- **Group** creates a category; groups may nest
- Right-click to rename, delete, move up/down, or **Move** to another group. Groups get **Expand all under**. Drag within the tree to reorder or reparent
- The filter field matches display name and path (case-insensitive). Matching items keep their parent groups; a matching group shows all of its children
- Click a favorite to open it; listing still loads in the background on slow servers
- **Export favorites…** / **Import favorites…** exchange the same JSON. Import replaces the current tree

Saved as `favorites.json` in the settings folder.

## Settings

Created on first launch:

- Windows: `%USERPROFILE%\.fastexplorer\config.properties`
- Linux: `~/.fastexplorer/config.properties`

```properties
# Cache TTL in seconds. Within TTL, only the cache is shown.
# 0 shows the cache immediately, then always refreshes from the file system.
cache.ttl.seconds=3600

# Per-folder listing timeout in seconds
listing.timeout.seconds=30

# Max folders walked during search
search.max.directories=5000

# Max search results
search.max.results=5000

# light or dark
theme=light

# Fixed start path (optional). Used only when last.path is empty. CLI args win.
initial.path=

# Favorites / list divider position in pixels
favorites.divider=260

# Last folder shown. Opened on next launch. CLI args win.
last.path=

# Max address / search / extension history entries
history.max.entries=50

# Local file cache. Empty means filecache under the settings folder. Limit is MB
filecache.dir=
filecache.max.mb=2048

# Index walk depth. 0 means unlimited
index.max.depth=0

# Search result location: relative (from search root) or absolute
path.display=relative

# Also search subfolders
search.subfolders=true

# Use the name cache (index) when searching
search.use.index=true

# Folder names always excluded from search, Grep, and indexing. Comma-separated
search.exclude.dirs=.git,node_modules,target,.svn,.hg,__pycache__,.idea,.vs

# External editor executable (context menu “Open in external editor”)
# Example: C:\\Program Files\\Microsoft VS Code\\Code.exe
external.editor=

# ripgrep (rg) executable. Empty uses rg on PATH
ripgrep.path=
```

The cache DB is `cache.mv.db` in the same folder, favorites `favorites.json`, history `history`, index metadata `index-meta`. **File → Open settings folder** opens it. Unreadable numeric values fall back to defaults.

## Tests

No GUI required. Temporary directories and H2 cover listing, favorites, extensions, file cache, index, and history.

```bat
mvn test
```

Headless JAR smoke check:

```bat
java -jar target\fast-explorer.jar --self-check
```

`self-check: OK` with exit code 0 means listing, cache, name search, and favorites save work.

## Limits

- The first system call to an unresponsive server may be uninterruptible from Java. After timeout the UI stops waiting, but a daemon thread for that call may remain. It does not block app exit.
- Search `LIKE '%keyword%'` is substring. Prefix matches use the index best, but cached names still return before walking the file system.
- Search is under the current folder with a folder-walk cap. Broad searches from a drive root walk the share up to that cap. Cancellable.
- Directory symlinks are not followed into automatically. Junctions that enumerate as directories open as folders.
- No thumbnails, previews, or Explorer extra columns.

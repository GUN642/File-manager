package app.voidfiles.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode(val label: String) {
    BLACK("Schwarz"),
    GRAPHITE("Graphit"),
    STEEL("Stahl"),
    PAPER("Papier"),
    WHITE("Weiß"),
    SYSTEM("System"),
    DYNAMIC("Material You"),
}

enum class Accent(val label: String, val argb: Long) {
    RED("Rot", 0xFFD71921),
    MONO("Mono", 0xFFFFFFFF),
    YELLOW("Gelb", 0xFFFFC400),
    ORANGE("Orange", 0xFFFF6A13),
    GREEN("Grün", 0xFF34C759),
    BLUE("Blau", 0xFF3D7BFF),
    PINK("Pink", 0xFFFF4F8B),
}

/** Typeface of the whole app. */
enum class AppFont(val label: String) { STANDARD("Standard"), CHAKRA_PETCH("Chakra Petch") }

enum class SortBy(val label: String) { NAME("Name"), DATE("Datum"), SIZE("Größe"), TYPE("Typ") }

enum class ViewMode { LIST, GRID }

/** Sort order remembered for one folder. */
data class FolderSort(val sortBy: SortBy, val ascending: Boolean)

data class CloudRoot(val uri: String, val label: String) {
    fun encode() = "$label\u0000$uri"

    companion object {
        fun decode(s: String): CloudRoot? {
            val i = s.indexOf('\u0000')
            if (i < 0) return null
            return CloudRoot(uri = s.substring(i + 1), label = s.substring(0, i))
        }
    }
}

data class AppSettings(
    val theme: ThemeMode = ThemeMode.BLACK,
    val accent: Accent = Accent.RED,
    val font: AppFont = AppFont.STANDARD,
    val dotHeadings: Boolean = true,
    val viewMode: ViewMode = ViewMode.LIST,
    val showHidden: Boolean = false,
    val foldersFirst: Boolean = true,
    val sortBy: SortBy = SortBy.NAME,
    val sortAscending: Boolean = true,
    val useTrash: Boolean = true,
    val confirmDelete: Boolean = true,
    val dualPaneLandscape: Boolean = false,
    val thumbnails: Boolean = true,
    val dotGrid: Boolean = true,
    val autoUpdateCheck: Boolean = true,
    val internalViewer: Boolean = true,
    val swipeGestures: Boolean = true,
    val dualPortrait: Boolean = true,
    /** Ordered folder paths shown under "Schnellzugriff". */
    val quickAccess: List<String> = emptyList(),
    val cloudRoots: List<CloudRoot> = emptyList(),
    /** Starred files (absolute paths), shown under "Favoriten". */
    val favorites: List<String> = emptyList(),
    /** Per-folder sort orders, keyed by folder path. */
    val folderSorts: Map<String, FolderSort> = emptyMap(),
    /** Trash entries older than this many days are removed automatically (0 = never). */
    val trashDays: Int = 30,
    /** Red dot for files added since the last visit of a folder. */
    val newDots: Boolean = true,
    /** Mouse like on a PC (Samsung DeX): click selects, double-click opens. */
    val mouseDesktop: Boolean = true,
    /** Short info (keywords, photo data …) under a selected file. */
    val fileSummary: Boolean = true,
    /** Colour mark per path (index into the tag colours). */
    val tags: Map<String, Int> = emptyMap(),
    /** Show the size of folders in the list (computed in the background). */
    val folderSizes: Boolean = true,
    val fileBadges: Boolean = true,
)

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {
    private object K {
        val theme = stringPreferencesKey("theme")
        val accent = stringPreferencesKey("accent")
        val font = stringPreferencesKey("font")
        val dotHeadings = booleanPreferencesKey("dot_headings")
        val viewMode = stringPreferencesKey("view_mode")
        val showHidden = booleanPreferencesKey("show_hidden")
        val foldersFirst = booleanPreferencesKey("folders_first")
        val sortBy = stringPreferencesKey("sort_by")
        val sortAscending = booleanPreferencesKey("sort_asc")
        val useTrash = booleanPreferencesKey("use_trash")
        val confirmDelete = booleanPreferencesKey("confirm_delete")
        val dualPane = booleanPreferencesKey("dual_pane")
        val thumbnails = booleanPreferencesKey("thumbnails")
        val dotGrid = booleanPreferencesKey("dot_grid")
        val autoUpdate = booleanPreferencesKey("auto_update")
        val internalViewer = booleanPreferencesKey("internal_viewer")
        val swipe = booleanPreferencesKey("swipe_gestures")
        val dualPortrait = booleanPreferencesKey("dual_portrait")
        val bookmarks = stringSetPreferencesKey("bookmarks")
        val quickAccess = stringPreferencesKey("quick_access")
        val cloudRoots = stringSetPreferencesKey("cloud_roots")
        val favorites = stringSetPreferencesKey("favorites")
        val folderSorts = stringSetPreferencesKey("folder_sorts")
        val trashDays = intPreferencesKey("trash_days")
        val newDots = booleanPreferencesKey("new_dots")
        val mouseDesktop = booleanPreferencesKey("mouse_desktop")
        val fileSummary = booleanPreferencesKey("file_summary")
        val tags = stringSetPreferencesKey("tags")
        val folderSizes = booleanPreferencesKey("folder_sizes")
        val fileBadges = booleanPreferencesKey("file_badges")
    }

    private inline fun <reified T : Enum<T>> Preferences.enum(key: Preferences.Key<String>, default: T): T =
        this[key]?.let { v -> enumValues<T>().firstOrNull { it.name == v } } ?: default

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        val d = AppSettings()
        AppSettings(
            theme = p.enum(K.theme, d.theme),
            accent = p.enum(K.accent, d.accent),
            font = p.enum(K.font, d.font),
            dotHeadings = p[K.dotHeadings] ?: d.dotHeadings,
            viewMode = p.enum(K.viewMode, d.viewMode),
            showHidden = p[K.showHidden] ?: d.showHidden,
            foldersFirst = p[K.foldersFirst] ?: d.foldersFirst,
            sortBy = p.enum(K.sortBy, d.sortBy),
            sortAscending = p[K.sortAscending] ?: d.sortAscending,
            useTrash = p[K.useTrash] ?: d.useTrash,
            confirmDelete = p[K.confirmDelete] ?: d.confirmDelete,
            dualPaneLandscape = p[K.dualPane] ?: d.dualPaneLandscape,
            thumbnails = p[K.thumbnails] ?: d.thumbnails,
            dotGrid = p[K.dotGrid] ?: d.dotGrid,
            autoUpdateCheck = p[K.autoUpdate] ?: d.autoUpdateCheck,
            internalViewer = p[K.internalViewer] ?: d.internalViewer,
            swipeGestures = p[K.swipe] ?: d.swipeGestures,
            dualPortrait = p[K.dualPortrait] ?: d.dualPortrait,
            quickAccess = p[K.quickAccess]?.split('\n')?.filter { it.isNotBlank() }
                ?: (Storage.defaultQuickPaths() + (p[K.bookmarks] ?: emptySet()).sorted()).distinct(),
            cloudRoots = (p[K.cloudRoots] ?: emptySet()).mapNotNull { CloudRoot.decode(it) }.sortedBy { it.label.lowercase() },
            favorites = (p[K.favorites] ?: emptySet()).sortedBy { it.substringAfterLast('/').lowercase() },
            folderSorts = (p[K.folderSorts] ?: emptySet()).mapNotNull { decodeSort(it) }.toMap(),
            trashDays = p[K.trashDays] ?: d.trashDays,
            newDots = p[K.newDots] ?: d.newDots,
            mouseDesktop = p[K.mouseDesktop] ?: d.mouseDesktop,
            fileSummary = p[K.fileSummary] ?: d.fileSummary,
            tags = (p[K.tags] ?: emptySet()).mapNotNull { e ->
                val color = e.substringBefore('\u0000').toIntOrNull() ?: return@mapNotNull null
                e.substringAfter('\u0000') to color
            }.toMap(),
            folderSizes = p[K.folderSizes] ?: d.folderSizes,
            fileBadges = p[K.fileBadges] ?: d.fileBadges,
        )
    }

    suspend fun setTheme(v: ThemeMode) = context.dataStore.edit { it[K.theme] = v.name }
    suspend fun setAccent(v: Accent) = context.dataStore.edit { it[K.accent] = v.name }
    suspend fun setFont(v: AppFont) = context.dataStore.edit { it[K.font] = v.name }
    suspend fun setDotHeadings(v: Boolean) = context.dataStore.edit { it[K.dotHeadings] = v }
    suspend fun setViewMode(v: ViewMode) = context.dataStore.edit { it[K.viewMode] = v.name }
    suspend fun setShowHidden(v: Boolean) = context.dataStore.edit { it[K.showHidden] = v }
    suspend fun setFoldersFirst(v: Boolean) = context.dataStore.edit { it[K.foldersFirst] = v }
    suspend fun setSort(by: SortBy, ascending: Boolean) = context.dataStore.edit {
        it[K.sortBy] = by.name
        it[K.sortAscending] = ascending
    }
    suspend fun setUseTrash(v: Boolean) = context.dataStore.edit { it[K.useTrash] = v }
    suspend fun setConfirmDelete(v: Boolean) = context.dataStore.edit { it[K.confirmDelete] = v }
    suspend fun setDualPane(v: Boolean) = context.dataStore.edit { it[K.dualPane] = v }
    suspend fun setThumbnails(v: Boolean) = context.dataStore.edit { it[K.thumbnails] = v }
    suspend fun setDotGrid(v: Boolean) = context.dataStore.edit { it[K.dotGrid] = v }
    suspend fun setAutoUpdate(v: Boolean) = context.dataStore.edit { it[K.autoUpdate] = v }
    suspend fun setInternalViewer(v: Boolean) = context.dataStore.edit { it[K.internalViewer] = v }
    suspend fun setSwipeGestures(v: Boolean) = context.dataStore.edit { it[K.swipe] = v }
    suspend fun setDualPortrait(v: Boolean) = context.dataStore.edit { it[K.dualPortrait] = v }

    private fun Preferences.quickList(): List<String> = this[K.quickAccess]?.split('\n')?.filter { it.isNotBlank() }
        ?: (Storage.defaultQuickPaths() + (this[K.bookmarks] ?: emptySet()).sorted()).distinct()

    suspend fun addQuickAccess(path: String) = context.dataStore.edit {
        val cur = it.quickList()
        if (path !in cur) it[K.quickAccess] = (cur + path).joinToString("\n")
    }

    suspend fun removeQuickAccess(path: String) = context.dataStore.edit {
        it[K.quickAccess] = (it.quickList() - path).joinToString("\n")
    }

    suspend fun moveQuickAccess(path: String, delta: Int) = context.dataStore.edit {
        val list = it.quickList().toMutableList()
        val i = list.indexOf(path)
        val j = i + delta
        if (i >= 0 && j in list.indices) {
            list.add(j, list.removeAt(i))
            it[K.quickAccess] = list.joinToString("\n")
        }
    }

    suspend fun resetQuickAccess() = context.dataStore.edit { it.remove(K.quickAccess) }

    private fun decodeSort(s: String): Pair<String, FolderSort>? {
        val parts = s.split('\u0000')
        if (parts.size != 3) return null
        val by = SortBy.entries.firstOrNull { it.name == parts[1] } ?: return null
        return parts[0] to FolderSort(by, parts[2] == "1")
    }

    /** Remembers [sort] for [folder]; null forgets it (the folder follows the global order again). */
    suspend fun setFolderSort(folder: String, sort: FolderSort?) = context.dataStore.edit {
        val rest = (it[K.folderSorts] ?: emptySet()).filterNot { e -> e.startsWith(folder + "\u0000") }.toSet()
        it[K.folderSorts] = if (sort == null) rest else rest + "$folder\u0000${sort.sortBy.name}\u0000${if (sort.ascending) "1" else "0"}"
    }

    suspend fun toggleFavorite(path: String) = context.dataStore.edit {
        val cur = it[K.favorites] ?: emptySet()
        it[K.favorites] = if (path in cur) cur - path else cur + path
    }

    suspend fun removeFavorite(path: String) = context.dataStore.edit {
        it[K.favorites] = (it[K.favorites] ?: emptySet()) - path
    }

    suspend fun setTrashDays(v: Int) = context.dataStore.edit { it[K.trashDays] = v }
    suspend fun setNewDots(v: Boolean) = context.dataStore.edit { it[K.newDots] = v }
    suspend fun setMouseDesktop(v: Boolean) = context.dataStore.edit { it[K.mouseDesktop] = v }
    suspend fun setFileSummary(v: Boolean) = context.dataStore.edit { it[K.fileSummary] = v }
    suspend fun setFolderSizes(v: Boolean) = context.dataStore.edit { it[K.folderSizes] = v }
    suspend fun setFileBadges(v: Boolean) = context.dataStore.edit { it[K.fileBadges] = v }

    /** Gives [paths] the colour mark [color]; null removes the mark. */
    suspend fun setTag(paths: Collection<String>, color: Int?) = context.dataStore.edit {
        val rest = (it[K.tags] ?: emptySet()).filterNot { e -> e.substringAfter('\u0000') in paths }.toSet()
        it[K.tags] = if (color == null) rest else rest + paths.map { p -> "$color\u0000$p" }
    }

    suspend fun addCloudRoot(root: CloudRoot) = context.dataStore.edit {
        val cur = (it[K.cloudRoots] ?: emptySet()).filterNot { s -> CloudRoot.decode(s)?.uri == root.uri }.toSet()
        it[K.cloudRoots] = cur + root.encode()
    }

    suspend fun removeCloudRoot(uri: String) = context.dataStore.edit {
        it[K.cloudRoots] = (it[K.cloudRoots] ?: emptySet()).filterNot { s -> CloudRoot.decode(s)?.uri == uri }.toSet()
    }
}

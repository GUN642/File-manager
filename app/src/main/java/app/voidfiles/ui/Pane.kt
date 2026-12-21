package app.voidfiles.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.voidfiles.data.Node
import kotlinx.coroutines.Job

/** State of one file browser pane (the dual-pane layout has two of these). */
class Pane(initial: Node) {
    private var stackState by mutableStateOf(listOf(initial))

    /** The folders from the root to the one shown. Opening another folder clears the type and colour filters. */
    var stack: List<Node>
        get() = stackState
        set(value) {
            if (value.lastOrNull()?.id != stackState.lastOrNull()?.id) {
                typeFilter = null
                tagFilter = null
            }
            stackState = value
        }
    val current: Node get() = stack.last()

    /** "Only images" etc.; null shows everything. */
    var typeFilter by mutableStateOf<TypeFilter?>(null)

    /** Only items with this colour mark: the colour and the marked paths. */
    var tagFilter by mutableStateOf<Pair<Int, Set<String>>?>(null)

    var raw by mutableStateOf<List<Node>>(emptyList())
    var shown by mutableStateOf<List<Node>>(emptyList())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var selection by mutableStateOf<Set<String>>(emptySet())
    var search by mutableStateOf<SearchState?>(null)

    /** Keyboard cursor (arrow keys) and the start of a Shift range. */
    var cursor by mutableStateOf<String?>(null)
    var anchor: String? = null

    /** Search also inside documents, photos and scans (text recognition). */
    var contentSearch by mutableStateOf(false)

    /** Bumped by Ctrl+F to open the search field. */
    var searchRequest by mutableStateOf(0)

    /** Files modified after this time are marked "new" (0 = first visit, nothing marked). */
    var newSince by mutableStateOf(0L)
    var visitedId: String? = null

    var loadJob: Job? = null
    var sizeJob: Job? = null
    var searchJob: Job? = null

    /** What the pane currently lists: search results or the folder content. */
    val visible: List<Node>
        get() {
            var list = search?.results ?: shown
            typeFilter?.let { f -> list = list.filter { f.matches(it) } }
            tagFilter?.let { (_, ids) -> list = list.filter { it.id in ids } }
            return list
        }

    val selectedNodes: List<Node> get() = visible.filter { it.id in selection }

    fun searchActive(query: String) = search?.query == query
}

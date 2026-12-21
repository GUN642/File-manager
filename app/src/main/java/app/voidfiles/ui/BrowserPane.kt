package app.voidfiles.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.isActive
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.voidfiles.data.AppSettings
import app.voidfiles.data.Archives
import app.voidfiles.data.LocalNode
import app.voidfiles.data.Node
import app.voidfiles.data.SafNode
import app.voidfiles.data.Storage
import app.voidfiles.data.ViewMode
import app.voidfiles.ui.theme.VoidTheme
import app.voidfiles.ui.theme.headingStyle
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserPane(
    vm: MainViewModel,
    pane: Pane,
    settings: AppSettings,
    active: Boolean,
    compact: Boolean,
    launcher: Launcher,
    onActivate: () -> Unit,
    onMenu: (() -> Unit)?,
    onDialog: (Dlg) -> Unit,
    modifier: Modifier = Modifier,
    /** The other window in the swipeable portrait layout – enables the arrow buttons. */
    transferTarget: Pane? = null,
    targetLabel: String = "",
) {
    val c = VoidTheme.colors
    var dropHover by remember { mutableStateOf(false) }
    Column(
        modifier
            .background(c.background)
            .border(2.dp, if (dropHover) c.accent else Color.Transparent)
            .fileDrop(vm, { pane.current.takeIf { pane.search == null } }) { dropHover = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onActivate()
                }
            },
    ) {
        if (pane.selection.isNotEmpty()) {
            SelectionHeader(vm, pane, settings, launcher, compact, onDialog, transferTarget, targetLabel)
        } else {
            PaneHeader(vm, pane, settings, active, compact, launcher, onMenu, onDialog)
        }
        Box(Modifier.fillMaxWidth().height(6.dp)) {
            if (pane.loading || pane.search?.running == true) DotLoader(Modifier.fillMaxSize())
        }
        // Show the pull-to-refresh spinner only until the reload has finished.
        var refreshing by remember { mutableStateOf(false) }
        val busy = pane.loading || pane.search?.running == true
        LaunchedEffect(refreshing, busy) {
            if (refreshing && !busy) {
                delay(300)
                refreshing = false
            }
        }
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                refreshing = true
                vm.reload(pane)
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            PaneContent(vm, pane, settings, compact, launcher, onDialog)
        }
    }
}

@Composable
private fun PaneHeader(
    vm: MainViewModel,
    pane: Pane,
    settings: AppSettings,
    active: Boolean,
    compact: Boolean,
    launcher: Launcher,
    onMenu: (() -> Unit)?,
    onDialog: (Dlg) -> Unit,
) {
    val c = VoidTheme.colors
    val searchKind = pane.search?.kind
    var searchOpen by remember(pane.current.id, searchKind) { mutableStateOf(searchKind == ListKind.SEARCH) }
    var query by remember(pane.current.id, searchKind) {
        mutableStateOf(if (searchKind == ListKind.SEARCH) pane.search?.query.orEmpty() else "")
    }
    var menu by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    var focusSearch by remember { mutableStateOf(false) }
    LaunchedEffect(pane.searchRequest) {
        if (pane.searchRequest > 0) {
            searchOpen = true
            focusSearch = true
        }
    }
    DisposableEffect(searchOpen) {
        onDispose { vm.textFocus = false }
    }

    Column(Modifier.fillMaxWidth().padding(top = if (compact) 4.dp else 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onMenu != null) {
                IconButton(onClick = onMenu) { Icon(Icons.Outlined.Menu, "Menü", tint = c.text) }
            }
            if (compact) {
                Box(
                    Modifier.padding(start = 12.dp).size(8.dp).clip(CircleShape)
                        .background(if (active) c.accent else c.divider),
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = {
                searchOpen = !searchOpen
                if (!searchOpen) {
                    query = ""; vm.search(pane, "")
                }
            }) { Icon(if (searchOpen) Icons.Outlined.Close else Icons.Outlined.Search, "Suchen", tint = c.text) }
            IconButton(onClick = { onDialog(Dlg.Sort(pane)) }) { Icon(Icons.Outlined.Tune, "Ansicht", tint = c.text) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Mehr", tint = c.text) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = c.surfaceHigh) {
                    MenuItem("Neuer Ordner", Icons.Outlined.CreateNewFolder) { menu = false; onDialog(Dlg.NewFolder(pane)) }
                    MenuItem("Neue Datei", Icons.Outlined.NoteAdd) { menu = false; onDialog(Dlg.NewFile(pane)) }
                    val cur = pane.current
                    if (cur is LocalNode) {
                        val marked = cur.file.absolutePath in settings.quickAccess
                        MenuItem(if (marked) "Aus Schnellzugriff entfernen" else "Zum Schnellzugriff",
                            if (marked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder) {
                            menu = false; vm.toggleQuickAccess(cur)
                        }
                    }
                    if (cur is LocalNode) {
                        MenuItem("Verknüpfung auf Startbildschirm", Icons.Outlined.AddToHomeScreen) {
                            menu = false; launcher.pinFolderShortcut(cur.file)
                        }
                    }
                    if (vm.wideLayout) {
                        MenuItem(if (settings.dualPaneLandscape) "Eine Spalte" else "Zwei Spalten", Icons.Outlined.VerticalSplit) {
                            menu = false; vm.update { setDualPane(!settings.dualPaneLandscape) }
                        }
                    }
                    MenuItem("Eigenschaften", Icons.Outlined.Info) { menu = false; vm.showProperties(pane.current) }
                    MenuItem("Aktualisieren", Icons.Outlined.Refresh) { menu = false; vm.reload(pane) }
                }
            }
        }

        val title = when {
            pane.search?.kind == ListKind.RECENT -> "Zuletzt"
            pane.search?.kind == ListKind.TAG -> "Markiert"
            pane.search != null -> "Suche"
            pane.stack.size == 1 && pane.current is LocalNode &&
                (pane.current as LocalNode).file.absolutePath == Storage.primaryRoot.absolutePath -> "Intern"
            else -> app.voidfiles.data.Names.display(pane.current.name)
        }
        Text(
            title.uppercase(),
            style = headingStyle(if (compact) 26 else 40),
            color = c.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Breadcrumbs(vm, pane)

        if (searchOpen) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("In ${pane.current.name} suchen …") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.search(pane, query) }),
                shape = RoundedCornerShape(50),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.accent, unfocusedBorderColor = c.divider, cursorColor = c.accent,
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                    .focusRequester(focus)
                    .onFocusChanged { vm.textFocus = it.isFocused }
                    .onPreviewKeyEvent { e ->
                        // Escape closes the search field again.
                        if (e.key == Key.Escape && e.type == KeyEventType.KeyDown) {
                            searchOpen = false; query = ""; vm.search(pane, ""); true
                        } else false
                    },
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Pill("Auch im Inhalt", pane.contentSearch, onClick = {
                    pane.contentSearch = !pane.contentSearch
                    if (query.isNotBlank()) vm.search(pane, query)
                })
                Spacer(Modifier.width(10.dp))
                Label(if (pane.contentSearch) "PDFs, Dokumente, Texte, Fotos & Scans" else "Nur Dateinamen")
            }
            LaunchedEffect(focusSearch) {
                if (focusSearch) {
                    runCatching { focus.requestFocus() }
                    focusSearch = false
                }
            }
        }

        val items = pane.visible
        val dirs = items.count { it.isDirectory }
        val info = when {
            pane.search?.kind == ListKind.RECENT -> "${items.size} zuletzt geänderte Dateien · neueste zuerst"
            pane.search?.kind == ListKind.TAG -> "${items.size} mit Markierung ${pane.search?.query}"
            pane.search != null && (pane.search?.scanned ?: 0) > 0 ->
                "${items.size} Treffer für \"${pane.search?.query}\" · ${pane.search?.scanned} Dateien gelesen"
            pane.search != null -> "${items.size} Treffer für \"${pane.search?.query}\""
            else -> "$dirs Ordner · ${items.size - dirs} Dateien"
        }
        Label(info, Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 4.dp))
        FilterChips(vm, pane, settings)
    }
}

/** Quick filters: only images, videos … and the colour marks used anywhere. */
@Composable
private fun FilterChips(vm: MainViewModel, pane: Pane, settings: AppSettings) {
    val c = VoidTheme.colors
    val usedColors = remember(settings.tags) { settings.tags.values.toSortedSet().toList() }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TypeFilter.entries.forEach { f ->
            Pill(f.label, pane.typeFilter == f, onClick = { pane.typeFilter = if (pane.typeFilter == f) null else f })
        }
        if (pane.search?.kind != ListKind.TAG) {
            usedColors.forEach { color ->
                val on = pane.tagFilter?.first == color
                Box(
                    Modifier.size(30.dp).clip(CircleShape)
                        .border(2.dp, if (on) c.text else Color.Transparent, CircleShape)
                        .clickable { vm.toggleTagFilter(pane, color) }
                        .padding(7.dp).clip(CircleShape).background(Tags.color(color) ?: c.divider),
                )
            }
        }
    }
}

@Composable
private fun Breadcrumbs(vm: MainViewModel, pane: Pane) {
    val c = VoidTheme.colors
    val scroll = rememberScrollState()
    LaunchedEffect(pane.stack) { scroll.scrollTo(scroll.maxValue) }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 14.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        pane.stack.forEachIndexed { i, node ->
            val label = if (i == 0 && node is LocalNode && node.file.absolutePath == Storage.primaryRoot.absolutePath) "Intern" else app.voidfiles.data.Names.display(node.name)
            val last = i == pane.stack.lastIndex
            var hover by remember(node.id) { mutableStateOf(false) }
            Text(
                label.uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (last) FontWeight.Bold else FontWeight.Normal),
                color = if (hover) c.onAccent else if (last) c.accent else c.accent.copy(alpha = 0.72f),
                modifier = Modifier.clip(RoundedCornerShape(6.dp))
                    .background(if (hover) c.accent else Color.Transparent)
                    .fileDrop(vm, { node }) { hover = it }
                    .clickable { vm.navigateToCrumb(pane, i) }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
            if (!last) Text("/", style = MaterialTheme.typography.labelMedium, color = c.accent.copy(alpha = 0.4f))
        }
    }
}

@Composable
private fun SelectionHeader(
    vm: MainViewModel,
    pane: Pane,
    settings: AppSettings,
    launcher: Launcher,
    compact: Boolean,
    onDialog: (Dlg) -> Unit,
    transferTarget: Pane? = null,
    targetLabel: String = "",
) {
    val c = VoidTheme.colors
    val selected = pane.selectedNodes
    val single = selected.singleOrNull()
    var more by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = if (compact) 4.dp else 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.clearSelection(pane) }) { Icon(Icons.Outlined.Close, "Auswahl aufheben", tint = c.text) }
            Text(
                "${selected.size}",
                style = headingStyle(if (compact) 26 else 34),
                color = c.accent,
                modifier = Modifier.padding(start = 4.dp),
            )
            Label(" ausgewählt", Modifier.padding(start = 6.dp, top = 6.dp))
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { vm.selectAll(pane) }) { Icon(Icons.Outlined.SelectAll, "Alle auswählen", tint = c.text) }
            Box {
                IconButton(onClick = { more = true }) { Icon(Icons.Outlined.MoreVert, "Mehr", tint = c.text) }
                DropdownMenu(expanded = more, onDismissRequest = { more = false }, containerColor = c.surfaceHigh) {
                    if (single != null) {
                        MenuItem("Eigenschaften", Icons.Outlined.Info) { more = false; vm.showProperties(single) }
                        if (!single.isDirectory) {
                            MenuItem("Öffnen mit …", Icons.Outlined.OpenInNew) { more = false; launcher.open(single, chooser = true) }
                        }
                        if (Archives.isArchive(single.name)) {
                            MenuItem("Entpacken …", Icons.Outlined.Unarchive) { more = false; onDialog(Dlg.ArchiveAction(single)) }
                        }
                        if (single.isDirectory && single is LocalNode) {
                            MenuItem(if (vm.isQuickAccess(single)) "Aus Schnellzugriff entfernen" else "Zum Schnellzugriff",
                                Icons.Outlined.BookmarkBorder) { more = false; vm.toggleQuickAccess(single); vm.clearSelection(pane) }
                            MenuItem("Verknüpfung auf Startbildschirm", Icons.Outlined.AddToHomeScreen) {
                                more = false; launcher.pinFolderShortcut(single.file); vm.clearSelection(pane)
                            }
                        }
                    }
                    if (selected.any { !it.isDirectory }) {
                        MenuItem("In Tresor verschieben", Icons.Outlined.Lock) { more = false; onDialog(Dlg.MoveToVault(pane, selected)) }
                    }
                    val favFiles = selected.filter { it is LocalNode && !it.isDirectory }
                    if (favFiles.isNotEmpty()) {
                        val allFav = favFiles.all { it.id in settings.favorites }
                        MenuItem(if (allFav) "Aus Favoriten entfernen" else "Zu Favoriten", if (allFav) Icons.Rounded.Star else Icons.Outlined.StarBorder) {
                            more = false; vm.toggleFavorite(favFiles); vm.clearSelection(pane)
                        }
                    }
                    val images = selected.filter { app.voidfiles.data.ImageTools.isImage(it) }
                    if (images.isNotEmpty()) {
                        MenuItem("Bild umwandeln / verkleinern", Icons.Outlined.Transform) {
                            more = false; onDialog(Dlg.ImageConvert(pane, images))
                        }
                        MenuItem("Ohne Standort teilen", Icons.Outlined.Share) {
                            more = false; vm.shareWithoutLocation(pane, images)
                        }
                        MenuItem("Standortdaten entfernen", Icons.Outlined.LocationOff) {
                            more = false; onDialog(Dlg.StripLocation(pane, images))
                        }
                    }
                    if (selected.any { it is LocalNode }) {
                        MenuItem("Markieren …", Icons.Outlined.Palette) { more = false; onDialog(Dlg.Tag(pane, selected)) }
                    }
                    MenuItem("An Proton Drive senden", Icons.Outlined.CloudUpload) {
                        more = false; launcher.sendToProton(selected); vm.clearSelection(pane)
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (transferTarget != null) {
                // Arrows straight into the other window – like the centre strip in landscape.
                val arrow = if (targetLabel == "1") Icons.AutoMirrored.Outlined.ArrowBack else Icons.AutoMirrored.Outlined.ArrowForward
                ActionButton("Kopie → $targetLabel", arrow, highlight = true) {
                    vm.transfer(pane, transferTarget, move = false)
                }
                ActionButton("Versch. → $targetLabel", Icons.Outlined.DriveFileMove, highlight = true) {
                    vm.transfer(pane, transferTarget, move = true)
                }
            }
            ActionButton("Kopieren", Icons.Outlined.ContentCopy) { vm.copyToClipboard(pane, cut = false) }
            ActionButton("Ausschn.", Icons.Outlined.ContentCut) { vm.copyToClipboard(pane, cut = true) }
            ActionButton("Löschen", Icons.Outlined.Delete) { onDialog(Dlg.Delete(pane, selected)) }
            ActionButton("Umbenennen", Icons.Outlined.DriveFileRenameOutline) {
                if (single != null) onDialog(Dlg.Rename(pane, single)) else onDialog(Dlg.BatchRename(pane, selected))
            }
            ActionButton("Teilen", Icons.Outlined.Share) { launcher.share(selected) }
            ActionButton("ZIP", Icons.Outlined.FolderZip) { onDialog(Dlg.Compress(pane, selected)) }
            ActionButton("Proton", Icons.Outlined.CloudUpload) { launcher.sendToProton(selected); vm.clearSelection(pane) }
        }
        // In the grid there is no room under the item, so the short info sits here.
        if (settings.viewMode == ViewMode.GRID && settings.fileSummary && single != null && !single.isDirectory) {
            SummaryCard(vm, single, compact, indent = false)
        }
    }
}

@Composable
private fun ActionButton(label: String, icon: ImageVector, highlight: Boolean = false, onClick: () -> Unit) {
    val c = VoidTheme.colors
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(if (highlight) c.accent else c.surfaceHigh),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = if (highlight) c.onAccent else c.text, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.height(4.dp))
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = c.textMuted)
    }
}

@Composable
fun MenuItem(text: String, icon: ImageVector, shortcut: String? = null, onClick: () -> Unit) {
    val c = VoidTheme.colors
    DropdownMenuItem(
        text = { Text(text, color = c.text) },
        leadingIcon = { Icon(icon, null, tint = c.textMuted) },
        trailingIcon = shortcut?.let { { Text(it, style = MaterialTheme.typography.labelSmall, color = c.textMuted) } },
        onClick = onClick,
    )
}

@Composable
private fun PaneContent(vm: MainViewModel, pane: Pane, settings: AppSettings, compact: Boolean, launcher: Launcher, onDialog: (Dlg) -> Unit) {
    // Right-click menu of the mouse (Samsung DeX): position inside the list, null node = empty space.
    var context by remember { mutableStateOf<Pair<Node?, Offset>?>(null) }
    Box(Modifier.fillMaxSize()) {
        PaneList(vm, pane, settings, compact, launcher, onDialog) { node, pos -> context = node to pos }
        context?.let { (node, pos) ->
            Box(Modifier.offset { IntOffset(pos.x.toInt(), pos.y.toInt()) }.size(1.dp)) {
                ContextMenu(vm, pane, node, launcher, onDialog, onDismiss = { context = null })
            }
        }
    }
    LaunchedEffect(pane.current.id) { context = null }
}

@Composable
private fun PaneList(
    vm: MainViewModel,
    pane: Pane,
    settings: AppSettings,
    compact: Boolean,
    launcher: Launcher,
    onDialog: (Dlg) -> Unit,
    onContextMenu: (Node?, Offset) -> Unit,
) {
    val swipeLeft: (Node) -> Unit = { node -> if (!vm.quickDelete(pane, node)) onDialog(Dlg.Delete(pane, listOf(node))) }
    val swipeRight: (Node) -> Unit = { node -> vm.toggleSelect(pane, node) }
    val items = pane.visible
    val bottomPad = PaddingValues(bottom = 120.dp)
    // Swiping rows sideways would fight with drag-to-select, so it pauses while a selection is active.
    val swipe = settings.swipeGestures && pane.selection.isEmpty()
    val listKey = pane.current.id + ":" + pane.search?.kind
    val favorites = remember(settings.favorites) { settings.favorites.toHashSet() }
    // Only after a first visit, and not in search results, so the dots really mean "new since last time".
    val markNew = settings.newDots && pane.newSince > 0 && pane.search == null
    // Short info appears under the file when exactly one file is selected.
    val infoFor = pane.selection.singleOrNull()
        ?.takeIf { id -> settings.fileSummary && items.firstOrNull { it.id == id }?.isDirectory == false }
    when {
        pane.error != null && pane.search == null -> EmptyState("Kein Zugriff", pane.error ?: "")
        items.isEmpty() && !pane.loading && pane.search?.running != true ->
            when (pane.search?.kind) {
                ListKind.RECENT -> EmptyState("Leer", "Keine kürzlich geänderten Dateien gefunden")
                ListKind.SEARCH -> EmptyState("Nichts gefunden", "")
                ListKind.TAG -> EmptyState("Leer", "Nichts mit dieser Markierung gefunden")
                null -> if (pane.typeFilter != null || pane.tagFilter != null) {
                    EmptyState("Nichts gefunden", "Keine passenden Dateien in diesem Ordner")
                } else EmptyState("Leer", "Dieser Ordner ist leer")
            }
        settings.viewMode == ViewMode.GRID -> {
            val gridState = remember(listKey) { LazyGridState() }
            val gridKeyAt: (Offset) -> Any? = { pos ->
                gridState.layoutInfo.visibleItemsInfo.firstOrNull {
                    pos.x.toInt() in it.offset.x until it.offset.x + it.size.width &&
                        pos.y.toInt() in it.offset.y until it.offset.y + it.size.height
                }?.key
            }
            LaunchedEffect(pane.cursor) {
                val idx = items.indexOfFirst { it.id == pane.cursor }
                if (idx >= 0 && gridState.layoutInfo.visibleItemsInfo.none { it.key == pane.cursor }) gridState.scrollToItem(idx)
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(if (compact) 88.dp else 104.dp),
                state = gridState,
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 120.dp),
                modifier = Modifier.fillMaxSize()
                    .mouseFiles(vm, pane, settings.mouseDesktop, launcher, gridKeyAt, onContextMenu)
                    .dragToSelect(
                        pane = pane,
                        keyAt = gridKeyAt,
                        scrollBy = { gridState.scrollBy(it) },
                    ),
            ) {
                items(items, key = { it.id }) { node ->
                    GridItem(
                        node, node.id in pane.selection, settings.thumbnails, onClick = { vm.openNode(pane, node) },
                        dropVm = if (node.isDirectory) vm else null,
                        tag = settings.tags[node.id],
                        folderSize = if (node.isDirectory) vm.folderSizes[node.id] else null,
                    )
                }
            }
        }
        else -> {
            val listState = remember(listKey) { LazyListState() }
            val listKeyAt: (Offset) -> Any? = { pos ->
                listState.layoutInfo.visibleItemsInfo.firstOrNull { pos.y.toInt() in it.offset until it.offset + it.size }?.key
            }
            LaunchedEffect(pane.cursor) {
                val cur = pane.cursor ?: return@LaunchedEffect
                if (listState.layoutInfo.visibleItemsInfo.any { it.key == cur }) return@LaunchedEffect
                // The "recent" list has day headers, so look the position up among all list keys.
                val idx = if (pane.search?.kind == ListKind.RECENT) {
                    var i = 0
                    var found = -1
                    for ((_, files) in items.groupBy { dayLabel(it.lastModified) }) {
                        i++
                        val pos = files.indexOfFirst { it.id == cur }
                        if (pos >= 0) { found = i + pos; break }
                        i += files.size
                    }
                    found
                } else items.indexOfFirst { it.id == cur }
                if (idx >= 0) listState.scrollToItem(idx)
            }
            LazyColumn(
                Modifier.fillMaxSize()
                    .mouseFiles(vm, pane, settings.mouseDesktop, launcher, listKeyAt, onContextMenu)
                    .dragToSelect(
                        pane = pane,
                        keyAt = listKeyAt,
                        scrollBy = { listState.scrollBy(it) },
                    ),
                state = listState,
                contentPadding = bottomPad,
            ) {
                if (pane.search?.kind == ListKind.RECENT) {
                    items.groupBy { dayLabel(it.lastModified) }.forEach { (day, files) ->
                        item(key = "day:$day") {
                            Label(day, Modifier.padding(start = if (compact) 12.dp else 20.dp, top = 14.dp, bottom = 4.dp), color = VoidTheme.colors.accent)
                        }
                        items(files, key = { it.id }) { node ->
                            Column {
                                SwipeRow(swipe, { swipeLeft(node) }, { swipeRight(node) }) {
                                    FileRow(
                                        node, node.id in pane.selection, settings.thumbnails, compact,
                                        subtitle = "${formatSize(node.size)}  ·  ${timeOf(node.lastModified)}  ·  ${parentHint(node)}",
                                        onClick = { vm.openNode(pane, node) },
                                        favorite = node.id in favorites,
                                        dropVm = if (node.isDirectory) vm else null,
                                    tag = settings.tags[node.id],
                                    folderSize = if (node.isDirectory) vm.folderSizes[node.id] else null,
                                    )
                                }
                                if (infoFor == node.id) SummaryCard(vm, node, compact)
                            }
                        }
                    }
                } else {
                    items(items, key = { it.id }) { node ->
                        Column {
                            SwipeRow(swipe, { swipeLeft(node) }, { swipeRight(node) }) {
                                FileRow(
                                    node, node.id in pane.selection, settings.thumbnails, compact,
                                    subtitle = if (pane.search != null) pane.search?.snippets?.get(node.id) ?: parentHint(node) else null,
                                    onClick = { vm.openNode(pane, node) },
                                    favorite = node.id in favorites,
                                    isNew = markNew && node.lastModified > pane.newSince,
                                    dropVm = if (node.isDirectory) vm else null,
                                    tag = settings.tags[node.id],
                                    folderSize = if (node.isDirectory) vm.folderSizes[node.id] else null,
                                )
                            }
                            if (infoFor == node.id) SummaryCard(vm, node, compact)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Long-press a file, then drag up or down: everything between the first and the current file gets
 * selected (like in a gallery). Near the top or bottom edge the list scrolls on its own.
 */
@Composable
private fun Modifier.dragToSelect(
    pane: Pane,
    keyAt: (Offset) -> Any?,
    scrollBy: suspend (Float) -> Unit,
): Modifier {
    val haptic = LocalHapticFeedback.current
    val currentPane by rememberUpdatedState(pane)
    val currentKeyAt by rememberUpdatedState(keyAt)
    var anchor by remember { mutableStateOf<Int?>(null) }
    var base by remember { mutableStateOf<Set<String>>(emptySet()) }
    var lastPos by remember { mutableStateOf(Offset.Zero) }
    var autoScroll by remember { mutableFloatStateOf(0f) }

    fun update(pos: Offset) {
        val a = anchor ?: return
        val ids = currentPane.visible.map { it.id }
        val key = currentKeyAt(pos) as? String ?: return
        val idx = ids.indexOf(key)
        if (idx < 0 || a >= ids.size) return
        val range = if (idx >= a) ids.subList(a, idx + 1) else ids.subList(idx, a + 1)
        currentPane.selection = base + range
    }

    LaunchedEffect(autoScroll) {
        if (autoScroll == 0f) return@LaunchedEffect
        while (isActive) {
            scrollBy(autoScroll)
            update(lastPos)
            delay(16)
        }
    }

    return this.pointerInput(pane) {
        val edge = 72.dp.toPx()
        val speed = 14.dp.toPx()
        detectDragGesturesAfterLongPress(
            onDragStart = start@{ pos ->
                val key = currentKeyAt(pos) as? String ?: return@start
                val idx = currentPane.visible.indexOfFirst { it.id == key }
                if (idx < 0) return@start
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                anchor = idx
                base = currentPane.selection
                lastPos = pos
                currentPane.selection = base + key
            },
            onDrag = { change, _ ->
                if (anchor == null) return@detectDragGesturesAfterLongPress
                change.consume()
                lastPos = change.position
                update(change.position)
                autoScroll = when {
                    change.position.y > size.height - edge -> speed
                    change.position.y < edge -> -speed
                    else -> 0f
                }
            },
            onDragEnd = {
                anchor = null
                autoScroll = 0f
            },
            onDragCancel = {
                anchor = null
                autoScroll = 0f
            },
        )
    }
}

/** Swipe left = delete, swipe right = select. The row snaps back after the action. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeRow(enabled: Boolean, onSwipeLeft: () -> Unit, onSwipeRight: () -> Unit, content: @Composable () -> Unit) {
    if (!enabled) {
        content(); return
    }
    val c = VoidTheme.colors
    val left by rememberUpdatedState(onSwipeLeft)
    val right by rememberUpdatedState(onSwipeRight)
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> left()
                SwipeToDismissBoxValue.StartToEnd -> right()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false
        },
    )
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            val direction = state.dismissDirection
            val isDelete = direction == SwipeToDismissBoxValue.EndToStart
            Row(
                Modifier.fillMaxSize()
                    .background(if (direction == SwipeToDismissBoxValue.Settled) Color.Transparent else if (isDelete) c.accent else c.surfaceHigh)
                    .padding(horizontal = 24.dp),
                horizontalArrangement = if (isDelete) Arrangement.End else Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (direction != SwipeToDismissBoxValue.Settled) {
                    Icon(
                        if (isDelete) Icons.Outlined.Delete else Icons.Rounded.Check, null,
                        tint = if (isDelete) c.onAccent else c.text,
                    )
                    Spacer(Modifier.width(8.dp))
                    Label(if (isDelete) "Löschen" else "Auswählen", color = if (isDelete) c.onAccent else c.text)
                }
            }
        },
    ) {
        Box(Modifier.fillMaxWidth().background(c.background)) { content() }
    }
}

private fun dayLabel(ms: Long): String {
    val day = 24 * 60 * 60 * 1000L
    val cal = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }
    val today = cal.timeInMillis
    return when {
        ms >= today -> "Heute"
        ms >= today - day -> "Gestern"
        ms >= today - 6 * day -> java.text.SimpleDateFormat("EEEE", java.util.Locale.GERMAN).format(java.util.Date(ms))
        else -> java.text.SimpleDateFormat("d. MMMM yyyy", java.util.Locale.GERMAN).format(java.util.Date(ms))
    }
}

private fun timeOf(ms: Long): String = java.text.SimpleDateFormat("HH:mm", java.util.Locale.GERMAN).format(java.util.Date(ms))

private fun parentHint(node: Node): String = when (node) {
    is LocalNode -> node.file.parentFile?.absolutePath?.removePrefix(Storage.primaryRoot.absolutePath)?.ifEmpty { "/" } ?: ""
    is SafNode -> android.net.Uri.decode(node.documentId).substringBeforeLast('/')
}

@Composable
private fun EmptyState(title: String, text: String) {
    val c = VoidTheme.colors
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (VoidTheme.dotGrid) DotGrid(Modifier.fillMaxSize())
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Text(title.uppercase(), style = headingStyle(34), color = c.textMuted)
            if (text.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(text, color = c.textMuted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(
    node: Node,
    selected: Boolean,
    thumbnails: Boolean,
    compact: Boolean,
    subtitle: String?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    favorite: Boolean = false,
    isNew: Boolean = false,
    /** Set for folders: files can be dropped onto the row. */
    dropVm: MainViewModel? = null,
    tag: Int? = null,
    folderSize: Pair<Long, Int>? = null,
) {
    val c = VoidTheme.colors
    var dropHover by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (dropVm != null) Modifier.fileDrop(dropVm, { node }) { dropHover = it } else Modifier)
            .background(if (dropHover) c.accent.copy(alpha = 0.35f) else if (selected) c.selection else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = if (compact) 12.dp else 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            NodeIcon(node, if (compact) 38.dp else 44.dp, thumbnails)
            if (selected) {
                Box(
                    Modifier.align(Alignment.BottomEnd).size(18.dp).clip(CircleShape).background(c.accent),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Check, null, tint = c.onAccent, modifier = Modifier.size(12.dp)) }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isNew) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(c.accent))
                    Spacer(Modifier.width(7.dp))
                }
                Text(
                    app.voidfiles.data.Names.display(node.name),
                    color = c.text,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (node.isDirectory) FontWeight.Medium else FontWeight.Normal),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (favorite) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.Star, "Favorit", tint = c.accent, modifier = Modifier.size(15.dp))
                }
                TagDot(tag)
            }
            val meta = subtitle ?: when {
                node.isDirectory && folderSize != null ->
                    "${formatSize(folderSize.first)}  ·  ${folderSize.second} ${if (folderSize.second == 1) "Datei" else "Dateien"}  ·  ${formatDate(node.lastModified)}"
                node.isDirectory -> formatDate(node.lastModified)
                else -> "${formatSize(node.size)}  ·  ${formatDate(node.lastModified)}"
            }
            Text(meta, style = MaterialTheme.typography.labelSmall, color = c.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridItem(
    node: Node,
    selected: Boolean,
    thumbnails: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    dropVm: MainViewModel? = null,
    tag: Int? = null,
    folderSize: Pair<Long, Int>? = null,
) {
    val c = VoidTheme.colors
    var dropHover by remember { mutableStateOf(false) }
    Column(
        Modifier
            .padding(4.dp)
            .clip(RoundedCornerShape(18.dp))
            .then(if (dropVm != null) Modifier.fileDrop(dropVm, { node }) { dropHover = it } else Modifier)
            .background(if (dropHover) c.accent.copy(alpha = 0.35f) else if (selected) c.selection else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            NodeIcon(node, 64.dp, thumbnails)
            Tags.color(tag)?.let { color ->
                Box(Modifier.align(Alignment.TopStart).size(14.dp).clip(CircleShape).background(color))
            }
            if (selected) {
                Box(
                    Modifier.align(Alignment.TopEnd).size(20.dp).clip(CircleShape).background(c.accent),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Check, null, tint = c.onAccent, modifier = Modifier.size(13.dp)) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            app.voidfiles.data.Names.display(node.name), color = c.text, style = MaterialTheme.typography.bodyMedium, maxLines = 2,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
        Text(
            if (node.isDirectory) folderSize?.let { formatSize(it.first) } ?: "Ordner" else formatSize(node.size),
            style = MaterialTheme.typography.labelSmall, color = c.textMuted, maxLines = 1,
        )
    }
}

/** "What is in this file?" – keywords, title and facts, computed on the device. */
@Composable
private fun SummaryCard(vm: MainViewModel, node: Node, compact: Boolean, indent: Boolean = true) {
    val c = VoidTheme.colors
    var summary by remember(node.id) { mutableStateOf<app.voidfiles.data.FileSummary?>(null) }
    var loading by remember(node.id) { mutableStateOf(true) }
    LaunchedEffect(node.id, node.lastModified) {
        loading = true
        summary = vm.summaryOf(node)
        loading = false
    }
    val s = summary
    if (!loading && s == null) return
    val start = when {
        !indent -> 16.dp
        compact -> 64.dp
        else -> 78.dp
    }
    Column(
        Modifier.fillMaxWidth().padding(start = start, end = 16.dp, top = 2.dp, bottom = 10.dp)
            .clip(RoundedCornerShape(16.dp)).background(c.surfaceHigh).padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Label("Kurzinfo", color = c.accent)
        if (s == null) {
            Spacer(Modifier.height(6.dp))
            DotLoader(Modifier.fillMaxWidth().height(6.dp))
        }
        s?.title?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, color = c.text, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (s != null && s.keywords.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(s.keywords.joinToString("  ·  "), color = c.text, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        s?.facts?.forEach {
            Text(it, color = c.textMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

package app.voidfiles.ui

import android.app.Activity
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.SyncAlt
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.voidfiles.data.AppSettings
import androidx.fragment.app.FragmentActivity
import app.voidfiles.data.Archives
import app.voidfiles.ui.theme.VoidTheme
import kotlinx.coroutines.launch

@Composable
fun MainScreen(vm: MainViewModel, settings: AppSettings) {
    val context = LocalContext.current
    val launcher = remember { Launcher(context.applicationContext) }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    // Opening the menu always shows the current list of drives.
    LaunchedEffect(drawer.isOpen) { if (drawer.isOpen) vm.refreshVolumes() }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var dlg by remember { mutableStateOf<Dlg?>(null) }
    var protonHint by remember { mutableStateOf(false) }
    var crashReport by remember { mutableStateOf(app.voidfiles.CrashReporter.pending(context)) }
    val c = VoidTheme.colors

    val config = LocalConfiguration.current
    // Landscape on the phone, or a wide window (Samsung DeX, tablet, foldable).
    val landscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenWidthDp >= 840
    val dual = landscape && settings.dualPaneLandscape
    SideEffect {
        vm.dualVisible = dual
        vm.wideLayout = landscape
    }

    // Keyboard shortcuts (Samsung DeX, keyboard covers).
    val handledKeys = remember { HashSet<Int>() }
    DisposableEffect(vm) {
        vm.keyHandler = handler@{ e ->
            if (e.action == KeyEvent.ACTION_UP) return@handler handledKeys.remove(e.keyCode)
            if (e.action != KeyEvent.ACTION_DOWN) return@handler false
            // Quick look: Space or Esc closes the preview again.
            if (vm.screen == Screen.VIEWER && !vm.textFocus &&
                (e.keyCode == KeyEvent.KEYCODE_SPACE || e.keyCode == KeyEvent.KEYCODE_ESCAPE)
            ) {
                vm.closeViewer()
                handledKeys += e.keyCode
                return@handler true
            }
            if (vm.screen != Screen.FILES || vm.textFocus || dlg != null || drawer.isOpen) return@handler false
            val handled = handleShortcut(vm, e, vm.dualVisible) { dlg = it }
            if (handled) handledKeys += e.keyCode
            handled
        }
        onDispose { vm.keyHandler = null }
    }

    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.addCloudRoot(uri)
    }

    LaunchedEffect(Unit) {
        vm.uiEvents.collect { e ->
            when (e) {
                is UiEvent.Message -> {
                    snackbar.currentSnackbarData?.dismiss()
                    launch {
                        val undo = e.undo
                        val result = snackbar.showSnackbar(
                            e.text,
                            actionLabel = undo?.label?.uppercase(),
                            duration = if (undo != null) SnackbarDuration.Long else SnackbarDuration.Short,
                        )
                        if (result == SnackbarResult.ActionPerformed) undo?.run?.invoke()
                    }
                }
                is UiEvent.Open -> if (Archives.isArchive(e.node.name)) dlg = Dlg.ArchiveAction(e.node) else launcher.open(e.node)
                is UiEvent.Install -> launcher.installApk(e.apk)
                is UiEvent.Share -> launcher.share(e.nodes)
            }
        }
    }

    BackHandler {
        when {
            drawer.isOpen -> scope.launch { drawer.close() }
            !vm.back() -> (context as? Activity)?.moveTaskToBack(true)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = vm.screen == Screen.FILES,
        drawerContent = {
            Drawer(
                vm = vm,
                settings = settings,
                launcher = launcher,
                close = { scope.launch { drawer.close() } },
                onAddCloud = { protonHint = true },
                onOpenVault = {
                    val activity = context as? FragmentActivity
                    if (activity == null) vm.message("Tresor nicht verfügbar")
                    else authenticate(activity, "Tresor entsperren", onError = { vm.message(it) }) { vm.unlockVault() }
                },
            )
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            Scaffold(containerColor = c.background) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    when (vm.screen) {
                        Screen.SETTINGS -> SettingsScreen(vm, settings) { vm.screen = Screen.FILES }
                        Screen.TRASH -> TrashScreen(vm) { vm.screen = Screen.FILES }
                        Screen.ARCHIVE -> ArchiveScreen(vm)
                        Screen.ANALYSIS -> AnalysisScreen(vm)
                        Screen.VAULT -> VaultScreen(vm)
                        Screen.VIEWER -> Unit
                        Screen.FILES -> FilesLayout(
                            vm = vm,
                            settings = settings,
                            dual = dual,
                            launcher = launcher,
                            onMenu = { scope.launch { drawer.open() } },
                            onDialog = { dlg = it },
                        )
                    }
                }
            }
            if (vm.screen == Screen.VIEWER) ViewerScreen(vm, launcher)
            // Nothing-style glyph burst after a finished operation.
            GlyphFlash(vm.glyphTick, Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp).size(220.dp))
            // Messages appear at the top so they never cover the paste bar or buttons at the bottom.
            SnackbarHost(
                snackbar,
                Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp, start = 16.dp, end = 16.dp),
            ) { data ->
                Snackbar(
                    data,
                    containerColor = c.text,
                    contentColor = c.background,
                    actionColor = c.accent,
                    shape = RoundedCornerShape(28.dp),
                )
            }
        }
    }

    // ---------------------------------------------------------------- dialogs
    when (val d = dlg) {
        null -> Unit
        is Dlg.NewFolder -> TextInputDialog("Neuer Ordner", "Neuer Ordner", "Erstellen", { dlg = null }) {
            dlg = null; vm.createFolder(d.pane, it)
        }
        is Dlg.NewFile -> TextInputDialog("Neue Datei", "Neue Datei.txt", "Erstellen", { dlg = null }, selectBaseName = true) {
            dlg = null; vm.createFile(d.pane, it)
        }
        is Dlg.Rename -> TextInputDialog("Umbenennen", d.node.name, "Umbenennen", { dlg = null }, selectBaseName = !d.node.isDirectory) {
            dlg = null; vm.rename(d.pane, d.node, it)
        }
        is Dlg.Delete -> DeleteDialog(d.nodes, settings.useTrash, { dlg = null }) { permanent ->
            dlg = null; vm.delete(d.pane, d.nodes, permanent)
        }
        is Dlg.Compress -> CompressDialog(d.nodes, { dlg = null }) { name, pw ->
            dlg = null; vm.compress(d.pane, d.nodes, name, pw)
        }
        is Dlg.ArchiveAction -> ArchiveDialog(
            node = d.node,
            dualPane = dual,
            onDismiss = { dlg = null },
            onExtractHere = { dlg = null; vm.extract(d.node, vm.active.current, intoFolder = false) },
            onExtractFolder = { dlg = null; vm.extract(d.node, vm.active.current, intoFolder = true) },
            onExtractOther = { dlg = null; vm.extract(d.node, vm.other.current, intoFolder = true) },
            onOpenWith = { dlg = null; launcher.open(d.node, chooser = true) },
            onBrowse = { dlg = null; vm.openArchive(d.node) },
        )
        is Dlg.ImageConvert -> ImageConvertDialog(d.nodes.size, { dlg = null }) { job ->
            dlg = null; vm.convertImages(d.pane, d.nodes, job)
        }
        is Dlg.StripLocation -> ConfirmDialog(
            "Standort entfernen",
            "GPS-Daten aus ${d.nodes.size} ${if (d.nodes.size == 1) "Bild" else "Bildern"} entfernen? Das ändert die Originale " +
                "(Bildqualität bleibt gleich). HEIC-Fotos werden dabei übersprungen.",
            "Entfernen",
            { dlg = null },
        ) {
            dlg = null; vm.stripLocation(d.pane, d.nodes)
        }
        is Dlg.BatchRename -> BatchRenameDialog(d.nodes, { rule -> vm.batchNames(d.nodes, rule) }, { dlg = null }) { rule ->
            dlg = null; vm.batchRename(d.pane, d.nodes, rule)
        }
        is Dlg.MoveToVault -> ConfirmDialog(
            "Tresor",
            "${d.nodes.size} ${if (d.nodes.size == 1) "Datei" else "Dateien"} verschlüsseln und in den Tresor verschieben? " +
                "Die Originale werden danach gelöscht. Öffnen nur mit Fingerabdruck bzw. Displaysperre.",
            "Verschieben",
            { dlg = null },
        ) {
            dlg = null; vm.moveToVault(d.pane, d.nodes)
        }
        is Dlg.Tag -> {
            val marks = d.nodes.map { settings.tags[it.id] }.distinct()
            TagDialog(d.nodes.size, marks.singleOrNull(), { dlg = null }) { color ->
                dlg = null; vm.setTag(d.pane, d.nodes, color)
            }
        }
        is Dlg.Sort -> {
            val folder = d.pane.current
            val local = folder is app.voidfiles.data.LocalNode
            var folderOnly by remember(folder.id) { mutableStateOf(vm.hasFolderSort(folder)) }
            val order = vm.sortFor(folder)
            SortDialog(
            sortBy = order.sortBy,
            ascending = order.ascending,
            foldersFirst = settings.foldersFirst,
            viewMode = settings.viewMode,
            showHidden = settings.showHidden,
            onDismiss = { dlg = null },
            onSort = { by, asc -> vm.setSort(d.pane, by, asc, folderOnly) },
            folderOnly = if (local) folderOnly else null,
            onFolderOnly = { v ->
                folderOnly = v
                // Switching applies the order currently shown to the chosen scope.
                vm.setSort(d.pane, order.sortBy, order.ascending, v)
            },
            onFoldersFirst = { v -> vm.update { setFoldersFirst(v) } },
            onViewMode = { v -> vm.update { setViewMode(v) } },
            onShowHidden = { v -> vm.update { setShowHidden(v) } },
            )
        }
    }
    vm.pendingTransfer?.let { ConflictDialog(it) { policy -> vm.resolveConflict(policy) } }
    vm.pendingRepair?.let { r ->
        val names = r.bad.joinToString("\n") { "• " + it.name.replace("\n", "⏎").replace("\r", "⏎").replace("\t", "⇥") }
        ConfirmDialog(
            "Ordnername reparieren",
            "Android lässt in diesem Ordner keine neuen Dateien zu, weil ein Ordnername auf dem Weg dorthin ein " +
                "unzulässiges Zeichen enthält (⏎ = Zeilenumbruch):\n\n$names\n\n" +
                "VOID Files kann den Namen bereinigen (z. B. Zeilenumbruch → Leerzeichen) und danach weitermachen.",
            "Reparieren",
            { vm.pendingRepair = null },
        ) { vm.repairAndRetry() }
    }
    vm.pendingPassword?.let { p ->
        PasswordDialog(p.archive.name, p.wrong, { vm.pendingPassword = null }) { pw ->
            vm.pendingPassword = null
            if (p.browse) vm.openArchive(p.archive, pw, p.browseDir) else vm.extract(p.archive, p.dest, p.intoFolder, pw)
        }
    }
    vm.properties?.let { p -> PropertiesDialog(p, { vm.properties = null }) { vm.computeChecksums(p.node) } }
    crashReport?.let { report ->
        CrashDialog(
            report = report,
            onShare = { launcher.shareText("VOID Files Fehlerbericht", report) },
            onCopy = { launcher.copyText("VOID Files Fehlerbericht", report) },
            onDismiss = {
                app.voidfiles.CrashReporter.clear(context)
                crashReport = null
            },
        )
    }
    val update = vm.availableUpdate
    if (vm.showUpdateDialog && update != null) {
        UpdateDialog(update, onDismiss = { vm.showUpdateDialog = false }) { vm.downloadUpdate(update) }
    }
    if (protonHint) {
        ConfirmDialog(
            title = "Cloud verbinden",
            text = "Im nächsten Dialog oben links das Menü (☰) öffnen und \"Proton Drive\" wählen, dann einen Ordner " +
                "freigeben.\n\nErscheint Proton Drive dort nicht, stellt deine Proton-App (noch) keinen Speicherzugriff " +
                "bereit. Dateien kannst du dann weiterhin über \"An Proton Drive senden\" hochladen.",
            confirm = "Weiter",
            onDismiss = { protonHint = false },
        ) {
            protonHint = false
            runCatching { treePicker.launch(null) }.onFailure { vm.message("Ordnerauswahl nicht verfügbar") }
        }
    }
}

@Composable
private fun FilesLayout(
    vm: MainViewModel,
    settings: AppSettings,
    dual: Boolean,
    launcher: Launcher,
    onMenu: () -> Unit,
    onDialog: (Dlg) -> Unit,
) {
    val c = VoidTheme.colors
    Box(Modifier.fillMaxSize()) {
        if (dual) {
            Row(Modifier.fillMaxSize()) {
                BrowserPane(
                    vm, vm.left, settings, active = vm.activeIsLeft, compact = true, launcher = launcher,
                    onActivate = { vm.activeIsLeft = true }, onMenu = onMenu, onDialog = onDialog,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                TransferStrip(vm)
                BrowserPane(
                    vm, vm.right, settings, active = !vm.activeIsLeft, compact = true, launcher = launcher,
                    onActivate = { vm.activeIsLeft = false }, onMenu = null, onDialog = onDialog,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        } else if (settings.dualPortrait && !vm.wideLayout) {
            PortraitPanes(vm, settings, launcher, onMenu, onDialog)
        } else {
            BrowserPane(
                vm, vm.active, settings, active = true, compact = false, launcher = launcher,
                onActivate = {}, onMenu = onMenu, onDialog = onDialog,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AnimatedVisibility(vm.op != null, enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }) {
                vm.op?.let { OpCard(it) { vm.cancelOp() } }
            }
            vm.incomingShare?.let { items -> ShareBar(vm, items) }
            if (vm.audio.title != null) MiniPlayer(vm.audio)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val clip = vm.clipboard
                if (clip != null && vm.incomingShare == null) {
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(50)).background(c.text).padding(start = 18.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${clip.nodes.size} ${if (clip.cut) "AUSGESCHNITTEN" else "KOPIERT"}",
                            style = MaterialTheme.typography.labelMedium, color = c.background, modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { vm.paste(vm.active) }) {
                            Icon(Icons.Outlined.ContentPaste, null, tint = c.accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("EINFÜGEN", style = MaterialTheme.typography.labelLarge, color = c.accent)
                        }
                        IconButton(onClick = { vm.clipboard = null }) { Icon(Icons.Outlined.Close, "Leeren", tint = c.background) }
                    }
                    Spacer(Modifier.width(12.dp))
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (vm.active.selection.isEmpty()) NewFab(vm, onDialog)
            }
        }
    }
}

/** Music / audio book player bar; playback continues in the background with a notification. */
@Composable
private fun MiniPlayer(player: app.voidfiles.media.AudioPlayer) {
    val c = VoidTheme.colors
    var progress by remember { mutableStateOf(0f) }
    var time by remember { mutableStateOf("") }
    LaunchedEffect(player.title, player.isPlaying) {
        while (true) {
            val d = player.duration
            val p = player.position
            progress = if (d > 0) (p.toFloat() / d).coerceIn(0f, 1f) else 0f
            time = if (d > 0) "${clock(p)} / ${clock(d)}" else ""
            if (!player.isPlaying) break
            kotlinx.coroutines.delay(500)
        }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.surfaceHigh)
            .border(1.dp, c.divider, RoundedCornerShape(24.dp)).padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    player.title.orEmpty(), color = c.text, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                Label(listOf(player.subtitle, time).filter { it.isNotEmpty() }.joinToString(" · "))
            }
            IconButton(onClick = { player.previous() }, enabled = player.hasPrevious) {
                Icon(Icons.Rounded.SkipPrevious, "Zurück", tint = if (player.hasPrevious) c.text else c.divider)
            }
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(c.accent).clickable { player.toggle() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (player.isPlaying) "Pause" else "Abspielen", tint = c.onAccent,
                )
            }
            IconButton(onClick = { player.next() }, enabled = player.hasNext) {
                Icon(Icons.Rounded.SkipNext, "Weiter", tint = if (player.hasNext) c.text else c.divider)
            }
            IconButton(onClick = { player.stop() }) { Icon(Icons.Outlined.Close, "Beenden", tint = c.textMuted) }
        }
        Spacer(Modifier.height(6.dp))
        DotBar(progress, Modifier.fillMaxWidth().padding(end = 10.dp).height(6.dp), dots = 40)
    }
}

private fun clock(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/** Shown when another app shared files with us: pick a folder, then save here. */
@Composable
private fun ShareBar(vm: MainViewModel, items: List<SharedItem>) {
    val c = VoidTheme.colors
    val activity = LocalContext.current as? Activity
    val first = items.first()
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.text).padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
    ) {
        Text(
            if (items.size == 1) first.name else "${items.size} Dateien",
            style = MaterialTheme.typography.titleMedium, color = c.background, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
        val total = items.sumOf { it.size }
        Text(
            (if (total > 0) "${formatSize(total)} · " else "") + "Ziel: ${vm.active.current.name.uppercase()}",
            style = MaterialTheme.typography.labelMedium, color = c.background.copy(alpha = 0.7f), maxLines = 1,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            TextButton(onClick = {
                vm.cancelShare()
                activity?.finish()
            }) { Text("ABBRECHEN", style = MaterialTheme.typography.labelLarge, color = c.background.copy(alpha = 0.7f)) }
            TextButton(onClick = {
                val folder = vm.active.current.name
                vm.saveShare(vm.active) {
                    android.widget.Toast.makeText(activity ?: return@saveShare, "Gespeichert in $folder", android.widget.Toast.LENGTH_SHORT).show()
                    activity.finish()
                }
            }) {
                Icon(Icons.Outlined.SaveAlt, null, tint = c.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("HIER SPEICHERN", style = MaterialTheme.typography.labelLarge, color = c.accent)
            }
        }
    }
}

/**
 * Portrait: both windows side by side in a pager – swipe sideways to switch. File rows keep their own
 * swipe (delete/select), so switching works everywhere except directly on a file.
 */
@Composable
private fun PortraitPanes(
    vm: MainViewModel,
    settings: AppSettings,
    launcher: Launcher,
    onMenu: () -> Unit,
    onDialog: (Dlg) -> Unit,
) {
    val c = VoidTheme.colors
    val pager = rememberPagerState(initialPage = if (vm.activeIsLeft) 0 else 1) { 2 }
    // Pager → view model
    LaunchedEffect(pager.currentPage) { vm.activeIsLeft = pager.currentPage == 0 }
    // View model → pager (e.g. after rotating back from landscape)
    LaunchedEffect(vm.activeIsLeft) {
        val target = if (vm.activeIsLeft) 0 else 1
        if (pager.currentPage != target) pager.animateScrollToPage(target)
    }
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
            val pane = if (page == 0) vm.left else vm.right
            val other = if (page == 0) vm.right else vm.left
            BrowserPane(
                vm, pane, settings, active = true, compact = false, launcher = launcher,
                onActivate = {}, onMenu = onMenu, onDialog = onDialog,
                modifier = Modifier.fillMaxSize(),
                transferTarget = other,
                targetLabel = if (page == 0) "2" else "1",
            )
        }
        // Window indicator: two dots, the active one in the accent colour.
        Row(
            Modifier.align(Alignment.TopCenter).padding(top = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (i in 0..1) {
                val selected = pager.currentPage == i
                Box(
                    Modifier.size(if (selected) 9.dp else 7.dp).clip(CircleShape)
                        .background(if (selected) c.accent else c.textMuted.copy(alpha = 0.4f)),
                )
            }
        }
    }
}

@Composable
private fun NewFab(vm: MainViewModel, onDialog: (Dlg) -> Unit) {
    val c = VoidTheme.colors
    var open by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier.size(58.dp).clip(CircleShape).background(c.accent).clickable { open = true },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Add, "Neu", tint = c.onAccent, modifier = Modifier.size(28.dp)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = c.surfaceHigh) {
            MenuItem("Neuer Ordner", Icons.Outlined.CreateNewFolder) { open = false; onDialog(Dlg.NewFolder(vm.active)) }
            MenuItem("Neue Datei", Icons.Outlined.NoteAdd) { open = false; onDialog(Dlg.NewFile(vm.active)) }
        }
    }
}

@Composable
private fun OpCard(op: OpState, onCancel: () -> Unit) {
    val c = VoidTheme.colors
    val fraction = if (op.total > 0) (op.done.toFloat() / op.total).coerceIn(0f, 1f) else null
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.surfaceHigh)
            .border(1.dp, c.divider, RoundedCornerShape(28.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            DotRing(fraction, Modifier.size(52.dp), dots = 20)
            if (fraction != null) {
                Text("${(fraction * 100).toInt()}", style = MaterialTheme.typography.labelSmall, color = c.text)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(op.title, color = c.text, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            if (op.file.isNotEmpty()) Label(op.file, color = c.textMuted)
            val stats = buildList {
                if (op.total > 0) add("${formatSize(op.done)} / ${formatSize(op.total)}") else if (op.done > 0) add(formatSize(op.done))
                if (op.speed > 0) add("${formatSize(op.speed)}/s")
                if (op.etaSeconds >= 0) add("noch ${formatDuration(op.etaSeconds)}")
            }
            if (stats.isNotEmpty()) Label(stats.joinToString(" · "))
        }
        TextButton(onClick = onCancel) { Text("ABBRECHEN", style = MaterialTheme.typography.labelLarge, color = c.accent) }
    }
}

/** Centre column in dual-pane mode: arrows send the selection to the other side. */
@Composable
private fun TransferStrip(vm: MainViewModel) {
    val c = VoidTheme.colors
    Column(
        Modifier.width(72.dp).fillMaxHeight().background(c.surface).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        val leftSel = vm.left.selection.size
        val rightSel = vm.right.selection.size
        ArrowButton(Icons.AutoMirrored.Outlined.ArrowForward, leftSel, "Nach rechts") { vm.transfer(vm.left, vm.right) }
        ArrowButton(Icons.AutoMirrored.Outlined.ArrowBack, rightSel, "Nach links") { vm.transfer(vm.right, vm.left) }
        Spacer(Modifier.height(6.dp))
        Column(
            Modifier.clip(RoundedCornerShape(16.dp)).border(1.dp, c.divider, RoundedCornerShape(16.dp))
                .clickable { vm.transferMove = !vm.transferMove }.padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                if (vm.transferMove) Icons.Outlined.DriveFileMove else Icons.Outlined.ContentCopy, null,
                tint = c.text, modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (vm.transferMove) "MOVE" else "KOPIE",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                color = c.text,
            )
        }
        IconButton(onClick = {
            val target = vm.active.stack
            vm.other.stack = target
            vm.reload(vm.other)
        }) { Icon(Icons.Outlined.SyncAlt, "Gleicher Ordner", tint = c.textMuted) }
    }
}

@Composable
private fun ArrowButton(icon: ImageVector, count: Int, description: String, onClick: () -> Unit) {
    val c = VoidTheme.colors
    val enabled = count > 0
    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(52.dp).clip(CircleShape)
                .background(if (enabled) c.accent else c.surfaceHigh)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, description, tint = if (enabled) c.onAccent else c.textMuted, modifier = Modifier.size(26.dp)) }
        if (enabled) {
            Box(
                Modifier.align(Alignment.TopEnd).size(20.dp).clip(CircleShape).background(c.text),
                contentAlignment = Alignment.Center,
            ) { Text("$count", color = c.background, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp)) }
        }
    }
}

/** Keyboard shortcuts like in a desktop file manager. Returns true when the key was used. */
private fun handleShortcut(vm: MainViewModel, e: KeyEvent, dual: Boolean, showDialog: (Dlg) -> Unit): Boolean {
    val pane = vm.active
    val selected = pane.selectedNodes
    val ctrl = e.isCtrlPressed || e.isMetaPressed
    val shift = e.isShiftPressed
    val alt = e.isAltPressed
    when (e.keyCode) {
        KeyEvent.KEYCODE_A -> if (ctrl) { vm.selectAll(pane); return true }
        KeyEvent.KEYCODE_C -> if (ctrl && selected.isNotEmpty()) { vm.copyToClipboard(pane, cut = false); return true }
        KeyEvent.KEYCODE_X -> if (ctrl && selected.isNotEmpty()) { vm.copyToClipboard(pane, cut = true); return true }
        KeyEvent.KEYCODE_V -> if (ctrl && vm.clipboard != null && pane.search == null) { vm.paste(pane); return true }
        KeyEvent.KEYCODE_Z -> if (ctrl) { vm.undoLast(); return true }
        KeyEvent.KEYCODE_F -> if (ctrl) { pane.searchRequest++; return true }
        KeyEvent.KEYCODE_N -> if (ctrl && pane.search == null) {
            showDialog(Dlg.NewFolder(pane)); return true
        }
        KeyEvent.KEYCODE_R -> if (ctrl) { vm.reload(pane); return true }
        KeyEvent.KEYCODE_F5 -> { vm.reload(pane); return true }
        KeyEvent.KEYCODE_F2 -> {
            val single = selected.singleOrNull()
            when {
                single != null -> showDialog(Dlg.Rename(pane, single))
                selected.isNotEmpty() -> showDialog(Dlg.BatchRename(pane, selected))
                else -> return false
            }
            return true
        }
        KeyEvent.KEYCODE_FORWARD_DEL -> if (selected.isNotEmpty()) { showDialog(Dlg.Delete(pane, selected)); return true }
        KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
            val single = selected.singleOrNull() ?: return false
            if (alt) vm.showProperties(single) else vm.openDirect(pane, single)
            return true
        }
        KeyEvent.KEYCODE_DEL -> { vm.back(); return true }
        KeyEvent.KEYCODE_SPACE -> {
            // Quick look like on a Mac: preview the selected file, Space again closes it.
            val single = selected.singleOrNull()?.takeIf { !it.isDirectory } ?: return false
            if (vm.previewKindOf(single) == null) {
                vm.message("Für diesen Dateityp gibt es keine Vorschau"); return true
            }
            vm.openViewer(single, pane.visible)
            return true
        }
        KeyEvent.KEYCODE_ESCAPE -> {
            if (selected.isEmpty() && pane.search == null) return false
            if (selected.isNotEmpty()) vm.clearSelection(pane) else vm.back()
            return true
        }
        KeyEvent.KEYCODE_DPAD_LEFT -> if (alt) { vm.back(); return true }
        KeyEvent.KEYCODE_DPAD_UP -> {
            if (alt) vm.goUp(pane) else vm.moveCursor(pane, -1, shift)
            return true
        }
        KeyEvent.KEYCODE_DPAD_DOWN -> { vm.moveCursor(pane, 1, shift); return true }
        KeyEvent.KEYCODE_MOVE_HOME -> { vm.moveCursor(pane, -pane.visible.size, shift); return true }
        KeyEvent.KEYCODE_MOVE_END -> { vm.moveCursor(pane, pane.visible.size, shift); return true }
        KeyEvent.KEYCODE_TAB -> if (dual && !ctrl && !alt) { vm.activeIsLeft = !vm.activeIsLeft; return true }
    }
    return false
}

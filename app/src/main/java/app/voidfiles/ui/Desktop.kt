package app.voidfiles.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.DropdownMenu
import app.voidfiles.data.Archives
import app.voidfiles.data.LocalNode
import app.voidfiles.data.Names
import app.voidfiles.data.Node
import app.voidfiles.ui.theme.VoidTheme

/** What travels with a drag that started inside VOID Files. */
class DragPayload(val nodes: List<Node>, val source: Pane, val folderId: String)

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c != null) {
        if (c is Activity) return c
        c = (c as? ContextWrapper)?.baseContext
    }
    return null
}

/**
 * Mouse handling for a file list (Samsung DeX, mouse or touchpad):
 * click selects, Ctrl+click adds, Shift+click selects a range, double-click opens, right-click opens the
 * context menu, dragging moves files (into a folder, the other window or another app). Press, hold still
 * for a moment and then drag to select a range. Touch input is left untouched.
 */
@Composable
fun Modifier.mouseFiles(
    vm: MainViewModel,
    pane: Pane,
    desktop: Boolean,
    launcher: Launcher,
    keyAt: (Offset) -> Any?,
    onContextMenu: (Node?, Offset) -> Unit,
): Modifier {
    val view = LocalView.current
    val colors = VoidTheme.colors
    val shadowColors = Triple(colors.surfaceHigh.toArgb(), colors.text.toArgb(), colors.accent.toArgb())
    val currentPane by rememberUpdatedState(pane)
    val currentKeyAt by rememberUpdatedState(keyAt)
    val currentDesktop by rememberUpdatedState(desktop)
    val currentMenu by rememberUpdatedState(onContextMenu)
    val currentShadow by rememberUpdatedState(shadowColors)
    val clicks = remember { LastClick() }

    return this.pointerInput(pane) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type != PointerEventType.Press) continue
                val down = event.changes.firstOrNull() ?: continue
                if (down.type != PointerType.Mouse) continue
                val p = currentPane
                val node = (currentKeyAt(down.position) as? String)?.let { key -> p.visible.firstOrNull { it.id == key } }

                if (event.buttons.isSecondaryPressed) {
                    down.consume()
                    if (node != null && node.id !in p.selection) vm.selectTo(p, node, extend = false)
                    if (node == null) p.selection = emptySet()
                    currentMenu(node, down.position)
                    continue
                }
                if (!event.buttons.isPrimaryPressed) continue
                if (node == null) {
                    // Click on empty space clears the selection, like on a PC.
                    if (currentDesktop && !event.keyboardModifiers.isCtrlPressed) p.selection = emptySet()
                    continue
                }
                down.consume()
                val ctrl = event.keyboardModifiers.isCtrlPressed || event.keyboardModifiers.isMetaPressed
                val shift = event.keyboardModifiers.isShiftPressed
                val downTime = down.uptimeMillis
                var rangeStart = -1
                var base = emptySet<String>()
                var clicked = true

                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    if (e.type == PointerEventType.Scroll) continue
                    val ch = e.changes.firstOrNull { it.id == down.id } ?: break
                    ch.consume()
                    if (!ch.pressed) break
                    val moved = (ch.position - down.position).getDistance() > viewConfiguration.touchSlop
                    if (rangeStart < 0 && moved) {
                        if (ch.uptimeMillis - downTime >= 450) {
                            // Held still first: drag selects a range instead of moving files.
                            rangeStart = p.visible.indexOfFirst { it.id == node.id }
                            base = if (ctrl) p.selection else emptySet()
                            clicked = false
                        } else {
                            clicked = false
                            val nodes = if (node.id in p.selection) p.selectedNodes else listOf(node)
                            startFileDrag(view, launcher, p, nodes, currentShadow)
                            break
                        }
                    }
                    if (rangeStart >= 0) {
                        val ids = p.visible.map { it.id }
                        val key = currentKeyAt(ch.position) as? String
                        val idx = ids.indexOf(key)
                        if (idx >= 0 && rangeStart < ids.size) {
                            val range = if (idx >= rangeStart) ids.subList(rangeStart, idx + 1) else ids.subList(idx, rangeStart + 1)
                            p.selection = base + range
                        }
                    }
                }

                if (!clicked) continue
                when {
                    ctrl -> vm.toggleWithMouse(p, node)
                    shift -> vm.selectTo(p, node, extend = true)
                    !currentDesktop -> vm.openNode(p, node)
                    clicks.isDouble(node.id, downTime) -> vm.openDirect(p, node)
                    else -> vm.selectTo(p, node, extend = false)
                }
            }
        }
    }
}

private class LastClick {
    private var id: String? = null
    private var time = 0L

    fun isDouble(nodeId: String, at: Long): Boolean {
        val double = nodeId == id && at - time < 450
        id = if (double) null else nodeId
        time = at
        return double
    }
}

/** Starts a system drag, so files can also be dropped into other apps next to VOID Files in DeX. */
fun startFileDrag(view: View, launcher: Launcher, pane: Pane, nodes: List<Node>, colors: Triple<Int, Int, Int>): Boolean {
    if (nodes.isEmpty()) return false
    // Other apps get the local files; folders and cloud files only travel inside VOID Files.
    val files = nodes.filter { it is LocalNode && !it.isDirectory }
    val uris = files.mapNotNull { runCatching { launcher.uriFor(it) }.getOrNull() }
    val label = if (nodes.size == 1) Names.display(nodes.first().name) else "${nodes.size} Elemente"
    val clip = if (uris.isNotEmpty()) {
        val mimes = files.map { it.mimeType }.distinct().toTypedArray()
        ClipData(ClipDescription(label, mimes), ClipData.Item(uris.first())).apply {
            uris.drop(1).forEach { addItem(ClipData.Item(it)) }
        }
    } else {
        ClipData.newPlainText(label, label)
    }
    val flags = if (uris.isNotEmpty()) View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ else 0
    val shadow = FileDragShadow(view.context, label, nodes.size, colors)
    return runCatching { view.startDragAndDrop(clip, shadow, DragPayload(nodes, pane, pane.current.id), flags) }.getOrDefault(false)
}

/** A small pill next to the pointer: number of items and the name. */
private class FileDragShadow(context: Context, label: String, private val count: Int, colors: Triple<Int, Int, Int>) :
    View.DragShadowBuilder() {
    private val d = context.resources.displayMetrics.density
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.first }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.third }
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colors.second; textSize = 14 * d; typeface = Typeface.DEFAULT_BOLD
    }
    private val countPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE; textSize = 12 * d; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
    }
    private val text = TextUtils.ellipsize(label, textPaint, 220 * d, TextUtils.TruncateAt.END).toString()
    private val w = (textPaint.measureText(text) + 62 * d).toInt()
    private val h = (40 * d).toInt()

    override fun onProvideShadowMetrics(outShadowSize: Point, outShadowTouchPoint: Point) {
        outShadowSize.set(w, h)
        outShadowTouchPoint.set(0, 0)
    }

    override fun onDrawShadow(canvas: Canvas) {
        canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), h / 2f, h / 2f, bg)
        val cx = h / 2f
        canvas.drawCircle(cx, h / 2f, 13 * d, dot)
        canvas.drawText(if (count > 99) "99+" else "$count", cx, h / 2f - (countPaint.descent() + countPaint.ascent()) / 2, countPaint)
        canvas.drawText(text, h + 6 * d, h / 2f - (textPaint.descent() + textPaint.ascent()) / 2, textPaint)
    }
}

/**
 * Makes this element accept dropped files: from VOID Files itself (moved or copied) or from other apps
 * (copied). [dest] returns the target folder, or null when nothing can be dropped here right now.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun Modifier.fileDrop(vm: MainViewModel, dest: () -> Node?, onHover: (Boolean) -> Unit): Modifier {
    val activity = LocalContext.current.findActivity()
    val currentDest by rememberUpdatedState(dest)
    val hover by rememberUpdatedState(onHover)
    val target = remember(vm, activity) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) = hover(currentDest() != null)
            override fun onExited(event: DragAndDropEvent) = hover(false)
            override fun onEnded(event: DragAndDropEvent) = hover(false)
            override fun onDrop(event: DragAndDropEvent): Boolean {
                hover(false)
                val d = currentDest() ?: return false
                return vm.drop(event.toAndroidDragEvent(), d, activity)
            }
        }
    }
    return dragAndDropTarget(shouldStartDragAndDrop = { true }, target = target)
}

/** Right-click menu: for the selected files, or – on empty space – for the folder itself. */
@Composable
fun ContextMenu(
    vm: MainViewModel,
    pane: Pane,
    node: Node?,
    launcher: Launcher,
    onDialog: (Dlg) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = VoidTheme.colors
    val selected = if (node == null) emptyList() else pane.selectedNodes.ifEmpty { listOf(node) }
    val clip = vm.clipboard
    fun act(block: () -> Unit) {
        onDismiss(); block()
    }
    DropdownMenu(expanded = true, onDismissRequest = onDismiss, containerColor = c.surfaceHigh) {
        if (node == null) {
            if (clip != null && pane.search == null) {
                MenuItem("Einfügen", Icons.Outlined.ContentPaste, "Strg+V") { act { vm.paste(pane) } }
            }
            if (pane.search == null) {
                MenuItem("Neuer Ordner", Icons.Outlined.CreateNewFolder, "Strg+N") { act { onDialog(Dlg.NewFolder(pane)) } }
                MenuItem("Neue Datei", Icons.Outlined.NoteAdd) { act { onDialog(Dlg.NewFile(pane)) } }
            }
            MenuItem("Alle auswählen", Icons.Outlined.SelectAll, "Strg+A") { act { vm.selectAll(pane) } }
            MenuItem("Aktualisieren", Icons.Outlined.Refresh, "F5") { act { vm.reload(pane) } }
            MenuItem("Eigenschaften", Icons.Outlined.Info) { act { vm.showProperties(pane.current) } }
        } else {
            NodeMenuItems(vm, pane, selected, launcher, onDialog, ::act)
        }
    }
}

@Composable
private fun NodeMenuItems(
    vm: MainViewModel,
    pane: Pane,
    selected: List<Node>,
    launcher: Launcher,
    onDialog: (Dlg) -> Unit,
    act: (() -> Unit) -> Unit,
) {
    val single = selected.singleOrNull()
    val clip = vm.clipboard
    run {
        if (single != null) {
            MenuItem("Öffnen", Icons.Outlined.FolderOpen, "Enter") { act { vm.openDirect(pane, single) } }
            if (single.isDirectory && vm.dualVisible) {
                MenuItem("Im anderen Fenster öffnen", Icons.Outlined.VerticalSplit) { act { vm.openInOther(pane, single) } }
            }
            if (!single.isDirectory) {
                MenuItem("Öffnen mit …", Icons.Outlined.OpenInNew) { act { launcher.open(single, chooser = true) } }
            }
        }
        MenuItem("Kopieren", Icons.Outlined.ContentCopy, "Strg+C") { act { vm.copyToClipboard(pane, cut = false) } }
        MenuItem("Ausschneiden", Icons.Outlined.ContentCut, "Strg+X") { act { vm.copyToClipboard(pane, cut = true) } }
        if (clip != null && single != null && single.isDirectory) {
            MenuItem("In diesen Ordner einfügen", Icons.Outlined.ContentPaste) { act { vm.pasteInto(single) } }
        }
        MenuItem("Umbenennen", Icons.Outlined.DriveFileRenameOutline, "F2") {
            act { if (single != null) onDialog(Dlg.Rename(pane, single)) else onDialog(Dlg.BatchRename(pane, selected)) }
        }
        MenuItem("Löschen", Icons.Outlined.Delete, "Entf") { act { onDialog(Dlg.Delete(pane, selected)) } }
        if (selected.any { !it.isDirectory }) {
            MenuItem("Teilen", Icons.Outlined.Share) { act { launcher.share(selected) } }
        }
        MenuItem("Als ZIP komprimieren", Icons.Outlined.FolderZip) { act { onDialog(Dlg.Compress(pane, selected)) } }
        if (single != null && Archives.isArchive(single.name)) {
            MenuItem("Entpacken …", Icons.Outlined.Unarchive) { act { onDialog(Dlg.ArchiveAction(single)) } }
        }
        val favFiles = selected.filter { it is LocalNode && !it.isDirectory }
        if (favFiles.isNotEmpty()) {
            val allFav = favFiles.all { vm.isFavorite(it) }
            MenuItem(if (allFav) "Aus Favoriten entfernen" else "Zu Favoriten", if (allFav) Icons.Rounded.Star else Icons.Outlined.StarBorder) {
                act { vm.toggleFavorite(favFiles); vm.clearSelection(pane) }
            }
        }
        if (selected.any { it is LocalNode }) {
            MenuItem("Markieren …", Icons.Outlined.Palette) { act { onDialog(Dlg.Tag(pane, selected)) } }
        }
        if (single != null) {
            MenuItem("Eigenschaften", Icons.Outlined.Info, "Alt+Enter") { act { vm.showProperties(single) } }
        }
    }
}

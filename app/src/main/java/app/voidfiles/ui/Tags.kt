package app.voidfiles.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.voidfiles.data.Archives
import app.voidfiles.data.Node
import app.voidfiles.ui.theme.VoidTheme

/** "Only show …" chips above a file list. */
enum class TypeFilter(val label: String) {
    IMAGES("Bilder"), VIDEOS("Videos"), AUDIO("Musik"), DOCUMENTS("Dokumente"), ARCHIVES("Archive");

    fun matches(node: Node): Boolean {
        if (node.isDirectory) return false
        val mime = node.mimeType
        return when (this) {
            IMAGES -> mime.startsWith("image/")
            VIDEOS -> mime.startsWith("video/")
            AUDIO -> mime.startsWith("audio/")
            DOCUMENTS -> node.extension in documentExtensions || mime.startsWith("text/")
            ARCHIVES -> Archives.isArchive(node.name)
        }
    }

    companion object {
        private val documentExtensions = setOf(
            "pdf", "doc", "docx", "docm", "odt", "rtf", "txt", "md", "xls", "xlsx", "xlsm", "ods", "csv",
            "ppt", "pptx", "odp", "epub", "pages", "numbers", "key",
        )
    }
}

/** The colour marks a file or folder can get. */
object Tags {
    val colors = listOf(
        Color(0xFFE5484D) to "Rot",
        Color(0xFFF76B15) to "Orange",
        Color(0xFFFFC53D) to "Gelb",
        Color(0xFF30A46C) to "Grün",
        Color(0xFF3E63DD) to "Blau",
        Color(0xFF8E4EC6) to "Lila",
    )

    fun color(index: Int?): Color? = index?.let { colors.getOrNull(it)?.first }
    fun name(index: Int): String = colors.getOrNull(index)?.second ?: "Markierung"
}

/** Pick a colour mark for the given files; "Keine" removes it. */
@Composable
fun TagDialog(count: Int, current: Int?, onDismiss: () -> Unit, onPick: (Int?) -> Unit) {
    val c = VoidTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceHigh,
        title = { Text("Markieren", color = c.text) },
        text = {
            Column {
                Text(
                    if (count == 1) "Farbe für das Element wählen" else "Farbe für $count Elemente wählen",
                    color = c.textMuted, style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Tags.colors.forEachIndexed { i, (color, name) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier.size(36.dp).clip(CircleShape).background(color)
                                    .border(if (current == i) 3.dp else 0.dp, c.text, CircleShape)
                                    .clickable { onPick(i) },
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(name, style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(null) }) { Text("KEINE MARKIERUNG", color = c.accent) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ABBRECHEN", color = c.textMuted) }
        },
    )
}

/** Small round colour mark next to a file name. */
@Composable
fun TagDot(index: Int?, modifier: Modifier = Modifier) {
    val color = Tags.color(index) ?: return
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(6.dp))
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(color))
    }
}

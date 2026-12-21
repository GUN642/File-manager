package app.voidfiles.data

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * Remembers the text read from documents, photos and scans, so a second content search does not have to read
 * (or recognise) the same unchanged file again. Stored in the app's cache; Android may clear it any time.
 */
class TextIndex(private val context: Context, private val fs: FileSystem) {
    private val dir = File(context.cacheDir, "textindex")

    fun textOf(node: Node): String? {
        val key = MessageDigest.getInstance("SHA-1")
            .digest("${node.id}|${node.lastModified}|${node.size}".toByteArray())
            .joinToString("") { "%02x".format(it) }
        val file = File(dir, "$key.txt")
        if (file.exists()) return runCatching { file.readText() }.getOrNull()?.ifEmpty { null }
        val text = runCatching { Summaries.searchableText(context, fs, node) }.getOrNull().orEmpty()
            .replace(Regex("\\s+"), " ").trim()
        runCatching {
            dir.mkdirs()
            file.writeText(text)
        }
        return text.ifEmpty { null }
    }
}

package app.voidfiles.data

import android.content.Context
import android.graphics.BitmapFactory
import android.location.Geocoder
import android.media.MediaMetadataRetriever
import androidx.exifinterface.media.ExifInterface
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream

/** What a file is about, in a few words: a title line, keywords and short facts. */
data class FileSummary(val title: String?, val keywords: List<String>, val facts: List<String>) {
    val isEmpty: Boolean get() = title == null && keywords.isEmpty() && facts.isEmpty()
}

/**
 * Builds the short info shown under a selected file – entirely on the device, without AI:
 * keywords from the text of documents, photo and music metadata, the content of archives.
 */
object Summaries {
    private const val MAX_TEXT = 300_000
    private const val MAX_PDF = 60L * 1024 * 1024

    private val textExt = setOf(
        "txt", "md", "markdown", "csv", "tsv", "log", "json", "xml", "html", "htm", "xhtml", "ini", "conf", "cfg",
        "yml", "yaml", "kt", "java", "py", "js", "ts", "sh", "srt", "vtt", "eml", "rtf", "tex", "properties",
    )

    fun summarize(context: Context, fs: FileSystem, node: Node): FileSummary? {
        if (node.isDirectory) return null
        val ext = node.extension
        val mime = node.mimeType
        return when {
            ext == "pdf" -> pdf(context, fs, node)
            ext in setOf("docx", "docm", "dotx") -> fromText(zipXml(fs, node) { it == "word/document.xml" }, "Word-Dokument")
            ext in setOf("odt", "ods", "odp") -> fromText(zipXml(fs, node) { it == "content.xml" }, "OpenDocument")
            ext in setOf("xlsx", "xlsm") -> fromText(zipXml(fs, node) { it == "xl/sharedStrings.xml" }, "Tabelle")
            ext == "pptx" -> fromText(zipXml(fs, node) { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") }, "Präsentation")
            ext == "epub" -> fromText(zipXml(fs, node) { it.endsWith(".xhtml") || it.endsWith(".html") }, "E-Book")
            ext == "apk" -> apk(context, fs, node)
            Archives.isArchive(node.name) -> archive(context, fs, node)
            mime.startsWith("image/") -> image(context, fs, node)
            mime.startsWith("audio/") || mime.startsWith("video/") -> media(context, node)
            mime.startsWith("text/") || ext in textExt -> fromText(plainText(fs, node), null)
            else -> null
        }
    }

    /** Whether [searchableText] can read something from this kind of file. */
    fun isSearchable(node: Node): Boolean {
        if (node.isDirectory) return false
        val ext = node.extension
        val mime = node.mimeType
        return ext in officeExt || ext == "pdf" || mime.startsWith("image/") || mime.startsWith("text/") || ext in textExt
    }

    private val officeExt = setOf("docx", "docm", "dotx", "odt", "ods", "odp", "xlsx", "xlsm", "pptx", "epub")

    /** The full text of a document, or the recognised text of a photo or scan – for the content search. */
    fun searchableText(context: Context, fs: FileSystem, node: Node): String? {
        val ext = node.extension
        val mime = node.mimeType
        return when {
            ext == "pdf" -> pdfText(context, fs, node)
            ext in setOf("docx", "docm", "dotx") -> zipXml(fs, node) { it == "word/document.xml" }
            ext in setOf("odt", "ods", "odp") -> zipXml(fs, node) { it == "content.xml" }
            ext in setOf("xlsx", "xlsm") -> zipXml(fs, node) { it == "xl/sharedStrings.xml" }
            ext == "pptx" -> zipXml(fs, node) { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") }
            ext == "epub" -> zipXml(fs, node) { it.endsWith(".xhtml") || it.endsWith(".html") }
            mime.startsWith("image/") -> Ocr.image(fs, node)
            mime.startsWith("text/") || ext in textExt -> plainText(fs, node)
            else -> null
        }
    }

    private fun pdfText(context: Context, fs: FileSystem, node: Node): String? {
        if (node.size > MAX_PDF) return null
        PDFBoxResourceLoader.init(context.applicationContext)
        val temp = node !is LocalNode
        val file = fs.asLocalFile(node, context.cacheDir)
        try {
            val text = PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted && !doc.currentAccessPermission.canExtractContent()) return null
                val stripper = PDFTextStripper().apply { startPage = 1; endPage = minOf(doc.numberOfPages, 50) }
                runCatching { stripper.getText(doc) }.getOrDefault("")
            }
            return text.ifBlank { runCatching { Ocr.pdf(file, pages = 5) }.getOrDefault("") }
        } finally {
            if (temp) file.delete()
        }
    }

    // ------------------------------------------------------------------ text sources

    private fun readLimited(input: InputStream, limit: Int = MAX_TEXT): String = input.use {
        val buf = ByteArray(limit)
        var total = 0
        while (total < limit) {
            val n = it.read(buf, total, limit - total)
            if (n < 0) break
            total += n
        }
        String(buf, 0, total, Charsets.UTF_8)
    }

    private fun plainText(fs: FileSystem, node: Node): String {
        val raw = readLimited(fs.openInput(node))
        return when (node.extension) {
            "html", "htm", "xhtml", "xml" -> stripTags(raw)
            "rtf" -> raw.replace(Regex("\\\\[a-zA-Z]+-?\\d* ?"), " ").replace(Regex("[{}]"), " ")
            else -> raw
        }
    }

    private fun stripTags(xml: String): String = xml
        .replace(Regex("<(script|style)[^>]*>.*?</\\1>", RegexOption.DOT_MATCHES_ALL), " ")
        .replace(Regex("</(p|div|h\\d|li|tr|w:p|text:p|a:p)>"), "\n")
        .replace(Regex("<[^>]+>"), " ")
        .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&nbsp;", " ")

    /** Text of the XML parts of an Office/OpenDocument/EPUB file (they are ZIP files). */
    private fun zipXml(fs: FileSystem, node: Node, wanted: (String) -> Boolean): String {
        val sb = StringBuilder()
        ZipInputStream(fs.openInput(node)).use { zip ->
            while (sb.length < MAX_TEXT) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory && wanted(entry.name)) {
                    sb.append(stripTags(readLimited(NonClosing(zip), MAX_TEXT - sb.length))).append('\n')
                }
            }
        }
        return sb.toString()
    }

    private class NonClosing(private val inner: InputStream) : InputStream() {
        override fun read(): Int = inner.read()
        override fun read(b: ByteArray, off: Int, len: Int): Int = inner.read(b, off, len)
        override fun close() {}
    }

    private fun pdf(context: Context, fs: FileSystem, node: Node): FileSummary? {
        if (node.size > MAX_PDF) return FileSummary(null, emptyList(), listOf("PDF · zu groß für eine Kurzinfo"))
        PDFBoxResourceLoader.init(context.applicationContext)
        val temp = node !is LocalNode
        val file = fs.asLocalFile(node, context.cacheDir)
        try {
            PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted && !doc.currentAccessPermission.canExtractContent()) {
                    return FileSummary(null, emptyList(), listOf("PDF · geschützt", "${doc.numberOfPages} Seiten"))
                }
                val stripper = PDFTextStripper().apply { startPage = 1; endPage = minOf(doc.numberOfPages, 5) }
                val text = runCatching { stripper.getText(doc) }.getOrDefault("")
                val metaTitle = doc.documentInformation?.title?.trim()?.takeIf { it.length in 3..120 }
                val pages = "${doc.numberOfPages} ${if (doc.numberOfPages == 1) "Seite" else "Seiten"}"
                if (text.isBlank()) {
                    // A scan: read the first pages with text recognition.
                    val ocr = runCatching { Ocr.pdf(file) }.getOrDefault("")
                    if (wordRegex.findAll(ocr).count() >= 5) {
                        val base = fromText(ocr, "PDF · $pages · Scan")
                        return base.copy(title = metaTitle ?: base.title, facts = base.facts + "Text per Texterkennung gelesen")
                    }
                    return FileSummary(metaTitle, emptyList(), listOf("PDF · $pages", "Kein Text gefunden (Scan ohne lesbaren Text)"))
                }
                val base = fromText(text, "PDF · $pages")
                return base.copy(title = metaTitle ?: base.title)
            }
        } finally {
            if (temp) file.delete()
        }
    }

    // ------------------------------------------------------------------ text analysis

    private val wordRegex = Regex("\\p{L}[\\p{L}\\-]{2,}")
    private val dateRegex = Regex("\\b(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4}|\\d{2})\\b")
    private val amountRegex = Regex("(?:€\\s?(\\d{1,3}(?:\\.\\d{3})*,\\d{2}))|(?:(\\d{1,3}(?:\\.\\d{3})*,\\d{2})\\s?(?:€|EUR|Euro))")

    private fun fromText(text: String, kind: String?): FileSummary {
        val clean = text.replace(' ', ' ')
        val facts = ArrayList<String>()
        val words = wordRegex.findAll(clean).map { it.value.trim('-') }.filter { it.length >= 3 }.toList()
        val count = words.size
        facts += listOfNotNull(kind, if (count > 0) "ca. ${"%,d".format(Locale.GERMAN, count)} Wörter" else null).joinToString(" · ")
        dateRegex.find(clean)?.let { m ->
            val y = m.groupValues[3].let { if (it.length == 2) "20$it" else it }
            val d = m.groupValues[1].toInt()
            val mo = m.groupValues[2].toInt()
            if (d in 1..31 && mo in 1..12) facts += "Datum im Text: %02d.%02d.%s".format(d, mo, y)
        }
        val amounts = amountRegex.findAll(clean).mapNotNull { m ->
            val raw = m.groupValues[1].ifEmpty { m.groupValues[2] }
            raw.replace(".", "").replace(',', '.').toDoubleOrNull()?.let { it to raw }
        }.toList()
        amounts.maxByOrNull { it.first }?.let { (_, raw) ->
            facts += if (amounts.size == 1) "Betrag: $raw €" else "Höchster Betrag: $raw €"
        }
        return FileSummary(titleOf(clean), keywords(words), facts.filter { it.isNotBlank() })
    }

    /** The first short line that reads like a heading. */
    private fun titleOf(text: String): String? = text.lineSequence()
        .map { it.trim().replace(Regex("\\s+"), " ") }
        .take(40)
        .firstOrNull { line -> line.length in 4..90 && line.count { it.isLetter() } >= line.length / 2 }

    private fun keywords(words: List<String>): List<String> {
        if (words.isEmpty()) return emptyList()
        class Stat(var count: Int = 0, var capital: Int = 0, val forms: HashMap<String, Int> = HashMap())
        val stats = HashMap<String, Stat>()
        for (w in words) {
            val key = w.lowercase(Locale.GERMAN)
            if (key.length < 4 || key in stopWords) continue
            val st = stats.getOrPut(key) { Stat() }
            st.count++
            if (w[0].isUpperCase()) st.capital++
            st.forms[w] = (st.forms[w] ?: 0) + 1
        }
        val minCount = if (words.size > 150) 2 else 1
        return stats.entries
            .filter { it.value.count >= minCount }
            .sortedByDescending { (key, st) ->
                // German nouns are capitalised – they say more about the topic than verbs or adjectives.
                val noun = if (st.capital * 10 >= st.count * 6) 1.6 else 1.0
                st.count * noun * (minOf(key.length, 10) / 6.0)
            }
            .take(6)
            .map { (_, st) -> st.forms.maxByOrNull { it.value }!!.key }
    }

    private val stopWords = """
        aber alle allem allen aller alles also andere anderen anderer anderes auch auf aus bei beim bereits bevor bis bitte
        bzw dabei dadurch dafür dagegen daher damit danach dann darauf darf darüber dass davon dazu dein deine deinem deinen
        deiner dem den denen denn der deren des deshalb dessen dich dies diese diesem diesen dieser dieses dir doch dort durch
        eben ein eine einem einen einer eines einfach einige einmal etwa etwas euch euer eure für ganz gegen gibt habe haben
        hast hat hatte hatten hier hinter ich ihm ihn ihnen ihr ihre ihrem ihren ihrer immer indem jede jedem jeden jeder
        jedes jedoch jetzt kann kannst kein keine keinem keinen keiner können könnte machen macht mehr mein meine meinem
        meinen meiner mich mir mit muss müssen nach nicht nichts noch nun nur oben oder ohne schon sehr sein seine seinem
        seinen seiner seit selbst sich sie sind so sodass solche soll sollen sollte sondern sowie über um und uns unser unsere
        unter viel vom von vor wann war waren warum was weil weiter welche welchem welchen welcher welches wenn wer werde
        werden wie wieder will wir wird wirst wo wurde wurden zum zur zwar zwischen sowohl bitte sehr ihres ihnen unten
        seite seiten datum telefon fax mail email www http https html
        about after again against also because been before being between both could does doing down during each from
        further have having here into itself just more most other over same should some such than that their them then
        there these they this those through under until very were what when where which while will with would your yours
        page pages
    """.split(Regex("\\s+")).filter { it.isNotEmpty() }.toHashSet()

    // ------------------------------------------------------------------ media and others

    private fun image(context: Context, fs: FileSystem, node: Node): FileSummary {
        val facts = ArrayList<String>()
        val screenshot = node.name.startsWith("Screenshot", ignoreCase = true) ||
            (node is LocalNode && node.file.absolutePath.contains("/Screenshots/", ignoreCase = true))
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { fs.openInput(node).use { BitmapFactory.decodeStream(it, null, opts) } }
        val size = if (opts.outWidth > 0) "${opts.outWidth} × ${opts.outHeight}" else null
        facts += listOfNotNull(if (screenshot) "Screenshot" else "Bild", size).joinToString(" · ")
        runCatching {
            val exif = fs.openInput(node).use { ExifInterface(it) }
            exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.let { raw ->
                runCatching {
                    val date = java.text.SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(raw)
                    facts += "Aufgenommen: " + java.text.SimpleDateFormat("d. MMMM yyyy, HH:mm", Locale.GERMAN).format(date!!)
                }
            }
            exif.latLong?.let { (lat, lon) -> facts += "Ort: " + (place(context, lat, lon) ?: "%.4f, %.4f".format(Locale.US, lat, lon)) }
            val camera = listOfNotNull(exif.getAttribute(ExifInterface.TAG_MAKE), exif.getAttribute(ExifInterface.TAG_MODEL))
                .map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" ")
            if (camera.isNotEmpty()) facts += "Kamera: $camera"
        }
        // Text in the picture (a photographed letter, a screenshot …) gives the keywords.
        val ocr = runCatching { Ocr.image(fs, node) }.getOrDefault("")
        if (wordRegex.findAll(ocr).count() >= 6) {
            val text = fromText(ocr, null)
            return FileSummary(text.title, text.keywords, facts + "Enthält Text (per Texterkennung gelesen)")
        }
        return FileSummary(null, emptyList(), facts)
    }

    /** City and country for photo coordinates (Android location service). */
    @Suppress("DEPRECATION")
    private fun place(context: Context, lat: Double, lon: Double): String? = runCatching {
        if (!Geocoder.isPresent()) return null
        val a = Geocoder(context, Locale.GERMAN).getFromLocation(lat, lon, 1)?.firstOrNull() ?: return null
        listOfNotNull(a.locality ?: a.subAdminArea, a.countryName).distinct().joinToString(", ").ifEmpty { null }
    }.getOrNull()

    private fun media(context: Context, node: Node): FileSummary {
        val r = MediaMetadataRetriever()
        try {
            when (node) {
                is LocalNode -> r.setDataSource(node.file.absolutePath)
                is SafNode -> r.setDataSource(context, node.uri)
            }
            fun meta(key: Int) = r.extractMetadata(key)?.trim()?.takeIf { it.isNotEmpty() }
            val video = node.mimeType.startsWith("video/") || meta(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            val duration = meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { clock(it) }
            val facts = ArrayList<String>()
            val res = if (video) {
                val w = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                val h = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                if (w != null && h != null) "$w × $h" else null
            } else null
            facts += listOfNotNull(if (video) "Video" else "Audio", duration, res).joinToString(" · ")
            meta(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.let { facts += "Interpret: $it" }
            meta(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.let { facts += "Album: $it" }
            meta(MediaMetadataRetriever.METADATA_KEY_GENRE)?.let { facts += "Genre: $it" }
            meta(MediaMetadataRetriever.METADATA_KEY_YEAR)?.let { facts += "Jahr: $it" }
            meta(MediaMetadataRetriever.METADATA_KEY_DATE)?.takeIf { video }?.let { raw ->
                runCatching {
                    val date = java.text.SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.US).parse(raw.take(15))
                    facts += "Aufgenommen: " + java.text.SimpleDateFormat("d. MMMM yyyy", Locale.GERMAN).format(date!!)
                }
            }
            return FileSummary(meta(MediaMetadataRetriever.METADATA_KEY_TITLE), emptyList(), facts)
        } finally {
            runCatching { r.release() }
        }
    }

    private fun clock(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }

    private fun apk(context: Context, fs: FileSystem, node: Node): FileSummary? {
        val details = FileInfo.details(context, fs, node).toMap()
        val app = details["App"] ?: return null
        return FileSummary(app, emptyList(), listOfNotNull("Android-App", details["Version"]?.let { "Version $it" }, details["Paket"]))
    }

    private fun archive(context: Context, fs: FileSystem, node: Node): FileSummary {
        if (node !is LocalNode && node.size > 200L * 1024 * 1024) {
            return FileSummary(null, emptyList(), listOf("Archiv · zu groß für eine Kurzinfo"))
        }
        val listing = try {
            ArchiveBrowser.open(fs, node, context.cacheDir, null)
        } catch (e: PasswordRequired) {
            return FileSummary(null, emptyList(), listOf("Archiv · mit Passwort geschützt"))
        }
        try {
            val files = listing.entries.filter { !it.isDirectory }
            val groups = files.groupingBy { kindOf(it.name) }.eachCount().entries.sortedByDescending { it.value }
            val content = groups.take(4).joinToString(", ") { (kind, n) -> "$n ${if (n == 1) kind.first else kind.second}" }
            val tops = listing.list("").map { it.name }.take(3)
            val total = files.sumOf { it.size.coerceAtLeast(0) }
            val facts = ArrayList<String>()
            facts += "Archiv · ${files.size} ${if (files.size == 1) "Datei" else "Dateien"}" + (if (total > 0) " · entpackt ${sizeText(total)}" else "")
            if (content.isNotEmpty()) facts += "Enthält: $content"
            if (tops.isNotEmpty()) facts += "Oberste Ebene: " + tops.joinToString(", ") + (if (listing.list("").size > 3) " …" else "")
            return FileSummary(null, emptyList(), facts)
        } finally {
            listing.close()
        }
    }

    private fun kindOf(name: String): Pair<String, String> {
        val mime = Node.mimeFromName(name)
        val ext = name.substringAfterLast('.', "").lowercase()
        return when {
            mime.startsWith("image/") -> "Bild" to "Bilder"
            mime.startsWith("video/") -> "Video" to "Videos"
            mime.startsWith("audio/") -> "Audiodatei" to "Audiodateien"
            ext == "pdf" -> "PDF" to "PDFs"
            ext in setOf("doc", "docx", "odt", "rtf", "txt", "md") -> "Dokument" to "Dokumente"
            ext in setOf("xls", "xlsx", "ods", "csv") -> "Tabelle" to "Tabellen"
            else -> "andere Datei" to "andere Dateien"
        }
    }

    private fun sizeText(bytes: Long): String {
        val units = listOf("B", "KB", "MB", "GB", "TB")
        var v = bytes.toDouble()
        var i = 0
        while (v >= 1024 && i < units.lastIndex) {
            v /= 1024; i++
        }
        return if (i == 0) "$bytes B" else "%.1f %s".format(Locale.GERMAN, v, units[i])
    }
}

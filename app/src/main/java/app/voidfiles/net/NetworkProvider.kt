package app.voidfiles.net

import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.ProxyFileDescriptorCallback
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.system.ErrnoException
import android.system.OsConstants
import android.webkit.MimeTypeMap
import java.io.FileNotFoundException
import java.io.InputStream

/**
 * Makes the saved network drives look like ordinary storage to Android: VOID Files then browses, copies,
 * renames and opens files on them exactly like on a cloud folder, and other apps can use them too.
 *
 * Document IDs are "<connection id>:<absolute path on the server>".
 */
class NetworkProvider : DocumentsProvider() {

    private val ctx: Context get() = context!!

    override fun onCreate(): Boolean = true

    // ------------------------------------------------------------------ ids

    private fun split(docId: String): Pair<String, String> {
        val i = docId.indexOf(':')
        if (i <= 0) throw FileNotFoundException(docId)
        return docId.substring(0, i) to NetPaths.normalize(docId.substring(i + 1))
    }

    private fun <T> net(docId: String, block: (NetClient, String) -> T): T {
        val (id, path) = split(docId)
        return try {
            NetPool.use(ctx, id) { block(it, path) }
        } catch (e: FileNotFoundException) {
            throw e
        } catch (e: Exception) {
            throw FileNotFoundException(e.message ?: e.javaClass.simpleName)
        }
    }

    private fun mimeOf(name: String, dir: Boolean): String {
        if (dir) return Document.MIME_TYPE_DIR
        val ext = name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    private fun addRow(cursor: MatrixCursor, docId: String, entry: NetEntry) {
        val flags = if (entry.isDirectory) {
            Document.FLAG_DIR_SUPPORTS_CREATE or Document.FLAG_SUPPORTS_DELETE or Document.FLAG_SUPPORTS_RENAME
        } else {
            Document.FLAG_SUPPORTS_WRITE or Document.FLAG_SUPPORTS_DELETE or Document.FLAG_SUPPORTS_RENAME
        }
        cursor.newRow()
            .add(Document.COLUMN_DOCUMENT_ID, docId)
            .add(Document.COLUMN_DISPLAY_NAME, entry.name)
            .add(Document.COLUMN_MIME_TYPE, mimeOf(entry.name, entry.isDirectory))
            .add(Document.COLUMN_SIZE, if (entry.isDirectory) null else entry.size)
            .add(Document.COLUMN_LAST_MODIFIED, entry.modified.takeIf { it > 0 })
            .add(Document.COLUMN_FLAGS, flags)
    }

    // ------------------------------------------------------------------ queries

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val cursor = MatrixCursor(projection ?: ROOT_COLUMNS)
        NetStore(ctx).all().forEach { c ->
            cursor.newRow()
                .add(Root.COLUMN_ROOT_ID, c.id)
                .add(Root.COLUMN_TITLE, c.name)
                .add(Root.COLUMN_SUMMARY, c.description)
                .add(Root.COLUMN_DOCUMENT_ID, "${c.id}:${c.path.ifBlank { "/" }}")
                .add(Root.COLUMN_FLAGS, Root.FLAG_SUPPORTS_CREATE or Root.FLAG_SUPPORTS_IS_CHILD)
                .add(Root.COLUMN_ICON, android.R.drawable.ic_menu_share)
        }
        return cursor
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val cursor = MatrixCursor(projection ?: DOC_COLUMNS)
        val entry = net(documentId) { client, path ->
            if (path == "/") NetEntry("/", true, 0, 0) else client.stat(path)
        } ?: throw FileNotFoundException(documentId)
        addRow(cursor, documentId, entry)
        return cursor
    }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor {
        val cursor = MatrixCursor(projection ?: DOC_COLUMNS)
        val (id, _) = split(parentDocumentId)
        net(parentDocumentId) { client, path ->
            client.list(path).forEach { addRow(cursor, "$id:${NetPaths.join(path, it.name)}", it) }
        }
        return cursor
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean = runCatching {
        val (pid, parent) = split(parentDocumentId)
        val (id, path) = split(documentId)
        pid == id && (parent == "/" || path == parent || path.startsWith("$parent/"))
    }.getOrDefault(false)

    override fun getDocumentType(documentId: String): String {
        val (_, path) = split(documentId)
        if (path == "/") return Document.MIME_TYPE_DIR
        val entry = net(documentId) { client, p -> client.stat(p) } ?: throw FileNotFoundException(documentId)
        return mimeOf(entry.name, entry.isDirectory)
    }

    // ------------------------------------------------------------------ changes

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        val (id, _) = split(parentDocumentId)
        return net(parentDocumentId) { client, parent ->
            val taken = client.list(parent).map { it.name }.toSet()
            var name = displayName
            var n = 1
            while (name in taken) {
                val base = displayName.substringBeforeLast('.', displayName)
                val ext = displayName.substringAfterLast('.', "").let { if (it.isEmpty() || it == displayName) "" else ".$it" }
                name = "$base (${n++})$ext"
            }
            val path = NetPaths.join(parent, name)
            if (mimeType == Document.MIME_TYPE_DIR) client.mkdir(path) else client.openWrite(path).close()
            "$id:$path"
        }
    }

    override fun deleteDocument(documentId: String) {
        net(documentId) { client, path ->
            val entry = client.stat(path) ?: throw FileNotFoundException(documentId)
            client.delete(path, entry.isDirectory)
        }
    }

    override fun renameDocument(documentId: String, displayName: String): String {
        val (id, _) = split(documentId)
        return net(documentId) { client, path ->
            val target = NetPaths.join(NetPaths.parent(path), displayName)
            client.rename(path, target)
            "$id:$target"
        }
    }

    // ------------------------------------------------------------------ files

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        val (id, path) = split(documentId)
        return if (mode.startsWith("r") && !mode.contains('w')) openRead(id, path) else openWrite(id, path)
    }

    /** Random access for viewers and players: the server is asked for exactly the part that is being read. */
    private fun openRead(id: String, path: String): ParcelFileDescriptor {
        val size = net("$id:$path") { client, p -> client.stat(p) }?.size ?: throw FileNotFoundException(path)
        val storage = ctx.getSystemService(StorageManager::class.java)
        val thread = HandlerThread("net-read").apply { start() }
        val callback = object : ProxyFileDescriptorCallback() {
            var stream: InputStream? = null
            var position = -1L

            override fun onGetSize(): Long = size

            override fun onRead(offset: Long, length: Int, data: ByteArray): Int = try {
                if (stream == null || position != offset) {
                    stream?.let { runCatching { it.close() } }
                    stream = NetPool.use(ctx, id) { it.openRead(path, offset) }
                    position = offset
                }
                var read = 0
                while (read < length) {
                    val n = stream!!.read(data, read, length - read)
                    if (n < 0) break
                    read += n
                }
                position += read
                read
            } catch (e: Exception) {
                stream?.let { runCatching { it.close() } }
                stream = null
                throw ErrnoException("read", OsConstants.EIO)
            }

            override fun onRelease() {
                stream?.let { runCatching { it.close() } }
                stream = null
                thread.quitSafely()
            }
        }
        return storage.openProxyFileDescriptor(ParcelFileDescriptor.MODE_READ_ONLY, callback, Handler(thread.looper))
    }

    /** Uploads everything written to the returned descriptor; errors are reported back to the writer. */
    private fun openWrite(id: String, path: String): ParcelFileDescriptor {
        val (read, write) = ParcelFileDescriptor.createReliablePipe()
        Thread({
            try {
                ParcelFileDescriptor.AutoCloseInputStream(read).use { input ->
                    NetPool.use(ctx, id) { it.openWrite(path) }.use { out -> input.copyTo(out, 256 * 1024) }
                }
            } catch (e: Exception) {
                runCatching { read.closeWithError(e.message ?: "Upload fehlgeschlagen") }
            }
        }, "net-write").start()
        return write
    }

    companion object {
        private val ROOT_COLUMNS = arrayOf(
            Root.COLUMN_ROOT_ID, Root.COLUMN_TITLE, Root.COLUMN_SUMMARY, Root.COLUMN_DOCUMENT_ID, Root.COLUMN_FLAGS, Root.COLUMN_ICON,
        )
        private val DOC_COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_FLAGS,
        )

        fun authority(context: Context) = context.packageName + ".network"

        fun treeUri(context: Context, connId: String, path: String): Uri =
            DocumentsContract.buildTreeDocumentUri(authority(context), "$connId:${NetPaths.normalize(path)}")

        fun notifyRootsChanged(context: Context) {
            context.contentResolver.notifyChange(DocumentsContract.buildRootsUri(authority(context)), null)
        }
    }
}

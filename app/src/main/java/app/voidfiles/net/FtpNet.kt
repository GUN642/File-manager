package app.voidfiles.net

import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.FTPSClient
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Duration

/** FTP and FTPS (explicit TLS). Transfers use their own connection, so browsing keeps working meanwhile. */
class FtpNet(private val conn: NetConnection, private val secure: Boolean) : NetClient {
    private val main = connect()

    private fun connect(): FTPClient {
        val c = if (secure) FTPSClient(false) else FTPClient()
        c.controlEncoding = "UTF-8"
        c.connectTimeout = 15_000
        c.setDataTimeout(Duration.ofSeconds(60))
        c.connect(conn.host, conn.port)
        if (!FTPReply.isPositiveCompletion(c.replyCode)) {
            runCatching { c.disconnect() }
            throw IOException("Server antwortet nicht: ${c.replyString?.trim()}")
        }
        val user = conn.user.ifBlank { "anonymous" }
        val password = if (conn.user.isBlank()) "anonymous@" else conn.password
        if (!c.login(user, password)) {
            runCatching { c.disconnect() }
            throw IOException("Anmeldung fehlgeschlagen")
        }
        if (c is FTPSClient) {
            c.execPBSZ(0)
            c.execPROT("P")
        }
        c.enterLocalPassiveMode()
        c.setFileType(FTP.BINARY_FILE_TYPE)
        return c
    }

    private fun check(ok: Boolean, what: String) {
        if (!ok) throw IOException("$what: ${main.replyString?.trim()}")
    }

    override val isAlive: Boolean
        get() = synchronized(main) { main.isConnected && runCatching { main.sendNoOp() }.getOrDefault(false) }

    override fun home(): String = synchronized(main) { main.printWorkingDirectory() ?: "/" }

    override fun list(path: String): List<NetEntry> = synchronized(main) {
        main.listFiles(path).filterNotNull().filter { it.name != "." && it.name != ".." }.map {
            NetEntry(it.name.substringAfterLast('/'), it.isDirectory, it.size.coerceAtLeast(0), it.timestamp?.timeInMillis ?: 0L)
        }
    }

    override fun stat(path: String): NetEntry? {
        if (path == "/" || path.isEmpty()) return NetEntry("/", true, 0, 0)
        val name = NetPaths.name(path)
        return list(NetPaths.parent(path)).firstOrNull { it.name == name }
    }

    override fun openRead(path: String, offset: Long): InputStream {
        val c = connect()
        c.restartOffset = offset
        val input = c.retrieveFileStream(path) ?: run {
            val reply = c.replyString?.trim()
            runCatching { c.disconnect() }
            throw IOException("Kann nicht lesen: $reply")
        }
        return object : FilterInputStream(input) {
            override fun close() {
                runCatching { super.close() }
                runCatching { c.completePendingCommand() }
                runCatching { c.logout() }
                runCatching { c.disconnect() }
            }
        }
    }

    override fun openWrite(path: String): OutputStream {
        val c = connect()
        val output = c.storeFileStream(path) ?: run {
            val reply = c.replyString?.trim()
            runCatching { c.disconnect() }
            throw IOException("Kann nicht schreiben: $reply")
        }
        return object : FilterOutputStream(output) {
            override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
            override fun close() {
                try {
                    super.close()
                    if (!c.completePendingCommand()) throw IOException("Hochladen fehlgeschlagen: ${c.replyString?.trim()}")
                } finally {
                    runCatching { c.logout() }
                    runCatching { c.disconnect() }
                }
            }
        }
    }

    override fun mkdir(path: String) = synchronized(main) { check(main.makeDirectory(path), "Ordner anlegen") }

    override fun delete(path: String, isDirectory: Boolean) {
        if (!isDirectory) {
            synchronized(main) { check(main.deleteFile(path), "Löschen") }
            return
        }
        list(path).forEach { delete(NetPaths.join(path, it.name), it.isDirectory) }
        synchronized(main) { check(main.removeDirectory(path), "Ordner löschen") }
    }

    override fun rename(from: String, to: String) = synchronized(main) { check(main.rename(from, to), "Umbenennen") }

    override fun close() {
        runCatching { main.logout() }
        runCatching { main.disconnect() }
    }
}

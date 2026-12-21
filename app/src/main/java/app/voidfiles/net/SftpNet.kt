package app.voidfiles.net

import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import java.io.File
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * SFTP over SSH (Linux servers, Raspberry Pi, many NAS). A server's key is remembered on first contact and must
 * stay the same afterwards (protection against a man in the middle).
 */
class SftpNet(conn: NetConnection, knownHosts: File) : NetClient {
    private val session = JSch().run {
        if (!knownHosts.exists()) knownHosts.createNewFile()
        setKnownHosts(knownHosts.absolutePath)
        getSession(conn.user, conn.host, conn.port).apply {
            setPassword(conn.password)
            setConfig("StrictHostKeyChecking", "accept-new")
            setConfig("PreferredAuthentications", "password,keyboard-interactive")
            setServerAliveInterval(30_000)
            connect(20_000)
        }
    }
    private val sftp = (session.openChannel("sftp") as ChannelSftp).apply { connect(15_000) }

    override val isAlive: Boolean get() = session.isConnected && sftp.isConnected

    override fun home(): String = synchronized(sftp) { sftp.home }

    override fun list(path: String): List<NetEntry> = synchronized(sftp) {
        sftp.ls(path).filterIsInstance<ChannelSftp.LsEntry>()
            .filter { it.filename != "." && it.filename != ".." }
            .map { NetEntry(it.filename, it.attrs.isDir, it.attrs.size, it.attrs.mTime * 1000L) }
    }

    override fun stat(path: String): NetEntry? = runCatching {
        val a = synchronized(sftp) { sftp.stat(path) }
        NetEntry(NetPaths.name(path).ifEmpty { "/" }, a.isDir, a.size, a.mTime * 1000L)
    }.getOrNull()

    /** Transfers get their own channel on the same SSH connection. */
    private fun channel(): ChannelSftp = (session.openChannel("sftp") as ChannelSftp).apply { connect(15_000) }

    override fun openRead(path: String, offset: Long): InputStream {
        val ch = channel()
        val input = ch.get(path, null, offset)
        return object : FilterInputStream(input) {
            override fun close() {
                runCatching { super.close() }
                ch.disconnect()
            }
        }
    }

    override fun openWrite(path: String): OutputStream {
        val ch = channel()
        val output = ch.put(path, ChannelSftp.OVERWRITE)
        return object : FilterOutputStream(output) {
            override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
            override fun close() {
                try {
                    super.close()
                } finally {
                    ch.disconnect()
                }
            }
        }
    }

    override fun mkdir(path: String) = synchronized(sftp) { sftp.mkdir(path) }

    override fun delete(path: String, isDirectory: Boolean) {
        if (!isDirectory) {
            synchronized(sftp) { sftp.rm(path) }
            return
        }
        list(path).forEach { delete(NetPaths.join(path, it.name), it.isDirectory) }
        synchronized(sftp) { sftp.rmdir(path) }
    }

    override fun rename(from: String, to: String) = synchronized(sftp) { sftp.rename(from, to) }

    override fun close() {
        runCatching { sftp.disconnect() }
        runCatching { session.disconnect() }
    }
}

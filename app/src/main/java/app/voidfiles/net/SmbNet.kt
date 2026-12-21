package app.voidfiles.net

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.protocol.commons.EnumWithValue
import com.hierynomus.security.bc.BCSecurityProvider
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.EnumSet
import java.util.concurrent.TimeUnit

/** Windows shares and most NAS boxes (Synology, QNAP, FRITZ!Box …). */
class SmbNet(conn: NetConnection) : NetClient {
    private val client = SMBClient(
        SmbConfig.builder()
            .withSecurityProvider(BCSecurityProvider())
            .withTimeout(30, TimeUnit.SECONDS)
            .withSoTimeout(60, TimeUnit.SECONDS)
            .build(),
    )
    private val connection = client.connect(conn.host, conn.port)
    private val session = connection.authenticate(
        if (conn.user.isBlank()) {
            AuthenticationContext.guest()
        } else {
            // "DOMAIN\user" or just "user".
            val domain = conn.user.substringBefore('\\', "")
            val user = conn.user.substringAfter('\\')
            AuthenticationContext(user, conn.password.toCharArray(), domain.ifEmpty { null })
        },
    )
    private val share: DiskShare = (session.connectShare(conn.share.trim('/', '\\')) as? DiskShare)
        ?: throw IOException("\"${conn.share}\" ist keine Dateifreigabe")

    override val isAlive: Boolean get() = runCatching { connection.isConnected }.getOrDefault(false)

    private fun p(path: String) = path.trim('/').replace('/', '\\')

    override fun home() = "/"

    override fun list(path: String): List<NetEntry> = share.list(p(path))
        .filter { it.fileName != "." && it.fileName != ".." }
        .map {
            NetEntry(
                it.fileName,
                EnumWithValue.EnumUtils.isSet(it.fileAttributes, FileAttributes.FILE_ATTRIBUTE_DIRECTORY),
                it.endOfFile,
                it.lastWriteTime.toEpochMillis(),
            )
        }

    override fun stat(path: String): NetEntry? {
        if (p(path).isEmpty()) return NetEntry("/", true, 0, 0)
        return runCatching {
            val info = share.getFileInformation(p(path))
            NetEntry(
                NetPaths.name(path),
                info.standardInformation.isDirectory,
                info.standardInformation.endOfFile,
                info.basicInformation.lastWriteTime.toEpochMillis(),
            )
        }.getOrNull()
    }

    override fun openRead(path: String, offset: Long): InputStream {
        val file = share.openFile(
            p(path), EnumSet.of(AccessMask.GENERIC_READ), null, SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null,
        )
        return object : InputStream() {
            private var pos = offset
            private val one = ByteArray(1)
            override fun read(): Int = if (read(one, 0, 1) <= 0) -1 else one[0].toInt() and 0xFF
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (len == 0) return 0
                val n = file.read(b, pos, off, len)
                if (n <= 0) return -1
                pos += n
                return n
            }
            override fun close() = file.close()
        }
    }

    override fun openWrite(path: String): OutputStream {
        val file = share.openFile(
            p(path), EnumSet.of(AccessMask.GENERIC_WRITE), EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),
            SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OVERWRITE_IF, null,
        )
        val out = file.outputStream
        return object : OutputStream() {
            override fun write(b: Int) = out.write(b)
            override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
            override fun flush() = out.flush()
            override fun close() {
                try {
                    out.close()
                } finally {
                    file.close()
                }
            }
        }
    }

    override fun mkdir(path: String) = share.mkdir(p(path))

    override fun delete(path: String, isDirectory: Boolean) {
        if (isDirectory) share.rmdir(p(path), true) else share.rm(p(path))
    }

    override fun rename(from: String, to: String) {
        share.open(
            p(from), EnumSet.of(AccessMask.DELETE, AccessMask.GENERIC_READ), null, SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN, null,
        ).use { it.rename(p(to)) }
    }

    override fun close() {
        runCatching { share.close() }
        runCatching { session.close() }
        runCatching { connection.close() }
        runCatching { client.close() }
    }
}

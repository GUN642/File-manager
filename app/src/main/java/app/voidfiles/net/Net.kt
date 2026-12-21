package app.voidfiles.net

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class NetType(val label: String, val defaultPort: Int) {
    SMB("SMB (Windows, NAS)", 445),
    FTP("FTP", 21),
    FTPS("FTPS (verschlüsselt)", 21),
    SFTP("SFTP (SSH)", 22),
}

/** A saved network drive. [path] is the folder to start in ("" = the server's default). */
data class NetConnection(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val type: NetType,
    val host: String,
    val port: Int,
    val share: String = "",
    val user: String = "",
    val password: String = "",
    val path: String = "",
) {
    val description: String
        get() = buildString {
            if (user.isNotBlank()) append(user).append('@')
            append(host)
            if (port != type.defaultPort) append(':').append(port)
            if (type == NetType.SMB && share.isNotBlank()) append('/').append(share)
        }
}

data class NetEntry(val name: String, val isDirectory: Boolean, val size: Long, val modified: Long)

/** One protocol (SMB, FTP, SFTP). Paths always start with "/" and use "/" as separator. */
interface NetClient : Closeable {
    val isAlive: Boolean
    fun home(): String
    fun list(path: String): List<NetEntry>
    fun stat(path: String): NetEntry?

    /** Reads from [offset]; the caller closes the stream. */
    fun openRead(path: String, offset: Long): InputStream

    /** Creates or overwrites the file; it is complete once the stream is closed. */
    fun openWrite(path: String): OutputStream
    fun mkdir(path: String)
    fun delete(path: String, isDirectory: Boolean)
    fun rename(from: String, to: String)
}

object NetPaths {
    fun join(parent: String, name: String) = if (parent.endsWith("/")) parent + name else "$parent/$name"
    fun parent(path: String): String = path.trimEnd('/').substringBeforeLast('/', "").ifEmpty { "/" }
    fun name(path: String): String = path.trimEnd('/').substringAfterLast('/')
    fun normalize(path: String): String = "/" + path.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }.joinToString("/")
}

/** Saved connections in the app's private storage; passwords are encrypted with a key from the Android Keystore. */
class NetStore(context: Context) {
    private val file = File(context.filesDir, "network.json")

    @Synchronized
    fun all(): List<NetConnection> = runCatching {
        if (!file.exists()) return emptyList()
        val array = JSONArray(file.readText())
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            NetConnection(
                id = o.getString("id"),
                name = o.getString("name"),
                type = NetType.valueOf(o.getString("type")),
                host = o.getString("host"),
                port = o.getInt("port"),
                share = o.optString("share"),
                user = o.optString("user"),
                password = decrypt(o.optString("password")),
                path = o.optString("path"),
            )
        }
    }.getOrDefault(emptyList())

    fun get(id: String): NetConnection? = all().firstOrNull { it.id == id }

    @Synchronized
    fun save(conn: NetConnection) = write(all().filterNot { it.id == conn.id } + conn)

    @Synchronized
    fun remove(id: String) = write(all().filterNot { it.id == id })

    private fun write(list: List<NetConnection>) {
        val array = JSONArray()
        list.forEach { c ->
            array.put(
                JSONObject()
                    .put("id", c.id).put("name", c.name).put("type", c.type.name).put("host", c.host).put("port", c.port)
                    .put("share", c.share).put("user", c.user).put("password", encrypt(c.password)).put("path", c.path),
            )
        }
        file.writeText(array.toString())
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val data = cipher.doFinal(plain.toByteArray())
        return Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(data, Base64.NO_WRAP)
    }

    /** Empty when the key is gone (e.g. after restoring a backup on another phone): the password must be entered again. */
    private fun decrypt(stored: String): String = runCatching {
        if (stored.isEmpty()) return ""
        val (iv, data) = stored.split(':', limit = 2)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        String(cipher.doFinal(Base64.decode(data, Base64.NO_WRAP)))
    }.getOrDefault("")

    private companion object {
        const val ALIAS = "voidfiles_network"
    }
}

/** Keeps one open connection per saved drive and reconnects when it dropped. */
object NetPool {
    private val clients = HashMap<String, NetClient>()

    fun create(context: Context, conn: NetConnection): NetClient = when (conn.type) {
        NetType.SMB -> SmbNet(conn)
        NetType.FTP -> FtpNet(conn, secure = false)
        NetType.FTPS -> FtpNet(conn, secure = true)
        NetType.SFTP -> SftpNet(conn, File(context.filesDir, "known_hosts"))
    }

    private fun client(context: Context, id: String): NetClient = synchronized(this) {
        clients[id]?.takeIf { it.isAlive }?.let { return it }
        clients.remove(id)?.let { runCatching { it.close() } }
        val conn = NetStore(context).get(id) ?: throw java.io.FileNotFoundException("Netzlaufwerk nicht gefunden")
        create(context, conn).also { clients[id] = it }
    }

    /** Runs [block] with the drive's connection; a dropped connection is opened again once. */
    fun <T> use(context: Context, id: String, block: (NetClient) -> T): T = try {
        block(client(context, id))
    } catch (e: java.io.FileNotFoundException) {
        throw e
    } catch (e: Exception) {
        drop(id)
        block(client(context, id))
    }

    fun drop(id: String) = synchronized(this) {
        clients.remove(id)?.let { runCatching { it.close() } }
        Unit
    }
}

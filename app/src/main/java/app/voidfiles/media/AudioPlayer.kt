package app.voidfiles.media

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.voidfiles.data.LocalNode
import app.voidfiles.data.Node
import app.voidfiles.data.SafNode
import com.google.common.util.concurrent.ListenableFuture

/** App-side handle on [PlaybackService]: starts playlists and exposes the state for the mini player. */
class AudioPlayer(context: Context) {
    private val app = context.applicationContext
    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var pending: (() -> Unit)? = null

    var title by mutableStateOf<String?>(null)
        private set
    var subtitle by mutableStateOf("")
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var hasNext by mutableStateOf(false)
        private set
    var hasPrevious by mutableStateOf(false)
        private set

    val position: Long get() = controller?.currentPosition ?: 0L
    val duration: Long get() = controller?.duration?.takeIf { it > 0 } ?: 0L

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = sync(player)
    }

    private fun sync(p: Player) {
        val meta = p.mediaMetadata
        title = if (p.mediaItemCount == 0) null else meta.title?.toString() ?: "Audio"
        subtitle = meta.artist?.toString().orEmpty()
        isPlaying = p.isPlaying
        hasNext = p.hasNextMediaItem()
        hasPrevious = p.hasPreviousMediaItem()
    }

    private fun connect(then: () -> Unit) {
        controller?.let { then(); return }
        pending = then
        if (future != null) return
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val f = MediaController.Builder(app, token).buildAsync()
        future = f
        f.addListener({
            val c = runCatching { f.get() }.getOrNull() ?: run {
                future = null; return@addListener
            }
            controller = c
            c.addListener(listener)
            sync(c)
            pending?.invoke()
            pending = null
        }, ContextCompat.getMainExecutor(app))
    }

    /** Re-attaches to a session that is still playing (e.g. after the app was reopened). */
    fun reconnect() = connect {}

    private fun uriOf(node: Node): Uri = when (node) {
        is LocalNode -> Uri.fromFile(node.file)
        is SafNode -> node.uri
    }

    /** Plays [files] (a folder's audio files) starting with [start]. */
    fun play(files: List<Node>, start: Node) {
        val items = files.map { n ->
            MediaItem.Builder()
                .setMediaId(n.id)
                .setUri(uriOf(n))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(n.name.substringBeforeLast('.'))
                        .setArtist((n as? LocalNode)?.file?.parentFile?.name ?: "VOID Files")
                        .build(),
                )
                .build()
        }
        val index = files.indexOfFirst { it.id == start.id }.coerceAtLeast(0)
        connect {
            controller?.run {
                setMediaItems(items, index, 0L)
                prepare()
                play()
            }
        }
    }

    fun toggle() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
    }

    fun next() {
        controller?.seekToNextMediaItem()
    }

    fun previous() {
        controller?.seekToPreviousMediaItem()
    }

    fun seekTo(ms: Long) {
        controller?.seekTo(ms)
    }

    /** Stops playback and removes the notification. */
    fun stop() {
        controller?.run {
            stop()
            clearMediaItems()
        }
        title = null
        isPlaying = false
    }

    fun release() {
        controller?.removeListener(listener)
        future?.let { MediaController.releaseFuture(it) }
        future = null
        controller = null
    }
}

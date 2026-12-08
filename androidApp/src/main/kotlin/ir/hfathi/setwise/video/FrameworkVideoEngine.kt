package ir.hfathi.setwise.video

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface

/** The only framework boundary doubled by adapter tests; actual playback uses MediaPlayer. */
internal interface AndroidVideoEngine {
    interface Listener {
        fun onPrepared()
        fun onCompleted()
        fun onSeekComplete()
        fun onError(unsupported: Boolean)
        fun onFrameRendered()
    }
    var listener: Listener?
    val durationMs: Long
    val positionMs: Long
    val isPlaying: Boolean
    fun prepare(url: String)
    fun start()
    fun pause()
    fun seekTo(positionMs: Long)
    fun setSurface(surface: Surface?)
    fun release()
}

internal class FrameworkVideoEngine : AndroidVideoEngine {
    private val player = MediaPlayer()
    override var listener: AndroidVideoEngine.Listener? = null
    override val durationMs get() = player.duration.toLong()
    override val positionMs get() = player.currentPosition.toLong()
    override val isPlaying get() = player.isPlaying

    init {
        player.setAudioAttributes(AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
        player.setOnPreparedListener { listener?.onPrepared() }
        player.setOnCompletionListener { listener?.onCompleted() }
        player.setOnSeekCompleteListener { listener?.onSeekComplete() }
        player.setOnErrorListener { _, what, extra ->
            listener?.onError(what == MediaPlayer.MEDIA_ERROR_UNSUPPORTED ||
                extra == MediaPlayer.MEDIA_ERROR_UNSUPPORTED || extra == MediaPlayer.MEDIA_ERROR_MALFORMED)
            true
        }
        player.setOnInfoListener { _, what, _ ->
            if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) listener?.onFrameRendered()
            true
        }
    }

    override fun prepare(url: String) { player.setDataSource(url); player.prepareAsync() }
    override fun start() = player.start()
    override fun pause() = player.pause()
    override fun seekTo(positionMs: Long) {
        if (Build.VERSION.SDK_INT >= 26) player.seekTo(positionMs, MediaPlayer.SEEK_CLOSEST)
        else {
            @Suppress("DEPRECATION")
            player.seekTo(positionMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        }
    }
    override fun setSurface(surface: Surface?) = player.setSurface(surface)
    override fun release() { listener = null; player.release() }
}

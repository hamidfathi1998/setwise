package ir.hfathi.setwise.video

import java.awt.EventQueue
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.JComponent
import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import javafx.geometry.NodeOrientation
import javafx.scene.Scene
import javafx.scene.layout.StackPane
import javafx.scene.media.Media
import javafx.scene.media.MediaException
import javafx.scene.media.MediaPlayer
import javafx.scene.media.MediaView
import javafx.scene.paint.Color
import javafx.util.Duration

internal interface DesktopVideoEngine {
    interface Listener {
        fun onReady(durationMs: Long)
        fun onPosition(positionMs: Long)
        fun onEnded()
        fun onFailure(failure: VideoFailure)
    }
    var listener: Listener?
    val component: JComponent
    fun prepare(url: String)
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun release()
}

/** Native objects stay on the FX thread; immutable callback values return to Swing. */
internal class JavaFxVideoEngine : DesktopVideoEngine {
    @Volatile override var listener: DesktopVideoEngine.Listener? = null
    override val component = JFXPanel().apply {
        background = java.awt.Color.BLACK
        isFocusable = false
    }
    private val released = AtomicBoolean(false)
    private var player: MediaPlayer? = null

    init { JavaFxVideoRuntime.started() }

    private fun notify(action: (DesktopVideoEngine.Listener) -> Unit) {
        EventQueue.invokeLater { if (!released.get()) listener?.let(action) }
    }

    private fun fx(action: () -> Unit) {
        Platform.runLater { if (!released.get()) action() }
    }

    private fun report(error: MediaException) {
        val failure = when (error.type) {
            MediaException.Type.MEDIA_UNSUPPORTED, MediaException.Type.MEDIA_CORRUPTED,
            MediaException.Type.OPERATION_UNSUPPORTED -> VideoFailure.UnsupportedMedia
            else -> VideoFailure.Unavailable
        }
        notify { it.onFailure(failure) }
    }

    override fun prepare(url: String) = fx {
        try {
            val media = Media(url)
            if (released.get()) return@fx
            media.setOnError { media.error?.let(::report) }
            media.error?.let { report(it); return@fx }
            val native = MediaPlayer(media)
            player = native
            if (released.get()) { native.dispose(); player = null; return@fx }
            native.isAutoPlay = false
            native.setOnError { native.error?.let(::report) }
            native.setOnHalted { notify { it.onFailure(VideoFailure.Unavailable) } }
            native.setOnReady {
                val duration = native.totalDuration.toMillis()
                if (!duration.isFinite() || duration <= 0 || duration >= Long.MAX_VALUE.toDouble()) {
                    notify { it.onFailure(VideoFailure.UnsupportedMedia) }
                } else notify { it.onReady(duration.toLong()) }
            }
            native.currentTimeProperty().addListener { _, _, position ->
                val ms = position.toMillis()
                if (ms.isFinite()) notify { it.onPosition(ms.coerceAtLeast(0.0).toLong()) }
            }
            native.setOnEndOfMedia { notify { it.onEnded() } }
            val view = MediaView(native).apply {
                isPreserveRatio = true
                nodeOrientation = NodeOrientation.LEFT_TO_RIGHT
                isFocusTraversable = false
                setOnError { event -> report(event.mediaError) }
            }
            val root = StackPane(view).apply { nodeOrientation = NodeOrientation.LEFT_TO_RIGHT }
            view.fitWidthProperty().bind(root.widthProperty())
            view.fitHeightProperty().bind(root.heightProperty())
            component.scene = Scene(root, 640.0, 360.0, Color.BLACK)
            native.error?.let(::report)
        } catch (error: MediaException) { report(error) }
        catch (_: IllegalArgumentException) { notify { it.onFailure(VideoFailure.UnsupportedMedia) } }
        catch (_: LinkageError) { notify { it.onFailure(VideoFailure.Unavailable) } }
    }

    override fun play() = fx { player?.play() }
    override fun pause() = fx { player?.pause() }
    override fun seekTo(positionMs: Long) = fx { player?.seek(Duration.millis(positionMs.toDouble())) }

    override fun release() {
        if (!released.compareAndSet(false, true)) return
        listener = null
        Platform.runLater {
            player?.dispose()
            player = null
            component.scene = null
        }
    }
}

/** Leaving a lab keeps the toolkit available; closing the application shuts it down. */
object JavaFxVideoRuntime {
    private val initialized = AtomicBoolean(false)
    internal fun started() {
        initialized.set(true)
        Platform.runLater { Platform.setImplicitExit(false) }
    }
    fun shutdown() {
        if (initialized.compareAndSet(true, false)) Platform.runLater { Platform.exit() }
    }
}

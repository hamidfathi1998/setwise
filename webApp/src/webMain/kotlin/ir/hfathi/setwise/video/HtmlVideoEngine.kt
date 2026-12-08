@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package ir.hfathi.setwise.video

import kotlinx.browser.document
import org.w3c.dom.HTMLVideoElement
import org.w3c.dom.events.Event

/** A fresh HTMLMediaElement per source prevents queued old events from contaminating a new source. */
internal class HtmlVideoEngine : WebVideoEngine {
    override val element = (document.createElement("video") as HTMLVideoElement).apply {
        autoplay = false
        controls = false // Localized shared controls, independent of the browser UI language/theme.
        loop = false
        preload = "metadata"
        crossOrigin = "anonymous" // Require CORS; never send cross-origin cookies.
        setAttribute("playsinline", "")
        setAttribute("referrerpolicy", "no-referrer")
        setAttribute("dir", "ltr")
        setAttribute("tabindex", "-1")
        style.width = "100%"
        style.height = "100%"
        style.setProperty("object-fit", "contain")
        style.setProperty("transform", "none")
        style.backgroundColor = "black"
    }
    override var listener: WebVideoEngine.Listener? = null
    private var released = false
    private val callbacks = mutableListOf<Pair<String, (Event) -> Unit>>()

    init {
        listen("loadedmetadata") {
            val duration = element.duration
            listener?.onReady(if (duration.isFinite() && duration > 0) (duration * 1_000).toLong() else 0)
        }
        listen("timeupdate") { publishPosition() }
        listen("seeked") { publishPosition() }
        listen("playing") { listener?.onPlaying() }
        // At natural completion browsers queue pause before ended. Preserve Playing
        // until ended, and ignore a queued pause if a newer play already resumed.
        listen("pause") { if (element.paused && !element.ended) listener?.onPaused() }
        listen("ended") { listener?.onEnded() }
        listen("error") { listener?.onFailure(mediaFailure()) }
    }

    private fun listen(name: String, callback: (Event) -> Unit) {
        callbacks.add(name to callback)
        element.addEventListener(name, callback)
    }

    private fun publishPosition() {
        val seconds = element.currentTime
        if (seconds.isFinite()) listener?.onPosition((seconds * 1_000).toLong(), element.seeking)
    }

    private fun mediaFailure(): VideoFailure = when (element.error?.code?.toInt()) {
        3, 4 -> VideoFailure.UnsupportedMedia
        else -> VideoFailure.Unavailable
    }

    override fun prepare(url: String) { element.src = url; element.load() }
    override fun play(onRejected: (VideoFailure) -> Unit) {
        element.play().catch<Nothing?> {
            if (!released) onRejected(if (element.error == null) VideoFailure.PlaybackDenied else mediaFailure())
            null
        }
    }
    override fun pause() { element.pause() }
    override fun seekTo(positionMs: Long) { element.currentTime = positionMs / 1_000.0 }

    override fun release() {
        if (released) return
        released = true
        listener = null
        callbacks.forEach { (name, callback) -> element.removeEventListener(name, callback) }
        callbacks.clear()
        element.pause()
        element.removeAttribute("src")
        element.load() // Abort downloads and release the decoder, rather than merely removing the view.
        element.remove()
    }
}

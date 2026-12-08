package ir.hfathi.setwise.video

import kotlinx.coroutines.flow.StateFlow

/** A short-lived authorized URL. Never include it in state, diagnostics or analytics. */
class VideoSource private constructor(val url: String) {
    override fun toString(): String = "VideoSource(<redacted>)"

    companion object {
        /** Bounded HTTPS DNS/IPv4 input; IPv6/local files are not part of this spike. */
        fun parse(url: String): VideoSource? {
            if (!url.startsWith("https://", ignoreCase = true)) return null
            if (url.any { it.code !in 33..126 || it in "\\#<>\"`{}|^" }) return null
            if (Regex("%(?![0-9a-fA-F]{2})").containsMatchIn(url)) return null
            val authority = url.substring(8).substringBefore('/').substringBefore('?')
            val parts = authority.split(':')
            if (parts.size > 2) return null
            if (parts.size == 2) {
                val port = parts[1]
                if (port.isEmpty() || port.any { it !in '0'..'9' }) return null
                if (port.toIntOrNull() !in 1..65535) return null
            }
            val host = parts[0]
            if (host.length !in 1..253) return null
            if (!host.split('.').all { label ->
                label.length in 1..63 && label.first().isHostLetterOrDigit() &&
                    label.last().isHostLetterOrDigit() &&
                    label.all { it.isHostLetterOrDigit() || it == '-' }
            }) return null
            return VideoSource(url)
        }

        private fun Char.isHostLetterOrDigit(): Boolean =
            this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'
    }
}

enum class VideoPhase { Idle, Preparing, Playing, Paused, Ended, Error, Disposed }

/** Stable codes only: native error messages and signed URLs must not reach the UI. */
enum class VideoFailure { InvalidSource, Unavailable, UnsupportedMedia, PlaybackDenied }

data class VideoState(
    val phase: VideoPhase = VideoPhase.Idle,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val failure: VideoFailure? = null,
)

/**
 * Commands and state are confined to the UI thread by each adapter. Prepare never
 * autoplays. Disposed is terminal; navigation back creates a new owned player.
 * A new prepare supersedes the old one; adapters must discard stale callbacks.
 */
interface VideoPlayerPort {
    val state: StateFlow<VideoState>
    fun prepare(url: String)
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun retry()
    fun dispose()
}

/** Lifecycle events are explicit so UI ownership and native adapters share one rule. */
fun VideoPlayerPort.onBackground() = pause()
fun VideoPlayerPort.onNavigateAway() = dispose()

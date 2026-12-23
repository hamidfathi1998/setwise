package ir.hfathi.setwise.video

import ir.hfathi.setwise.resources.UiArgument
import ir.hfathi.setwise.resources.UiCatalog
import ir.hfathi.setwise.resources.UiLanguage
import ir.hfathi.setwise.resources.UiText

enum class VideoLabPlatform(val title: UiText, val description: UiText) {
    Android(UiText.AndroidVideoTitle, UiText.SintelDescription),
    Desktop(UiText.DesktopVideoTitle, UiText.SintelDescription),
    Browser(UiText.BrowserVideoTitle, UiText.FlowerDescription),
}

/** A projection of validated resources, never a second translation table or a player owner. */
class VideoPlayerLabels(
    private val catalog: UiCatalog,
    val language: UiLanguage,
    private val platform: VideoLabPlatform? = null,
) {
    fun text(key: UiText, arguments: Map<String, UiArgument> = emptyMap()): String =
        catalog.text(key, language, arguments)

    fun forPlatform(platform: VideoLabPlatform): VideoPlayerLabels = VideoPlayerLabels(catalog, language, platform)

    val title get() = text(platform?.title ?: UiText.VideoTitle)
    val simulation get() = text(UiText.VideoSimulation)
    val open get() = text(UiText.VideoOpen)
    val back get() = text(UiText.Back)
    val prepare get() = text(UiText.VideoPrepare)
    val ready get() = text(UiText.VideoReady)
    val advance get() = text(UiText.VideoAdvance)
    val simulateFailure get() = text(UiText.VideoSimulateFailure)
    val play get() = text(UiText.VideoPlay)
    val pause get() = text(UiText.VideoPause)
    val retry get() = text(UiText.Retry)
    val dispose get() = text(UiText.VideoDispose)
    val seek get() = text(UiText.VideoSeek)
    val light get() = text(UiText.Light)
    val dark get() = text(UiText.Dark)
    val system get() = text(UiText.System)
    val mediaDescription get() = text(platform?.description ?: UiText.VideoMediaDescription)
    val platformOpen get() = text(UiText.VideoPlatformOpen)

    val languageChoice get() = text(UiText.LanguageChoice, mapOf("language" to UiArgument.Text(text(
        when (language) {
            UiLanguage.English -> UiText.LanguageEnglish
            UiLanguage.Persian -> UiText.LanguagePersian
        },
    ))))

    fun appearanceChoice(name: String): String =
        text(UiText.AppearanceChoice, mapOf("appearance" to UiArgument.Text(name)))

    fun position(positionMs: Long, durationMs: Long): String = text(UiText.VideoPosition, mapOf(
        "position" to UiArgument.Count(positionMs), "duration" to UiArgument.Count(durationMs),
    ))

    val phases = mapOf(
        VideoPhase.Idle to text(UiText.VideoIdle), VideoPhase.Preparing to text(UiText.VideoPreparing),
        VideoPhase.Playing to text(UiText.VideoPlaying), VideoPhase.Paused to text(UiText.VideoPaused),
        VideoPhase.Ended to text(UiText.VideoEnded), VideoPhase.Error to text(UiText.VideoError),
        VideoPhase.Disposed to text(UiText.VideoDisposed),
    )
    val failures = mapOf(
        VideoFailure.InvalidSource to text(UiText.VideoInvalidSource),
        VideoFailure.Unavailable to text(UiText.VideoUnavailable),
        VideoFailure.UnsupportedMedia to text(UiText.VideoUnsupported),
        VideoFailure.PlaybackDenied to text(UiText.VideoDenied),
    )
}

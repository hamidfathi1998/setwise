package ir.hfathi.setwise.resources

/** The only supported languages and their canonical storage values. */
enum class UiLanguage(val tag: String) { English("en"), Persian("fa") }

enum class ArgumentType { Text, Count }

/** Required-key manifest. Wire keys and argument names never depend on the UI language. */
enum class UiText(
    val key: String,
    val arguments: Map<String, ArgumentType> = emptyMap(),
    val plural: Boolean = false,
) {
    AppName("app.name"),
    LanguageEnglish("language.english"),
    LanguagePersian("language.persian"),
    Language("preferences.language"),
    Appearance("preferences.appearance"),
    Light("preferences.light"),
    Dark("preferences.dark"),
    System("preferences.system"),
    LanguageChoice("preferences.language_choice", mapOf("language" to ArgumentType.Text)),
    LanguageReadFailure("preferences.language_read_failure"),
    LanguageSaveFailure("preferences.language_save_failure"),
    RetryLanguageSave("preferences.retry_language_save"),
    AppearanceChoice("preferences.appearance_choice", mapOf("appearance" to ArgumentType.Text)),
    Loading("state.loading"),
    Empty("state.empty"),
    Retry("action.retry"),
    Back("action.back"),
    Cancel("action.cancel"),
    Continue("action.continue"),
    Unexpected("errors.unexpected"),
    Validation("validation.field", mapOf("field" to ArgumentType.Text, "reason" to ArgumentType.Text)),
    RecordedSets("sets.recorded_count", mapOf("count" to ArgumentType.Count), plural = true),
    VideoTitle("video.title"),
    VideoSimulation("video.simulation"),
    VideoOpen("video.open"),
    VideoPrepare("video.prepare"),
    VideoReady("video.ready"),
    VideoAdvance("video.advance"),
    VideoSimulateFailure("video.simulate_failure"),
    VideoPlay("video.play"),
    VideoPause("video.pause"),
    VideoDispose("video.dispose"),
    VideoSeek("video.seek"),
    VideoMediaDescription("video.media_description"),
    VideoMarker("video.marker"),
    VideoPlatformOpen("video.platform_open"),
    VideoPosition("video.position", mapOf("position" to ArgumentType.Count, "duration" to ArgumentType.Count)),
    VideoIdle("video.phase.idle"),
    VideoPreparing("video.phase.preparing"),
    VideoPlaying("video.phase.playing"),
    VideoPaused("video.phase.paused"),
    VideoEnded("video.phase.ended"),
    VideoError("video.phase.error"),
    VideoDisposed("video.phase.disposed"),
    VideoInvalidSource("video.failure.invalid_source"),
    VideoUnavailable("video.failure.unavailable"),
    VideoUnsupported("video.failure.unsupported"),
    VideoDenied("video.failure.denied"),
    AndroidVideoTitle("video.android.title"),
    DesktopVideoTitle("video.desktop.title"),
    BrowserVideoTitle("video.browser.title"),
    SintelDescription("video.sintel.description"),
    FlowerDescription("video.flower.description"),
    PublicSampleNotice("video.public_sample_notice"),
    SintelCredit("video.sintel.credit"),
    FlowerCredit("video.flower.credit"),
    VideoFrameReceived("video.frame_received"),
    VideoLoadHttps("video.load_https"),
    VideoMidpoint("video.midpoint"),
    VideoEnd("video.end"),
    VideoTestNetwork("video.test.network"),
    VideoTestInvalidUrl("video.test.invalid_url"),
    VideoTestUnsupportedFormat("video.test.unsupported_format"),
    VideoTestCors("video.test.cors"),
    VideoTestUnsupportedResponse("video.test.unsupported_response"),
    FontFallbackNotice("font.fallback_notice"),
}

sealed interface UiArgument {
    /** Text is inserted literally and direction-isolated; it is never interpreted as markup. */
    data class Text(val value: String) : UiArgument
    data class Count(val value: Long) : UiArgument {
        init { require(value >= 0) }
    }
}

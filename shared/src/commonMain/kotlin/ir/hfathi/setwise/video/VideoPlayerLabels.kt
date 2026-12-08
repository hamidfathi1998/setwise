package ir.hfathi.setwise.video

/** Small injectable copy bundle for this lab; the production resource catalogue is SW-026A. */
data class VideoPlayerLabels(
    val title: String,
    val simulation: String,
    val open: String,
    val back: String,
    val prepare: String,
    val ready: String,
    val advance: String,
    val simulateFailure: String,
    val play: String,
    val pause: String,
    val retry: String,
    val dispose: String,
    val seek: String,
    val language: String,
    val appearance: String,
    val light: String,
    val dark: String,
    val system: String,
    val milliseconds: String,
    val mediaDescription: String,
    val platformOpen: String,
    val phases: Map<VideoPhase, String>,
    val failures: Map<VideoFailure, String>,
) {
    init {
        require(listOf(title, simulation, open, back, prepare, ready, advance, simulateFailure,
            play, pause, retry, dispose, seek, language, appearance, light, dark, system,
            milliseconds, mediaDescription, platformOpen).all { it.isNotBlank() })
        require(phases.keys == VideoPhase.entries.toSet())
        require(failures.keys == VideoFailure.entries.toSet())
        require(phases.values.all { it.isNotBlank() })
        require(failures.values.all { it.isNotBlank() })
    }

    companion object {
        val English = VideoPlayerLabels(
            "Video player lab", "Simulated playback. No video or network connection.",
            "Open video lab", "Back", "Prepare sample", "Complete preparation", "Advance 5 seconds",
            "Simulate playback failure", "Play", "Pause", "Retry", "Release player", "Seek to start",
            "Language", "Appearance", "Light", "Dark", "System", "ms", "Media orientation: A -> B",
            "Open real playback lab",
            mapOf(VideoPhase.Idle to "No video loaded", VideoPhase.Preparing to "Preparing video",
                VideoPhase.Playing to "Playing", VideoPhase.Paused to "Paused", VideoPhase.Ended to "Ended",
                VideoPhase.Error to "Playback error", VideoPhase.Disposed to "Player released"),
            mapOf(VideoFailure.InvalidSource to "Use a valid HTTPS video address.",
                VideoFailure.Unavailable to "Video unavailable. Retry when ready.",
                VideoFailure.UnsupportedMedia to "This media cannot be played.",
                VideoFailure.PlaybackDenied to "Playback needs permission. Retry, then press Play."),
        )
        val Persian = VideoPlayerLabels(
            "آزمایش پخش‌کنندهٔ ویدیو", "پخش شبیه‌سازی‌شده است؛ ویدیو یا ارتباط شبکه‌ای وجود ندارد.",
            "باز کردن آزمایش ویدیو", "بازگشت", "آماده‌سازی نمونه", "تکمیل آماده‌سازی", "پنج ثانیه جلو برو",
            "شبیه‌سازی خطای پخش", "پخش", "مکث", "تلاش دوباره", "آزادسازی پخش‌کننده", "رفتن به ابتدا",
            "زبان", "ظاهر", "روشن", "تیره", "سیستم", "میلی‌ثانیه", "جهت تصویر: A -> B",
            "باز کردن آزمایش پخش واقعی",
            mapOf(VideoPhase.Idle to "ویدیویی بارگذاری نشده", VideoPhase.Preparing to "در حال آماده‌سازی ویدیو",
                VideoPhase.Playing to "در حال پخش", VideoPhase.Paused to "متوقف‌شده", VideoPhase.Ended to "پایان‌یافته",
                VideoPhase.Error to "خطای پخش", VideoPhase.Disposed to "پخش‌کننده آزاد شد"),
            mapOf(VideoFailure.InvalidSource to "نشانی معتبر ویدیو با HTTPS وارد کنید.",
                VideoFailure.Unavailable to "ویدیو در دسترس نیست؛ دوباره تلاش کنید.",
                VideoFailure.UnsupportedMedia to "این رسانه قابل پخش نیست.",
                VideoFailure.PlaybackDenied to "پخش به اجازه نیاز دارد؛ دوباره تلاش کنید و سپس پخش را بزنید."),
        )
    }
}

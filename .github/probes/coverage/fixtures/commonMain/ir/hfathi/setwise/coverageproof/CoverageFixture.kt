package ir.hfathi.setwise.coverageproof

// Independent expectation: four executable lines, ten decision outcomes (2+2+4+2).
fun fixtureLabel(persian: Boolean): String = if (persian) "فارسی" else "English"

fun fixturePalette(dark: Boolean): Long = if (dark) 0x202A35L else 0xFFFFFFL

fun fixtureReady(enabled: Boolean, prepared: Boolean): Boolean = enabled && prepared

fun fixtureFallback(value: Int?): Int = value ?: 5

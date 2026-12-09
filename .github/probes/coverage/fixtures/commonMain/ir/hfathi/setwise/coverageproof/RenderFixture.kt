package ir.hfathi.setwise.coverageproof

import androidx.compose.runtime.Composable

/** Executes a real Compose-compiled body; its emitted values are not a pixel/UI audit. */
@Composable
fun RenderFixture(persian: Boolean, dark: Boolean, emit: (String, Long) -> Unit) {
    val label = if (persian) "فارسی" else "English"
    val background = if (dark) 0x202A35L else 0xFFFFFFL
    emit(label, background)
}

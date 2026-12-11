package app.centralv6.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Paleta escura de alto contraste, legível com sol e de relance. */
object Palette {
    val bg = Color(0xFF0B0D10)
    val card = Color(0xFF161A20)
    val cardHigh = Color(0xFF20262E)
    val accent = Color(0xFFFF8A00)
    val ok = Color(0xFF2ECC71)
    val bad = Color(0xFFFF4D4D)
    val text = Color(0xFFF2F4F7)
    val muted = Color(0xFF9AA4B2)
}

@Composable
fun CentralTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.accent, onPrimary = Color.Black,
            background = Palette.bg, surface = Palette.card, onSurface = Palette.text, onBackground = Palette.text,
        ),
        content = content,
    )
}

package org.futo.inputmethod.latin.uix.theme

// Slate "Poster" design tokens (modified version of FUTO Keyboard): palette, type, shapes and motion
// shared by the settings app, setup and the keyboard surface. Source: design/directions/direction-b.html.
// Rules: coral and butter always carry ink text; white text only on indigo. Flat fills, no shadows.

import android.content.Context
import android.graphics.Typeface
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import org.futo.inputmethod.latin.R

object Poster {
    // Brand
    val Ink = Color(0xFF160F3A)
    val Indigo = Color(0xFF4B33E6)
    val Coral = Color(0xFFFF6A3D)
    val Butter = Color(0xFFFFD84D)
    val Mint = Color(0xFF8DE5BF)

    // Light
    val Paper = Color(0xFFFBFAFF)
    val Surface = Color(0xFFFFFFFF)
    val Lavender = Color(0xFFEEEAFF)
    val Lav2 = Color(0xFFDCD5FF)
    val Ink2 = Color(0xFF4E4872)
    val Ink3 = Color(0xFF8E89AD)
    val Line = Color(0xFFE6E1FA)
    val TintIndigo = Color(0xFFE7E2FF)
    val TintCoral = Color(0xFFFFE4DA)
    val TintButter = Color(0xFFFFF3C4)
    val TintMint = Color(0xFFD8F6E8)
    val PressLight = Color(0xFFDCD5FF)

    // Dark
    val Night = Color(0xFF0E0A22)
    val NightSurface = Color(0xFF1A1438)
    val NightKey = Color(0xFF251D50)
    val NightLine = Color(0xFF2A2252)
    val NightInk = Color(0xFFF4F1FF)
    val NightInk2 = Color(0xFFB9B2E0)
    val NightInk3 = Color(0xFF7D76A6)
    val IndigoDark = Color(0xFF8B7BFF)
    val NightHint = Color(0xFFA99BFF)
    val NightTintIndigo = Color(0xFF2A2260)
    val NightTintCoral = Color(0xFF4A2420)
    val NightTintButter = Color(0xFF463C14)
    val NightTintMint = Color(0xFF173E33)
    val PressDark = Color(0xFF3A2F78)

    // Radii (dp)
    val RadiusKey = 11.dp
    val RadiusIcon = 11.dp
    val RadiusInput = 16.dp
    val RadiusRow = 18.dp
    val RadiusCard = 24.dp
    val RadiusHero = 28.dp

    // Spacing
    val Gutter = 16.dp
    val ListRow = 54.dp
}

/** Bricolage Grotesque (display, titles, keys) and Figtree (UI, body). Both SIL OFL 1.1, static Latin cuts. */
object PosterFonts {
    val display: FontFamily by lazy {
        FontFamily(
            Font(R.font.poster_display_medium, FontWeight.Medium),
            Font(R.font.poster_display_semibold, FontWeight.SemiBold),
            Font(R.font.poster_display_extrabold, FontWeight.ExtraBold),
            Font(R.font.poster_display_extrabold, FontWeight.Bold),
            Font(R.font.poster_display_extrabold, FontWeight.Black),
        )
    }
    val text: FontFamily by lazy {
        FontFamily(
            Font(R.font.poster_text_regular, FontWeight.Light),
            Font(R.font.poster_text_regular, FontWeight.Normal),
            Font(R.font.poster_text_medium, FontWeight.Medium),
            Font(R.font.poster_text_semibold, FontWeight.SemiBold),
            Font(R.font.poster_text_bold, FontWeight.Bold),
            Font(R.font.poster_text_bold, FontWeight.ExtraBold),
        )
    }

    @Volatile private var keyTypeface: Typeface? = null

    /** Key label typeface for the keyboard view (Bricolage 500), loaded once. */
    fun keyTypeface(context: Context): Typeface? = keyTypeface ?: try {
        ResourcesCompat.getFont(context.applicationContext, R.font.poster_display_medium)?.also { keyTypeface = it }
    } catch (_: Exception) {
        null
    }
}

/** Motion: cubic-bezier(0.23, 1, 0.32, 1) ease-out, under 300 ms, exits faster than enters. */
object PosterMotion {
    val Ease = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
    const val NavEnterMs = 260
    const val NavBackMs = 180
    const val ChipEnterMs = 200
    const val ChipExitMs = 130
    const val PanelEnterMs = 200
    const val PanelExitMs = 120
    const val PressMs = 100
    const val ReducedMs = 120
    const val PressScale = 0.97f

    /** True when the system's animator duration scale is 0 (Remove animations / reduced motion). */
    fun reducedMotion(context: Context): Boolean = try {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    } catch (_: Exception) {
        false
    }
}

/** Reduced-motion flag, read once per composition entry (not per frame). */
@Composable
fun posterReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) { PosterMotion.reducedMotion(context) }
}

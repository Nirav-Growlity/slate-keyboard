package org.futo.inputmethod.latin.uix.theme

import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class KeyBackground(
    val foregroundColor: Int?,
    val outlineColor: Int?,
    val outlineWidth: Dp = 3.dp,
    val padding: Rect = Rect(0,0,0,0),
    val gap: RectF = RectF(1.0f,1.0f,1.0f,1.0f),
    val background: Drawable
)

data class KeyIcon(
    val drawable: Drawable
)

data class AdvancedThemeOptions(
    val backgroundShader: String? = null,
    val backgroundImage: ImageBitmap? = null,
    val backgroundImageVisibleArea: Rect? = null,
    val thumbnailImage: ImageBitmap? = null,
    val thumbnailScale: Float = 1.0f,
    val keyRoundness: Float = 1.0f,
    val actionBarOpacity: Float = 0.5f,
    val keyBorders: Boolean? = null,
    val keyBackgrounds: KeyedBitmaps<KeyBackground>? = null,
    val keyIcons: KeyedBitmaps<KeyIcon>? = null,
    val font: Typeface? = null,
    val themeName: String? = null,
    val themeAuthor: String? = null,

    val textSizeMultiplier: Float = 1.0f,
    val hintSizeMultiplier: Float = 1.0f,
    val textWeight: Float? = null,
    val hintWeight: Float? = null,

    val centerHints: Boolean = false,

    // Signal Keyboard: Gboard-style options, only set by the SignalMaterial theme.
    // gboardActionBar: tonal round buttons, a tool row in the idle suggestion strip, no divider line.
    // actionKeyCornerRadius: Enter key as a rounded rectangle instead of a pill.
    // hideNumberHints: no 1-0 hints on letter keys unless "Show hints" is on in Settings.
    val gboardActionBar: Boolean = false,
    val actionKeyCornerRadius: Dp? = null,
    val hideNumberHints: Boolean = false,
    // gboardSettings: settings app uses a large-title top bar and grouped cards on the home screen.
    val gboardSettings: Boolean = false,
    // Slate: keycap lip under each key (flat darker edge), and its colors for keys and the Enter key.
    val keyLip: Dp? = null,
    val keyLipColor: androidx.compose.ui.graphics.Color? = null,
    val actionKeyLipColor: androidx.compose.ui.graphics.Color? = null,
    // Slate Poster: ink ?123 key, butter Shift when on, coral word pill and butter emoji dot in the bar.
    val posterKeys: Boolean = false,
)

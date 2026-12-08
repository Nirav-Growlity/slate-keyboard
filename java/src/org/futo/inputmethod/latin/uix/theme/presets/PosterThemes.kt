package org.futo.inputmethod.latin.uix.theme.presets

// Slate "Poster" keyboard themes (modified version of FUTO Keyboard): "Poster light", "Poster dark" and
// "Poster auto" (follows the system light/dark setting). Pill keys with 11dp corners on a lavender (or
// night) bed, lavender function keys, a coral Enter, a butter Shift when it is on and an ink ?123 key.
// Everything is flat GradientDrawable fills built once per theme load: no shadows, no blur, nothing
// computed per frame. Key press is an instant tint (no animation).

import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.launch
import org.futo.inputmethod.latin.uix.dataStore
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import org.futo.inputmethod.keyboard.Key
import org.futo.inputmethod.keyboard.Keyboard
import org.futo.inputmethod.keyboard.internal.KeyboardIconsSet
import org.futo.inputmethod.latin.R
import org.futo.inputmethod.latin.common.Constants
import org.futo.inputmethod.latin.uix.ExtraColors
import org.futo.inputmethod.latin.uix.KeyboardColorScheme
import org.futo.inputmethod.latin.uix.theme.AdvancedThemeOptions
import org.futo.inputmethod.latin.uix.theme.KeyDrawingConfiguration
import org.futo.inputmethod.latin.uix.theme.Poster
import org.futo.inputmethod.latin.uix.theme.PosterDarkScheme
import org.futo.inputmethod.latin.uix.theme.PosterFonts
import org.futo.inputmethod.latin.uix.theme.PosterLightScheme
import org.futo.inputmethod.latin.uix.theme.ThemeOption
import org.futo.inputmethod.v2keyboard.KeyVisualStyle

const val POSTER_AUTO_KEY = "PosterAuto"
const val POSTER_LIGHT_KEY = "PosterLight"
const val POSTER_DARK_KEY = "PosterDark"

private const val POSTER_KEY_ROUNDNESS = 11f / 9f // FUTO's 9dp corners -> 11dp

private fun posterOptions(context: Context) = AdvancedThemeOptions(
    keyRoundness = POSTER_KEY_ROUNDNESS,
    actionKeyCornerRadius = Poster.RadiusKey,
    textSizeMultiplier = 1.0f,
    gboardActionBar = true,
    hideNumberHints = true,
    gboardSettings = true,
    font = PosterFonts.keyTypeface(context),
    posterKeys = true,
)

private fun posterLightKeyboard(context: Context): KeyboardColorScheme {
    val base = PosterLightScheme.copy(
        primary = Poster.Coral,            // Enter key, swipe trail
        onPrimary = Poster.Ink,
        primaryContainer = Poster.Coral,
        onPrimaryContainer = Poster.Ink,
        secondary = Poster.Butter,         // Shift locked
        onSecondary = Poster.Ink,
        secondaryContainer = Poster.Lav2,  // Enter pressed
        onSecondaryContainer = Poster.Ink,
        surface = Poster.Lavender,
        background = Poster.Lavender,
        onBackground = Poster.Ink,
        onSurface = Poster.Ink,
        onSurfaceVariant = Poster.Ink2,
        outline = Poster.Lav2,
    )
    val extra = ExtraColors(
        keyboardSurface = Poster.Lavender,
        keyboardSurfaceDim = Poster.Lavender,
        keyboardContainer = Poster.Surface,
        keyboardContainerVariant = Poster.Lav2,
        onKeyboardContainer = Poster.Ink,
        keyboardPress = Poster.Surface,
        keyboardBackgroundGradient = null,
        primaryTransparent = Poster.Coral.copy(alpha = 0.3f),
        onSurfaceTransparent = Poster.Ink.copy(alpha = 0.1f),
        keyboardContainerPressed = Poster.Indigo.copy(alpha = 0.18f),
        onKeyboardContainerPressed = Color.Transparent,
        hintColor = Poster.Indigo,
        advancedThemeOptions = posterOptions(context)
    )
    return KeyboardColorScheme(base, extra)
}

private fun posterDarkKeyboard(context: Context): KeyboardColorScheme {
    val base = PosterDarkScheme.copy(
        primary = Poster.Coral,
        onPrimary = Poster.Ink,
        primaryContainer = Poster.Coral,
        onPrimaryContainer = Poster.Ink,
        secondary = Poster.Butter,
        onSecondary = Poster.Ink,
        secondaryContainer = Poster.PressDark,
        onSecondaryContainer = Poster.NightInk,
        surface = Poster.Night,
        background = Poster.Night,
        onBackground = Poster.NightInk,
        onSurface = Poster.NightInk,
        onSurfaceVariant = Poster.NightInk2,
        outline = Poster.NightLine,
    )
    val extra = ExtraColors(
        keyboardSurface = Poster.Night,
        keyboardSurfaceDim = Poster.Night,
        keyboardContainer = Poster.NightKey,
        keyboardContainerVariant = Poster.NightSurface,
        onKeyboardContainer = Poster.NightInk,
        keyboardPress = Poster.NightKey,
        keyboardBackgroundGradient = null,
        primaryTransparent = Poster.Coral.copy(alpha = 0.3f),
        onSurfaceTransparent = Poster.NightInk.copy(alpha = 0.1f),
        keyboardContainerPressed = Poster.IndigoDark.copy(alpha = 0.32f),
        onKeyboardContainerPressed = Color.Transparent,
        hintColor = Poster.NightHint,
        advancedThemeOptions = posterOptions(context)
    )
    return KeyboardColorScheme(base, extra)
}

private fun Context.posterSystemLight(): Boolean =
    (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES

val PosterLightTheme = ThemeOption(
    dynamic = false,
    key = POSTER_LIGHT_KEY,
    name = R.string.poster_theme_light,
    available = { true },
    obtainColors = { posterLightKeyboard(it) }
)

val PosterDarkTheme = ThemeOption(
    dynamic = false,
    key = POSTER_DARK_KEY,
    name = R.string.poster_theme_dark,
    available = { true },
    obtainColors = { posterDarkKeyboard(it) }
)

val PosterAutoTheme = ThemeOption(
    // dynamic = true makes the keyboard re-read colors when the system switches light/dark
    dynamic = true,
    key = POSTER_AUTO_KEY,
    name = R.string.poster_theme_auto,
    available = { true },
    obtainColors = { if (it.posterSystemLight()) posterLightKeyboard(it) else posterDarkKeyboard(it) }
)

// ---------------------------------------------------------------------------------------------
// Coloured function keys (hooked into BasicThemeProvider.selectKeyDrawingConfiguration with one line)

/**
 * The ?123 / ABC key in ink and Shift in butter while it is on. Drawables are built once per theme
 * load; per key draw this is two int compares and, for those two keys only, a small copy.
 */
class PosterKeyStyles(context: Context, scheme: KeyboardColorScheme) {
    private class Style(val bg: Drawable, val bgPressed: Drawable, val fg: Int)

    private fun dp(v: Float, context: Context) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, context.resources.displayMetrics)

    private fun style(context: Context, fill: Color, fg: Color, press: Color): Style {
        val r = dp(Poster.RadiusKey.value, context)
        fun rect(c: Color) = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
            setColor(c.toArgb())
        }
        return Style(rect(fill), rect(press.compositeOver(fill)), fg.toArgb())
    }

    private val light = scheme.keyboardSurface.let { (it.red + it.green + it.blue) / 3f > 0.5f }
    private val ink: Style = if (light) {
        style(context, Poster.Ink, Poster.Paper, Color.White.copy(alpha = 0.18f))
    } else {
        style(context, Poster.NightInk, Poster.Night, Poster.Indigo.copy(alpha = 0.22f))
    }
    // One-shot shift: a soft butter tint. Caps lock keeps FUTO's StickyOn style (solid butter, from
    // secondary/onSecondary), so the two states stay distinguishable.
    private val butterSoft: Style = if (light) {
        style(context, Poster.TintButter, Poster.Ink, Poster.Ink.copy(alpha = 0.10f))
    } else {
        style(context, Poster.NightTintButter, Poster.NightInk, Color.White.copy(alpha = 0.10f))
    }

    fun apply(cfg: KeyDrawingConfiguration?, keyboard: Keyboard?, key: Key): KeyDrawingConfiguration? {
        if (cfg == null || keyboard == null || cfg.background == null) return cfg
        val s = when (key.code) {
            Constants.CODE_SWITCH_ALPHA_SYMBOL -> ink
            Constants.CODE_SHIFT ->
                if (key.visualStyle != KeyVisualStyle.StickyOn && keyboard.mId.isAlphabetKeyboard()
                    && key.iconId == KeyboardIconsSet.NAME_SHIFT_KEY_SHIFTED) butterSoft else return cfg
            else -> return cfg
        }
        // Keep the label alpha FUTO chose (expert mode hides or dims function-key labels)
        val alpha = minOf(android.graphics.Color.alpha(cfg.textColor), android.graphics.Color.alpha(s.fg))
        val fg = (s.fg and 0x00FFFFFF) or (alpha shl 24)
        return cfg.copy(background = if (key.pressed) s.bgPressed else s.bg, textColor = fg)
    }

    companion object {
        fun forScheme(context: Context, scheme: KeyboardColorScheme): PosterKeyStyles? =
            if (scheme.extended.advancedThemeOptions.posterKeys) PosterKeyStyles(context, scheme) else null
    }
}

// ---------------------------------------------------------------------------------------------
// One-time switch to Poster (the owner approved this for the Poster update)

/** Marker: the switch to Poster ran once. Never cleared, so picking another theme afterwards sticks. */
private val PosterThemeApplied = androidx.datastore.preferences.core.booleanPreferencesKey("posterThemeApplied")

/**
 * On the first start of the Poster version, sets the keyboard theme to "Poster auto" (follows the
 * system light/dark mode) once and records it. Touches no other setting. Done in one DataStore edit
 * that also marks the older Signal theme migration as done (its only effect would be a theme write
 * that Poster replaces), so the theme changes once and the old migration can never overwrite Poster.
 * In direct boot (settings not readable yet) it waits for the unlock and runs then. Call from a
 * coroutine.
 */
suspend fun migrateToPosterThemeOnce(context: Context) {
    if (org.futo.inputmethod.latin.BuildConfig.FLAVOR != "signal") {
        migrateToSignalMaterialThemeOnce(context)
        return
    }
    try {
        val userManager = context.getSystemService(Context.USER_SERVICE) as android.os.UserManager
        if (!userManager.isUserUnlocked) {
            runPosterMigrationAfterUnlock(context.applicationContext)
            return
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            context.dataStore.edit { prefs ->
                if (prefs[PosterThemeApplied] != true) {
                    // Only an update switches a saved theme; a fresh install already defaults to Poster auto
                    if (prefs[org.futo.inputmethod.latin.uix.THEME_KEY.key] != null) {
                        prefs[org.futo.inputmethod.latin.uix.THEME_KEY.key] = POSTER_AUTO_KEY
                    }
                    prefs[PosterThemeApplied] = true
                    prefs[SignalThemeMigrated] = true
                }
            }
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        android.util.Log.w("PosterTheme", "Theme switch failed, keeping the current theme", e)
    }
}

private val unlockReceiverRegistered = java.util.concurrent.atomic.AtomicBoolean(false)

/** Direct boot: run the switch once the user unlocks (one receiver per process, unregistered after). */
private fun runPosterMigrationAfterUnlock(app: Context) {
    if (!unlockReceiverRegistered.compareAndSet(false, true)) return
    val receiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: Context, intent: android.content.Intent) {
            try { app.unregisterReceiver(this) } catch (_: Exception) {}
            unlockReceiverRegistered.set(false)
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                migrateToPosterThemeOnce(app)
            }
        }
    }
    androidx.core.content.ContextCompat.registerReceiver(
        app, receiver, android.content.IntentFilter(android.content.Intent.ACTION_USER_UNLOCKED),
        androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
    )
}

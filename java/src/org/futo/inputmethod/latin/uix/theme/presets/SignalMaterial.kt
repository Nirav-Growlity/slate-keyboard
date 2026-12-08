package org.futo.inputmethod.latin.uix.theme.presets

// Signal Keyboard: a Gboard-style Material You theme that follows the system light/dark
// setting. Uses wallpaper (dynamic) colors on Android 12+, and a neutral blue baseline
// below that. Kept in its own file so upstream rebases stay clean.

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import org.futo.inputmethod.latin.R
import org.futo.inputmethod.latin.uix.ExtraColors
import org.futo.inputmethod.latin.uix.KeyboardColorScheme
import androidx.datastore.preferences.core.edit
import org.futo.inputmethod.latin.uix.dataStore
import org.futo.inputmethod.latin.uix.theme.AdvancedThemeOptions
import org.futo.inputmethod.latin.uix.theme.ThemeOption

// Baseline used when dynamic color is unavailable (Android 11 and below).
private val baselineLight = lightColorScheme(
    primary = Color(0xFF0B57D0),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E3FD),
    onPrimaryContainer = Color(0xFF041E49),
    inversePrimary = Color(0xFFA8C7FA),
    secondary = Color(0xFF00639B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD6DDEB),
    onSecondaryContainer = Color(0xFF1B1F27),
    tertiary = Color(0xFF146C2E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC4EED0),
    onTertiaryContainer = Color(0xFF072711),
    background = Color(0xFFF8FAFD),
    onBackground = Color(0xFF1F1F1F),
    surface = Color(0xFFF8FAFD),
    onSurface = Color(0xFF1F1F1F),
    surfaceVariant = Color(0xFFE1E3E1),
    onSurfaceVariant = Color(0xFF444746),
    surfaceTint = Color(0xFF0B57D0),
    inverseSurface = Color(0xFF303030),
    inverseOnSurface = Color(0xFFF2F2F2),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    outline = Color(0xFF747775),
    outlineVariant = Color(0xFFC4C7C5),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFF8FAFD),
    surfaceDim = Color(0xFFD9DBDE),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F5F8),
    surfaceContainer = Color(0xFFEEF0F3),
    surfaceContainerHigh = Color(0xFFE8EAED),
    surfaceContainerHighest = Color(0xFFE1E3E6),
)

private val baselineDark = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF0842A0),
    onPrimaryContainer = Color(0xFFD3E3FD),
    inversePrimary = Color(0xFF0B57D0),
    secondary = Color(0xFF7FCFFF),
    onSecondary = Color(0xFF003355),
    secondaryContainer = Color(0xFF3D4452),
    onSecondaryContainer = Color(0xFFE1E7F3),
    tertiary = Color(0xFF6DD58C),
    onTertiary = Color(0xFF0A3818),
    tertiaryContainer = Color(0xFF0F5223),
    onTertiaryContainer = Color(0xFFC4EED0),
    background = Color(0xFF131314),
    onBackground = Color(0xFFE3E3E3),
    surface = Color(0xFF131314),
    onSurface = Color(0xFFE3E3E3),
    surfaceVariant = Color(0xFF444746),
    onSurfaceVariant = Color(0xFFC4C7C5),
    surfaceTint = Color(0xFFA8C7FA),
    inverseSurface = Color(0xFFE3E3E3),
    inverseOnSurface = Color(0xFF303030),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    outline = Color(0xFF8E918F),
    outlineVariant = Color(0xFF444746),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF37393B),
    surfaceDim = Color(0xFF131314),
    surfaceContainerLowest = Color(0xFF0E0E0E),
    surfaceContainerLow = Color(0xFF1B1B1B),
    surfaceContainer = Color(0xFF1E1F20),
    surfaceContainerHigh = Color(0xFF282A2C),
    surfaceContainerHighest = Color(0xFF333537),
)

// Key shape: Gboard uses rounded rectangles (about 6dp) for every key, Enter included.
private const val KEY_ROUNDNESS = 0.7f // FUTO's 9dp corners * 0.7
private val KEY_CORNER = 9.dp * KEY_ROUNDNESS

private val gboardOptions = AdvancedThemeOptions(
    keyRoundness = KEY_ROUNDNESS,
    actionKeyCornerRadius = KEY_CORNER,
    textSizeMultiplier = 0.94f,
    gboardActionBar = true,
    hideNumberHints = true,
    gboardSettings = true,
)

/**
 * Maps a Material 3 scheme onto keyboard roles the way Gboard does:
 * tonal background, lighter letter keys, tinted function keys, an accent Enter key,
 * and a suggestion strip that blends into the background.
 *
 * Dark (the main target): background tone ~12, letter keys tone ~24, function keys the
 * secondary container (tone ~30, tinted), Enter in the light accent (primary, tone 80).
 * Light: background tone ~92, white letter keys, function keys a deeper tinted tone,
 * Enter in the strong accent (primary, tone 40).
 */
private fun gboardStyle(scheme: ColorScheme, isLight: Boolean): KeyboardColorScheme {
    val extra = if (isLight) {
        ExtraColors(
            keyboardSurface = scheme.surfaceContainerHigh,
            keyboardSurfaceDim = scheme.surfaceContainerHighest,
            keyboardContainer = scheme.surfaceContainerLowest,
            keyboardContainerVariant = lerp(scheme.secondaryContainer, scheme.secondary, 0.14f),
            onKeyboardContainer = scheme.onSurface,
            keyboardPress = scheme.surfaceContainerLowest,
            keyboardBackgroundGradient = null,
            primaryTransparent = scheme.primary.copy(alpha = 0.3f),
            onSurfaceTransparent = scheme.onSurface.copy(alpha = 0.1f),
            keyboardContainerPressed = scheme.onSurface.copy(alpha = 0.12f),
            onKeyboardContainerPressed = Color.Transparent,
            hintColor = scheme.onSurfaceVariant.copy(alpha = 0.8f),
            advancedThemeOptions = gboardOptions
        )
    } else {
        ExtraColors(
            keyboardSurface = scheme.surfaceContainer,
            keyboardSurfaceDim = scheme.surfaceContainerLow,
            keyboardContainer = scheme.surfaceBright,
            keyboardContainerVariant = scheme.secondaryContainer,
            onKeyboardContainer = scheme.onSurface,
            keyboardPress = scheme.surfaceVariant,
            keyboardBackgroundGradient = null,
            primaryTransparent = scheme.primary.copy(alpha = 0.3f),
            onSurfaceTransparent = scheme.onSurface.copy(alpha = 0.1f),
            keyboardContainerPressed = scheme.onSurface.copy(alpha = 0.16f),
            onKeyboardContainerPressed = Color.Transparent,
            hintColor = scheme.onSurfaceVariant.copy(alpha = 0.8f),
            advancedThemeOptions = gboardOptions
        )
    }

    // Settings pages: in light mode a tinted grey page with white cards, like Android settings
    val base = if (isLight) scheme.copy(background = scheme.surfaceContainer) else scheme
    return KeyboardColorScheme(base, extra)
}

private fun Context.isSystemLight(): Boolean =
    (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_NO

val SignalMaterialTheme = ThemeOption(
    // dynamic = true makes the keyboard re-read colors when the system theme or wallpaper changes
    dynamic = true,
    key = "SignalMaterial",
    name = R.string.signal_theme_material,
    available = { true },
    obtainColors = {
        val isLight = it.isSystemLight()
        val scheme = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                if (isLight) dynamicLightColorScheme(it) else dynamicDarkColorScheme(it)
            isLight -> baselineLight
            else -> baselineDark
        }
        gboardStyle(scheme, isLight)
    }
)

// Signal Keyboard: switch existing installs to the Gboard-style theme once. New installs get it as the
// default anyway, but phones that already had a theme saved (e.g. from setup) would keep the old look.
// The owner explicitly asked for this on 2026-12-02 ("change everyone to that ui with this update").
// After this runs once, a theme picked later in Settings -> Theme is left alone. This is the only
// setting the update writes; any new forced switch needs a new flag key (and the owner's OK).
internal val SignalThemeMigrated = androidx.datastore.preferences.core.booleanPreferencesKey("signalGboardThemeApplied")

// Call it from a coroutine, never with a blocking wrapper on the main thread: build 43639 did
// setSettingBlocking() in SettingsActivity.onCreate, which deadlocked and left the app on the FUTO logo.
// Runs as one DataStore edit, so the keyboard and the settings screen can both call it at once; their
// THEME_KEY flows then pick up the new theme by themselves.
suspend fun migrateToSignalMaterialThemeOnce(context: Context) {
    if (org.futo.inputmethod.latin.BuildConfig.FLAVOR != "signal") return
    try {
        val userManager = context.getSystemService(Context.USER_SERVICE) as android.os.UserManager
        if (!userManager.isUserUnlocked) return // direct boot: try again after unlock
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            context.dataStore.edit { prefs ->
                if (prefs[SignalThemeMigrated] != true) {
                    // Slate: only switch phones that already have a theme saved. With no theme saved
                    // (a new install) nothing is written, so the default theme (Slate auto) applies.
                    if (!prefs[org.futo.inputmethod.latin.uix.THEME_KEY.key].isNullOrEmpty()) {
                        prefs[org.futo.inputmethod.latin.uix.THEME_KEY.key] = SignalMaterialTheme.key
                    }
                    prefs[SignalThemeMigrated] = true
                }
            }
        }
    } catch (e: Exception) {
        android.util.Log.w("SignalMaterial", "Theme switch failed, keeping the current theme", e)
    }
}

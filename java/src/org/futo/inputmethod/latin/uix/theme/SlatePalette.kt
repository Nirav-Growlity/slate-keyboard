package org.futo.inputmethod.latin.uix.theme

// Slate: the app's own fixed palette (not Material You wallpaper colors) and the Slate Sans font.
// Identity comes from the app icon: stacked slate keycaps with a coral top cap. Coral is the only
// accent. Text and icons on coral fills are Ink, never white (white on coral is 2.6:1).
// Kept in its own file so upstream rebases stay clean; Type.kt and Theme.kt only get one-line hooks.

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import org.futo.inputmethod.latin.BuildConfig
import org.futo.inputmethod.latin.R

object Slate {
    // Brand
    val Coral = Color(0xFFFB7A4B)
    val CoralDeep = Color(0xFFC2410C)
    val Ink = Color(0xFF1C2430)

    // Light
    val Mist = Color(0xFFE9EEF4)
    val Paper = Color(0xFFF8FAFC)
    val LipLight = Color(0xFFC9D3DF)
    val SlateGrey = Color(0xFF5F6E85)
    /** Secondary text on Mist/Paper. #5F6E85 is 4.4:1 on Mist (just under AA), so text uses this; icons keep SlateGrey. */
    val SlateText = Color(0xFF56647A)
    /** Coral as text or thin strokes on light pages (links, text buttons, radio dots): 4.9:1 on Mist. */
    val CoralText = Color(0xFFB83A0A)

    // Dark
    val NightPage = Color(0xFF151B24)
    val NightCard = Color(0xFF222B37)
    val NightRaised = Color(0xFF2B3543)
    val NightFunction = Color(0xFF3A4554)
    val LipDark = Color(0xFF0E131A)
    val NightText = Color(0xFFE9EEF4)
    val NightSub = Color(0xFF9AA8BC)
}

/** Colors the Slate components need beyond the Material roles. */
data class SlateColors(
    val isLight: Boolean,
    val page: Color,
    val card: Color,
    val lip: Color,
    val text: Color,
    val sub: Color,
    val icon: Color,
    /** Coral fill (switch on, slider, selected state, primary button, update banner) and what goes on it. */
    val fill: Color = Slate.Coral,
    val fillLip: Color = Slate.CoralDeep,
    val onFill: Color = Slate.Ink,
    /** Coral used as text (AA on the page in both modes). */
    val accentText: Color,
    val track: Color,
    val warningCard: Color,
    val onWarningCard: Color,
    val warningIcon: Color,
    // Poster additions (defaults keep the older Slate palette constructible)
    /** Strong fill for primary buttons (ink in light, butter in dark) and its text. */
    val strong: Color = Slate.Ink,
    val onStrong: Color = Color.White,
    /** Quiet chip fill: back circle, profile chip, secondary buttons. */
    val chip: Color = Color(0xFFDCE3EC),
    /** Switch track when on, and its thumb. */
    val switchOn: Color = Slate.Coral,
    val switchThumbOn: Color = Color.White,
    val switchThumbOff: Color = Color.White,
    /** Soft tints behind row icons (cycled). */
    val tints: List<Color> = listOf(Color(0xFFDCE3EC)),
    /** Tile fills for the home bento: stats (indigo), shortcuts (butter), theme (coral), AI (mint tint). */
    val tileStats: Color = Slate.Coral,
    val onTileStats: Color = Slate.Ink,
    val tileAi: Color = Color(0xFFDCE3EC),
)

val SlateLightColors = SlateColors(
    isLight = true,
    page = Slate.Mist,
    card = Slate.Paper,
    lip = Slate.LipLight,
    text = Slate.Ink,
    sub = Slate.SlateText,
    icon = Slate.SlateGrey,
    accentText = Slate.CoralText,
    track = Slate.LipLight,
    warningCard = Color(0xFFFCE4E1),
    onWarningCard = Color(0xFF5C1610),
    warningIcon = Color(0xFFB3261E),
)

val SlateDarkColors = SlateColors(
    isLight = false,
    page = Slate.NightPage,
    card = Slate.NightCard,
    lip = Slate.LipDark,
    text = Slate.NightText,
    sub = Slate.NightSub,
    icon = Slate.NightSub,
    accentText = Slate.Coral,
    track = Slate.NightFunction,
    warningCard = Color(0xFF3B2222),
    onWarningCard = Color(0xFFFFDAD5),
    warningIcon = Color(0xFFFFB4AB),
)

/** Slate colors that match a Material scheme (light or dark by its background). */
fun slateColorsFor(scheme: ColorScheme): SlateColors =
    if (scheme.background.luminance() > 0.5f) SlateLightColors else SlateDarkColors

/**
 * Material roles for the settings app. In light mode `primary` is the deep coral so text-colored
 * accents (text buttons, links, radio dots) pass AA; coral fills use `primaryContainer`.
 */
val SlateLightScheme: ColorScheme = lightColorScheme(
    primary = Slate.CoralText,
    onPrimary = Color.White,
    primaryContainer = Slate.Coral,
    onPrimaryContainer = Slate.Ink,
    inversePrimary = Slate.Coral,
    secondary = Slate.SlateGrey,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE3EC),
    onSecondaryContainer = Slate.Ink,
    tertiary = Slate.CoralText,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE3D6),
    onTertiaryContainer = Slate.Ink,
    background = Slate.Mist,
    onBackground = Slate.Ink,
    surface = Slate.Mist,
    onSurface = Slate.Ink,
    surfaceVariant = Color(0xFFDCE3EC),
    onSurfaceVariant = Slate.SlateText,
    surfaceTint = Color.Transparent,
    inverseSurface = Slate.Ink,
    inverseOnSurface = Slate.Mist,
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFCE4E1),
    onErrorContainer = Color(0xFF5C1610),
    outline = Color(0xFF7D8BA0),
    outlineVariant = Slate.LipLight,
    scrim = Color.Black,
    surfaceBright = Slate.Paper,
    surfaceDim = Color(0xFFDCE3EC),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Slate.Paper,
    surfaceContainer = Slate.Paper,
    surfaceContainerHigh = Slate.Paper,
    surfaceContainerHighest = Color(0xFFDCE3EC),
)

val SlateDarkScheme: ColorScheme = darkColorScheme(
    primary = Slate.Coral,
    onPrimary = Slate.Ink,
    primaryContainer = Slate.Coral,
    onPrimaryContainer = Slate.Ink,
    inversePrimary = Slate.CoralDeep,
    secondary = Slate.NightSub,
    onSecondary = Slate.NightPage,
    secondaryContainer = Slate.NightRaised,
    onSecondaryContainer = Slate.NightText,
    tertiary = Slate.Coral,
    onTertiary = Slate.Ink,
    tertiaryContainer = Color(0xFF4A2516),
    onTertiaryContainer = Color(0xFFFFDBCC),
    background = Slate.NightPage,
    onBackground = Slate.NightText,
    surface = Slate.NightPage,
    onSurface = Slate.NightText,
    surfaceVariant = Slate.NightRaised,
    onSurfaceVariant = Slate.NightSub,
    surfaceTint = Color.Transparent,
    inverseSurface = Slate.NightText,
    inverseOnSurface = Slate.NightPage,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF3B2222),
    onErrorContainer = Color(0xFFFFDAD5),
    outline = Color(0xFF6B7A90),
    outlineVariant = Color(0xFF34404F),
    scrim = Color.Black,
    surfaceBright = Slate.NightRaised,
    surfaceDim = Slate.NightPage,
    surfaceContainerLowest = Color(0xFF10151C),
    surfaceContainerLow = Slate.NightCard,
    surfaceContainer = Slate.NightCard,
    surfaceContainerHigh = Slate.NightCard,
    surfaceContainerHighest = Slate.NightRaised,
)

/**
 * Slate Sans: Google Sans Flex (SIL Open Font License 1.1) cut down to Latin and the weight axis
 * (java/res/font/slate_sans.ttf; license in assets/licenses). Used in the signal flavor only; other
 * flavors keep the system sans-serif. Key labels on the keyboard never use it.
 */
object SlateFonts {
    // Poster: the settings app and panels use Figtree now (Slate Sans stays bundled, see below)
    val family: FontFamily get() = if (BuildConfig.FLAVOR != "signal") FontFamily.SansSerif else PosterFonts.text

    /** The previous Slate Sans family (Google Sans Flex cut), kept for anything that still asks for it. */
    val slateSans: FontFamily by lazy {
        if (BuildConfig.FLAVOR != "signal") FontFamily.SansSerif else FontFamily(
            Font(R.font.slate_sans, FontWeight.Light),
            Font(R.font.slate_sans, FontWeight.Normal),
            Font(R.font.slate_sans, FontWeight.Medium),
            Font(R.font.slate_sans, FontWeight.SemiBold),
            Font(R.font.slate_sans, SlateTitleWeight),
            Font(R.font.slate_sans, FontWeight.Bold),
        )
    }
}

/** Page titles: between SemiBold and Bold. */
val SlateTitleWeight = FontWeight(650)

/**
 * Stand-in for androidx FontFamily inside theme/Type.kt (imported there under that name), so the
 * FUTO text styles render in Slate Sans in the signal flavor without editing every style.
 */
object SlateTypeFamily {
    val SansSerif: FontFamily get() = SlateFonts.family
}

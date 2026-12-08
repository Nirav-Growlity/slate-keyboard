package org.futo.inputmethod.latin.uix.settings

// Slate (signal flavor) design system for the settings app, "Poster" direction: fixed Poster palette
// (theme/PosterTokens.kt, theme/PosterScheme.kt), not Material You wallpaper colors. Rows in a list
// join white cards with 24dp corners and a 1dp lavender ring (flat fills, no shadows); row icons sit
// on tinted 34dp squircles; ink/butter switches, ink pill buttons, Bricolage Grotesque titles and
// Figtree body text, short ease-out navigation motion. Upstream files only get one-line hooks into this file, so rebases on FUTO stay
// clean. Active in the signal flavor (or with a theme that sets AdvancedThemeOptions.gboardSettings)
// and only inside the settings navigator, so keyboard panels keep their own look.

import android.content.Context
import android.content.res.Configuration
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Shapes
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import org.futo.inputmethod.latin.BuildConfig
import org.futo.inputmethod.latin.R
import org.futo.inputmethod.latin.uix.LocalKeyboardScheme
import org.futo.inputmethod.latin.uix.theme.Poster
import org.futo.inputmethod.latin.uix.theme.PosterDarkColors
import org.futo.inputmethod.latin.uix.theme.PosterDarkScheme
import org.futo.inputmethod.latin.uix.theme.PosterFonts
import org.futo.inputmethod.latin.uix.theme.PosterLightColors
import org.futo.inputmethod.latin.uix.theme.PosterLightScheme
import org.futo.inputmethod.latin.uix.theme.PosterMotion
import org.futo.inputmethod.latin.uix.theme.SlateColors
import org.futo.inputmethod.latin.uix.theme.SlateFonts
import org.futo.inputmethod.latin.uix.theme.SlateTitleWeight
import org.futo.inputmethod.latin.uix.theme.posterColorsFor
import org.futo.inputmethod.latin.uix.theme.posterReducedMotion
import kotlin.math.pow

// ---------------------------------------------------------------------------------------------
// When the style is active

/** Modern settings style: always on in the signal flavor; other flavors only with a theme that asks for it. */
@Composable
fun usesGboardSettings(): Boolean =
    BuildConfig.FLAVOR == "signal" ||
            LocalKeyboardScheme.current.extended.advancedThemeOptions.gboardSettings

/** True inside the settings navigator (set by SettingsNavigator). Keyboard panels never see it. */
val LocalSlateSettings = staticCompositionLocalOf { false }

/** The Slate settings style applies here: modern style on, and inside the settings screens. */
@Composable
fun slateActive(): Boolean = LocalSlateSettings.current && usesGboardSettings()

/** Slate colors for the current Material scheme (provided by [SlateSettingsTheme]). */
val LocalSlateColors = compositionLocalOf<SlateColors?> { null }

@Composable
fun slateColors(): SlateColors = LocalSlateColors.current ?: posterColorsFor(MaterialTheme.colorScheme)

// ---------------------------------------------------------------------------------------------
// Theme: fixed Slate palette, typography (Slate Sans), shapes

/** Card color for rows. */
@Composable
fun signalCardColor(): Color = slateColors().card

// Poster radii: input 16, row 18, card/tile 24, hero/sheet 28
val SlateShapes = Shapes(
    extraSmall = RoundedCornerShape(11.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Display and titles in Bricolage Grotesque (800), body and labels in Figtree. */
private fun slateTypography(display: FontFamily, text: FontFamily): Typography {
    val b = Typography()
    fun TextStyle.d(spacing: Float) = copy(fontFamily = display, fontWeight = FontWeight.ExtraBold, letterSpacing = spacing.sp)
    fun TextStyle.t() = copy(fontFamily = text)
    return Typography(
        displayLarge = b.displayLarge.d(-2f),
        displayMedium = b.displayMedium.d(-1.6f),
        displaySmall = b.displaySmall.d(-1.2f),
        headlineLarge = b.headlineLarge.d(-1f),
        headlineMedium = b.headlineMedium.d(-0.8f),
        headlineSmall = b.headlineSmall.d(-0.5f),
        titleLarge = b.titleLarge.d(-0.2f),
        titleMedium = b.titleMedium.t().copy(fontWeight = FontWeight.SemiBold),
        titleSmall = b.titleSmall.t().copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = b.bodyLarge.t(),
        bodyMedium = b.bodyMedium.t(),
        bodySmall = b.bodySmall.t(),
        labelLarge = b.labelLarge.t().copy(fontWeight = FontWeight.Bold),
        labelMedium = b.labelMedium.t().copy(fontWeight = FontWeight.SemiBold),
        labelSmall = b.labelSmall.t().copy(fontWeight = FontWeight.SemiBold),
    )
}

/**
 * Settings-only theme layer (hooked into UixThemeAuto): the fixed Slate palette following the
 * system light/dark mode, Slate Sans typography and Slate shapes. The keyboard's own theme stays in
 * LocalKeyboardScheme (keyboard previews still use it).
 */
@Composable
fun SlateSettingsTheme(content: @Composable () -> Unit) {
    if (!usesGboardSettings()) return content()
    val dark = isSystemInDarkTheme()
    val typography = remember { slateTypography(PosterFonts.display, PosterFonts.text) }
    CompositionLocalProvider(LocalSlateColors provides if (dark) PosterDarkColors else PosterLightColors) {
        MaterialTheme(
            colorScheme = if (dark) PosterDarkScheme else PosterLightScheme,
            typography = typography,
            shapes = SlateShapes,
        ) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground, content = content)
        }
    }
}

/** Page color for the system bars of the settings activity (null outside the signal flavor). */
fun slateWindowBackground(context: Context): Int? {
    if (BuildConfig.FLAVOR != "signal") return null
    val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    return (if (night) Poster.Night else Poster.Paper).toArgb()
}

// Text styles (Poster type scale: display 46 / title 40 / body 15.5 / meta 13)
private val PosterDisplayStyle get() = TextStyle(fontFamily = PosterFonts.display, fontWeight = FontWeight.ExtraBold)
private val PosterTextStyle get() = TextStyle(fontFamily = PosterFonts.text)
@Composable fun slatePageTitleStyle() = PosterDisplayStyle.copy(fontSize = 40.sp, lineHeight = 41.sp, letterSpacing = (-1.4).sp)
@Composable fun slateBrandTitleStyle() = PosterDisplayStyle.copy(fontSize = 46.sp, lineHeight = 46.sp, letterSpacing = (-1.84).sp)
@Composable fun slateRowTitle() = PosterTextStyle.copy(fontSize = 15.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
@Composable fun slateRowSubtitle() = PosterTextStyle.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
@Composable fun slateSectionStyle() = PosterDisplayStyle.copy(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.26.sp)
@Composable fun slateBodyStyle() = PosterTextStyle.copy(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
/** Tile and card headings (Bricolage 800, 17sp). */
@Composable fun slateTileTitle() = PosterDisplayStyle.copy(fontSize = 17.sp, lineHeight = 21.sp, letterSpacing = (-0.2).sp)

// ---------------------------------------------------------------------------------------------
// Motion easing: Poster ease-out, cubic-bezier(0.23, 1, 0.32, 1). Page motion is in SlateNavMotion.kt.

internal val EmphasizedEasing = PosterMotion.Ease

// ---------------------------------------------------------------------------------------------
// Cards: flat fill with a 1dp ring (Poster has no lips or shadows). The "keycap" names stay so
// pages and upstream hooks keep compiling; the lip parameter is now the ring color.

val SlateCardRadius = 24.dp
val SlateLip = 0.dp
private val SlateRowGap = 8.dp
private val SlateGroupGapSize = 12.dp
val SlateMargin = 16.dp
private val SlateRing = 1.dp

/**
 * Flat card behind the content: [color] fill with a 1dp ring in [lipColor] (skipped when it equals
 * the fill). Content and ripples are clipped to the card. [lip] and [reserveLip] are kept for callers.
 */
fun Modifier.slateKeycap(
    color: Color,
    lipColor: Color,
    radius: Dp = SlateCardRadius,
    lip: Dp = SlateLip,
    reserveLip: Boolean = true,
): Modifier = this
    .let { if (reserveLip && lip > 0.dp) it.padding(bottom = lip) else it }
    .drawBehind {
        val r = CornerRadius(radius.toPx())
        drawRoundRect(color, size = size, cornerRadius = r)
        if (lipColor != color && lipColor.alpha > 0f) {
            val w = SlateRing.toPx()
            drawRoundRect(
                lipColor,
                topLeft = Offset(w / 2, w / 2),
                size = Size(size.width - w, size.height - w),
                cornerRadius = CornerRadius((radius.toPx() - w / 2).coerceAtLeast(0f)),
                style = androidx.compose.ui.graphics.drawscope.Stroke(w)
            )
        }
    }
    .clip(RoundedCornerShape(radius))

/** A card keycap in the page's card color. */
@Composable
fun Modifier.slateCard(radius: Dp = SlateCardRadius, reserveLip: Boolean = true): Modifier {
    val c = slateColors()
    return slateKeycap(c.card, c.lip, radius, reserveLip = reserveLip)
}

/** A coral keycap (selected state, primary action). */
@Composable
fun Modifier.slateCoralCard(radius: Dp = SlateCardRadius, reserveLip: Boolean = true): Modifier {
    val c = slateColors()
    return slateKeycap(c.fill, c.fillLip, radius, reserveLip = reserveLip)
}

/** Keycap card holding arbitrary content, with the list's side margin. */
@Composable
fun SlateCardBox(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val c = slateColors()
    Column(
        modifier
            .fillMaxWidth()
            .let { if (selected) it.slateCoralCard() else it.slateCard() }
            .let { if (onClick != null) it.clickable { onClick() } else it }
            .padding(contentPadding)
    ) {
        CompositionLocalProvider(LocalContentColor provides if (selected) c.onFill else c.text) { content() }
    }
}

/** Where a row sits. Detached: not laid out by a Slate list, so no card. */
internal enum class CardPos { Detached, Attached }

@Stable
internal class SettingCardSlot {
    var pos by mutableStateOf(CardPos.Detached)
    /** First / last row of a card group (rows next to each other share one card). */
    var first by mutableStateOf(true)
    var last by mutableStateOf(true)
}

/** Draws one row's part of a grouped card: rounded only at the group's ends, ring around the group. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGroupedCard(
    fill: Color, ring: Color, first: Boolean, last: Boolean
) {
    val r = SlateCardRadius.toPx()
    val w = SlateRing.toPx()
    // Extend the rounded rect past the row's open edges and clip, so middle rows are square.
    val top = if (first) 0f else -r - w
    val bottom = if (last) size.height else size.height + r + w
    clipRect(0f, 0f, size.width, size.height) {
        drawRoundRect(fill, topLeft = Offset(0f, top), size = Size(size.width, bottom - top), cornerRadius = CornerRadius(r))
        drawRoundRect(
            ring,
            topLeft = Offset(w / 2, top + w / 2),
            size = Size(size.width - w, bottom - top - w),
            cornerRadius = CornerRadius(r - w / 2),
            style = androidx.compose.ui.graphics.drawscope.Stroke(w)
        )
    }
}

private class GroupedShape(val first: Boolean, val last: Boolean, val radius: Dp) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline {
        val r = with(density) { radius.toPx() }
        val top = if (first) CornerRadius(r) else CornerRadius.Zero
        val bottom = if (last) CornerRadius(r) else CornerRadius.Zero
        return androidx.compose.ui.graphics.Outline.Rounded(
            androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, top, top, bottom, bottom)
        )
    }
}

internal enum class SlateCardMode { None, Auto, InGroup, Lazy }

/** Auto: rows draw their own keycap in a Slate list. Lazy: same in a lazy list (own margin and gap). InGroup: already inside a keycap. */
internal val LocalSlateCardMode = compositionLocalOf { SlateCardMode.None }

/** Lets a row draw itself as a keycap when it sits directly in a Slate list. */
@Composable
internal fun Modifier.slateSelfCard(): Modifier {
    val mode = LocalSlateCardMode.current
    val c = slateColors()
    if (mode == SlateCardMode.Lazy) return this
        .padding(horizontal = SlateMargin)
        .padding(bottom = SlateRowGap)
        .slateKeycap(c.card, c.lip, radius = Poster.RadiusRow)
    if (mode != SlateCardMode.Auto) return this
    val slot = remember { SettingCardSlot() }
    return this
        .layoutId(slot)
        .drawBehind {
            if (slot.pos == CardPos.Attached) drawGroupedCard(c.card, c.lip, slot.first, slot.last)
        }
        .graphicsLayer {
            val attached = slot.pos == CardPos.Attached
            if (attached) shape = GroupedShape(slot.first, slot.last, SlateCardRadius)
            clip = attached
        }
}

/**
 * Column for Slate lists. Children that are cards ([slateSelfCard]) get a 16dp side margin; rows next
 * to each other join one card (rounded at its ends), and anything else between them starts a new card.
 */
@Composable
private fun SlateKeycapColumn(
    modifier: Modifier,
    spacing: Dp,
    horizontalAlignment: Alignment.Horizontal,
    content: @Composable () -> Unit
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val margin = SlateMargin.roundToPx()
        val rowGap = SlateRowGap.roundToPx()
        val lip = SlateLip.roundToPx()
        val gap = spacing.roundToPx()
        val slots = measurables.map { it.layoutId as? SettingCardSlot }

        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val cardConstraints = if (constraints.hasBoundedWidth) {
            loose.copy(maxWidth = (constraints.maxWidth - 2 * margin).coerceAtLeast(0))
        } else loose

        val placeables = measurables.mapIndexed { i, m ->
            m.measure(if (slots[i] != null) cardConstraints else loose)
        }
        // Rows that measure to nothing (hidden settings) don't split a group.
        val cardIdx = slots.indices.filter { slots[it] != null && placeables[it].height > 0 }
        slots.forEachIndexed { i, slot ->
            if (slot == null) return@forEachIndexed
            slot.pos = CardPos.Attached
            val k = cardIdx.indexOf(i)
            fun adjacent(a: Int, b: Int) = (a + 1 until b).all { j -> slots[j] != null || placeables[j].height == 0 }
            slot.first = k <= 0 || !adjacent(cardIdx[k - 1], i)
            slot.last = k < 0 || k == cardIdx.lastIndex || !adjacent(i, cardIdx[k + 1])
        }

        val ys = IntArray(placeables.size)
        var y = 0
        placeables.forEachIndexed { i, p ->
            if (i > 0) {
                val prevCard = slots[i - 1] != null
                y += when {
                    prevCard && slots[i] != null -> 0
                    p.height == 0 -> 0
                    else -> gap
                }
            }
            ys[i] = y
            y += p.height
        }
        if (slots.lastOrNull() != null) y += lip

        val contentWidth = placeables.mapIndexed { i, p -> p.width + if (slots[i] != null) 2 * margin else 0 }.maxOrNull() ?: 0
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else maxOf(contentWidth, constraints.minWidth)
        val height = y.coerceAtLeast(constraints.minHeight).let {
            if (constraints.hasBoundedHeight) it.coerceAtMost(constraints.maxHeight) else it
        }

        layout(width, height) {
            placeables.forEachIndexed { i, p ->
                val x = if (slots[i] != null) margin else horizontalAlignment.align(p.width, width, layoutDirection)
                p.placeRelative(x, ys[i])
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Buttons

/** Round 44dp icon button on a lavender circle (back, search). */
@Composable
fun SlateRoundButton(painter: Painter, contentDescription: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = slateColors()
    Box(
        modifier
            .size(44.dp)
            .drawBehind { drawCircle(c.chip) }
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = contentDescription) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(painter, contentDescription = contentDescription, tint = c.text, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun SlateRoundButton(icon: ImageVector, contentDescription: String?, onClick: () -> Unit, modifier: Modifier = Modifier) =
    SlateRoundButton(androidx.compose.ui.graphics.vector.rememberVectorPainter(icon), contentDescription, onClick, modifier)

@Composable
fun SlateBackButton(navController: NavHostController?) {
    SlateRoundButton(Icons.AutoMirrored.Filled.ArrowBack, "Navigate back", { navController?.navigateUp() })
}

/** Round icon button for the top bar (e.g. search on the home screen). */
@Composable
fun SlateHeaderIconButton(painter: Painter, contentDescription: String, onClick: () -> Unit) =
    SlateRoundButton(painter, contentDescription, onClick)

/**
 * Primary button: a 52dp pill in the strong color (ink with butter text; butter with ink in dark).
 * [coral]: the one hero action of a screen (coral with ink text, 58dp). [secondary]: a quiet lavender pill.
 */
@Composable
fun SlateButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    secondary: Boolean = false,
    icon: Painter? = null,
    onCard: Boolean = false,
    coral: Boolean = false,
    fillOverride: Color? = null,
    contentOverride: Color? = null,
) {
    val c = slateColors()
    val fill = when {
        fillOverride != null -> fillOverride
        secondary -> if (onCard) c.page else c.chip
        coral -> c.fill
        else -> c.strong
    }
    val fg = when {
        contentOverride != null -> contentOverride
        secondary -> c.text
        coral -> c.onFill
        else -> c.onStrong
    }
    val height = if (coral) 58.dp else 52.dp
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    // Disabled: an outlined pill with muted text in the button's own color. Fading the fill
    // instead mixes it with whatever is behind (ink over butter turned olive).
    val disabledTint = if (secondary) c.text else fill
    val fgNow = if (enabled) fg else disabledTint.copy(alpha = 0.5f)
    Row(
        modifier
            .posterPress(source)
            .heightIn(min = height)
            .clip(RoundedCornerShape(50))
            .then(
                if (enabled) Modifier.background(fill)
                else Modifier.border(1.5.dp, disabledTint.copy(alpha = 0.35f), RoundedCornerShape(50))
            )
            .clickable(source, androidx.compose.foundation.LocalIndication.current, enabled = enabled, role = Role.Button) { onClick() }
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fgNow, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text,
            style = TextStyle(fontFamily = PosterFonts.text, fontWeight = FontWeight.Bold, fontSize = if (coral) 17.sp else 16.sp),
            color = fgNow,
            maxLines = 2
        )
    }
}

/**
 * Tile / button press: scale to 0.97 over 100 ms (ease-out) while pressed; nothing with reduced
 * motion. Settings only, never on the keyboard.
 */
@Composable
fun Modifier.posterPress(source: androidx.compose.foundation.interaction.InteractionSource): Modifier {
    val reduced = posterReducedMotion()
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed && !reduced) PosterMotion.PressScale else 1f,
        tween(PosterMotion.PressMs, easing = PosterMotion.Ease),
        label = "posterPress"
    )
    return this.graphicsLayer { scaleX = scale; scaleY = scale }
}

/**
 * Dialogs FUTO puts on the coral (primaryContainer) surface: in Slate they use the card color, where
 * the theme's primary text color and these on-dialog colors pass AA. Null/fallback outside Slate.
 */
@Composable
fun slateDialogContainer(fallback: Color): Color = if (slateActive()) slateColors().card else fallback

@Composable
fun slateOnDialog(fallback: Color): Color = if (slateActive()) slateColors().text else fallback

/** Quiet text-only action in the accent text color. */
@Composable
fun SlateTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color? = null) {
    val c = slateColors()
    Box(
        modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button) { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp), color = color ?: c.accentText)
    }
}

// ---------------------------------------------------------------------------------------------
// Header: pinned bar (back button, collapsed title, actions) + large title that scrolls into it

private val SlateBarHeight = 60.dp

@Stable
class SlateHeaderState {
    internal var owner by mutableStateOf<Any?>(null) // state, so a page header that was waiting takes over when the old one leaves
    var active by mutableStateOf(false)
    var title by mutableStateOf("")
    var showBack by mutableStateOf(false)
    var actions by mutableStateOf<(@Composable RowScope.() -> Unit)?>(null)
    var collapsed by mutableStateOf(false)
    var barBottom by mutableFloatStateOf(0f)
    var navController: NavHostController? = null
}

val LocalSlateHeader = compositionLocalOf<SlateHeaderState?> { null }

@Composable
private fun SlateBarRow(
    title: String,
    titleAlpha: Float,
    showBack: Boolean,
    navController: NavHostController?,
    actions: (@Composable RowScope.() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().height(SlateBarHeight).padding(horizontal = SlateMargin),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showBack) {
            SlateBackButton(navController)
            Spacer(Modifier.width(12.dp))
        } else {
            Spacer(Modifier.width(6.dp))
        }
        Text(
            title,
            style = slateTileTitle().copy(fontSize = 19.sp),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).graphicsLayer { alpha = titleAlpha }
        )
        if (actions != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                actions()
            }
        }
    }
}

/** The pinned bar drawn over the top of a Slate list. Shows the collapsed title once the large one has scrolled under it. */
@Composable
private fun SlateTopBar(header: SlateHeaderState) {
    if (!header.active) return
    val c = slateColors()
    val collapsed = header.collapsed
    val titleAlpha by animateFloatAsState(if (collapsed) 1f else 0f, tween(200), label = "slateTitleAlpha")
    val lineAlpha by animateFloatAsState(if (collapsed) 1f else 0f, tween(200), label = "slateBarLine")
    SlateBarRow(
        title = header.title,
        titleAlpha = titleAlpha,
        showBack = header.showBack,
        navController = header.navController,
        actions = header.actions,
        modifier = Modifier
            .background(c.page)
            .drawBehind {
                val h = 1.dp.toPx()
                drawRect(c.lip.copy(alpha = lineAlpha), topLeft = Offset(0f, size.height - h), size = Size(size.width, h))
            }
            .onGloballyPositioned { header.barBottom = it.positionInWindow().y + it.size.height }
    )
}

/**
 * Page header: large 30sp title under a pinned bar with a round back button. Inside a Slate list
 * the bar stays pinned and the title collapses into it on scroll; elsewhere both are drawn inline.
 */
@Composable
fun SlatePageHeader(
    title: String,
    showBack: Boolean,
    navController: NavHostController?,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val header = LocalSlateHeader.current
    val token = remember { Any() }
    val hosted = header != null && (header.owner == null || header.owner === token)
    if (hosted) {
        header!!.owner = token
        header.active = true
        header.title = title
        header.showBack = showBack
        header.navController = navController
        header.actions = actions
        DisposableEffect(header) {
            onDispose {
                if (header.owner === token) {
                    header.owner = null
                    header.active = false
                    header.actions = null
                }
            }
        }
    }

    val probe = if (hosted) Modifier.onGloballyPositioned {
        val bottom = it.positionInWindow().y + it.size.height
        header!!.collapsed = bottom < header.barBottom + 1f
    } else Modifier

    Column(Modifier.fillMaxWidth()) {
        if (hosted) {
            Spacer(Modifier.height(SlateBarHeight))
        } else {
            SlateBarRow(title = "", titleAlpha = 0f, showBack = showBack, navController = navController, actions = actions)
        }
        if (title.isNotBlank()) {
            Text(
                title,
                style = slatePageTitleStyle(),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = probe.padding(start = SlateMargin, end = 24.dp, top = 6.dp, bottom = 14.dp)
            )
        } else {
            Spacer(probe.height(8.dp))
        }
    }
}

/** Section label between groups: Bricolage 800, 13sp, uppercase, secondary color. */
@Composable
fun SlateSectionHeader(title: String) {
    if (title.isBlank()) return
    val inCard = LocalSlateCardMode.current == SlateCardMode.InGroup
    Text(
        title.uppercase(),
        style = slateSectionStyle(),
        color = slateColors().sub,
        modifier = Modifier.fillMaxWidth().padding(
            start = if (inCard) 16.dp else SlateMargin + 4.dp,
            end = 24.dp,
            top = if (inCard) 12.dp else 22.dp,
            bottom = 10.dp
        )
    )
}

/** Legacy large-title bar, still used outside the settings screens. */
@Composable
fun SignalScreenTitle(title: String, showBack: Boolean, navController: NavHostController?) {
    Column(Modifier.fillMaxWidth()) {
        if (showBack) {
            Box(Modifier.padding(start = SlateMargin, top = 10.dp)) { SlateBackButton(navController) }
        } else {
            Spacer(Modifier.height(24.dp))
        }
        Text(
            title,
            style = slatePageTitleStyle(),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 22.dp, end = 24.dp, top = 12.dp, bottom = 16.dp)
        )
    }
}

/** Large title style (legacy, non-settings use). */
val SignalLargeTitle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = SlateTitleWeight,
    fontSize = 30.sp,
    lineHeight = 36.sp,
    letterSpacing = (-0.5).sp,
)

// ---------------------------------------------------------------------------------------------
// Lists

/** Slate version of ScrollableList: keycap column under a pinned, collapsing top bar. */
@Composable
internal fun SlateScrollableList(
    modifier: Modifier,
    spacing: Dp,
    horizontalAlignment: Alignment.Horizontal,
    content: @Composable () -> Unit
) {
    val scrollState = rememberScrollState()
    val header = remember { SlateHeaderState() }
    val iconGutter = remember { mutableStateOf(false) }
    Box(modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalSlateHeader provides header,
            LocalSlateCardMode provides SlateCardMode.Auto,
            LocalSlateIconGutter provides iconGutter
        ) {
            SlateKeycapColumn(
                Modifier.fillMaxSize().verticalScroll(scrollState),
                spacing,
                horizontalAlignment,
                content
            )
        }
        CompositionLocalProvider(LocalSlateHeader provides null) {
            SlateTopBar(header)
        }
    }
}

/**
 * Renders a menu as card rows outside a Slate list: rows next to each other share one card.
 * Decoration-only entries (titles, tips, gaps) are drawn between them.
 */
@Composable
fun UserSettingsMenu.renderGrouped() {
    val visible = settings.filter { it.visibilityCheck?.invoke() != false }
    val c = slateColors()
    Column(Modifier.fillMaxWidth().padding(horizontal = SlateMargin)) {
        visible.forEachIndexed { i, setting ->
            if (setting.name == 0) {
                setting.component()
            } else {
                val first = i == 0 || visible[i - 1].name == 0
                val last = i == visible.lastIndex || visible[i + 1].name == 0
                Column(
                    Modifier
                        .fillMaxWidth()
                        .drawBehind { drawGroupedCard(c.card, c.lip, first, last) }
                        .clip(GroupedShape(first, last, SlateCardRadius))
                ) {
                    CompositionLocalProvider(LocalSlateCardMode provides SlateCardMode.InGroup) {
                        setting.component()
                    }
                }
            }
        }
    }
}

/** Gap that splits keycap rows into groups (nothing outside the Slate style). */
@Composable
fun SlateGroupGap() {
    if (slateActive()) Spacer(Modifier.height(SlateGroupGapSize - SlateLip))
}

/** Emits its children straight into a Slate list (so each row is a keycap); a plain Column elsewhere. */
@Composable
fun SlateFlatColumn(content: @Composable () -> Unit) {
    if (LocalSlateCardMode.current == SlateCardMode.Auto) content() else Column { content() }
}

/** Slate menu rendering: rows straight into a Slate list, or explicit keycaps elsewhere. */
@Composable
internal fun UserSettingsMenu.renderSlate(showBack: Boolean, showTitle: Boolean, navController: NavHostController?) {
    if (showTitle) {
        val title = androidx.compose.ui.res.stringResource(title)
        if (showBack) SlatePageHeader(title, true, navController) else SlateSectionHeader(title)
    }
    if (LocalSlateCardMode.current == SlateCardMode.Auto) {
        settings.forEach { if (it.visibilityCheck?.invoke() != false) it.component() }
    } else {
        renderGrouped()
    }
}

// ---------------------------------------------------------------------------------------------
// Rows

/**
 * Flat switch: 46x28 track (ink when on, butter thumb; lavender when off, white thumb).
 * With [onCheckedChange] null the row handles the click.
 */
@Composable
fun SlateSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, enabled: Boolean = true, onCoral: Boolean = false) {
    val c = slateColors()
    val ms = if (posterReducedMotion()) 0 else 160
    val thumbX by animateDpAsState(if (checked) 22.dp else 4.dp, tween(ms, easing = EmphasizedEasing), label = "slateThumb")
    val track by animateColorAsState(
        when {
            checked && onCoral -> Poster.Ink
            checked -> c.switchOn
            else -> c.track
        }, tween(ms), label = "slateTrack"
    )
    val thumb = when {
        checked -> c.switchThumbOn
        else -> c.switchThumbOff
    }
    Box(
        Modifier
            .alpha(if (enabled) 1f else 0.4f)
            .size(46.dp, 28.dp)
            .clip(CircleShape)
            .background(track)
            .let {
                if (onCheckedChange != null) it.toggleable(value = checked, enabled = enabled, role = Role.Switch) { v -> onCheckedChange(v) }
                else it
            }
    ) {
        Canvas(Modifier.offset(x = thumbX, y = 4.dp).size(20.dp)) {
            drawCircle(thumb, radius = size.minDimension / 2)
        }
    }
}

/** Soft tint for a row icon's squircle, picked from the row's title so it stays the same everywhere. */
@Composable
fun slateIconTint(key: Any?): Color {
    val tints = slateColors().tints
    val h = key?.hashCode() ?: 0
    return tints[((h % tints.size) + tints.size) % tints.size]
}

/** 34dp squircle (11dp corners) in a soft tint, holding a row's 20dp line icon. */
@Composable
fun SlateIconSquircle(tint: Color, content: @Composable () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(RoundedCornerShape(Poster.RadiusIcon)).background(tint),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides slateColors().icon) { content() }
    }
}

/** Leading row icon: a 20dp line glyph in ink on a tinted squircle. */
@Composable
fun SlateRowIcon(painter: Painter, key: Any? = null) {
    SlateIconSquircle(slateIconTint(key ?: painter)) {
        Icon(painter, contentDescription = null, tint = slateColors().icon, modifier = Modifier.size(20.dp))
    }
}

/** A toggle's leading icon on a tinted squircle when the Slate style is on; unchanged otherwise. */
@Composable
fun slateWrapIcon(icon: (@Composable () -> Unit)?, key: Any? = null): (@Composable () -> Unit)? {
    if (icon == null || !slateActive()) return icon
    val tint = slateIconTint(key)
    val wrapped: @Composable () -> Unit = {
        SlateIconSquircle(tint) {
            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) { icon() }
        }
    }
    return wrapped
}

/** Width of a row's leading icon (the tinted squircle). */
private val SlateIconSlot = 34.dp

/**
 * Per page: set once any row on it has an icon, so rows without one indent to line up.
 * Pages where no row has an icon keep their text at the edge.
 */
internal val LocalSlateIconGutter = compositionLocalOf<androidx.compose.runtime.MutableState<Boolean>?> { null }

@Composable
internal fun SlateSettingItem(
    title: String,
    modifier: Modifier,
    subtitle: String?,
    onClick: (() -> Unit)?,
    icon: (@Composable () -> Unit)?,
    disabled: Boolean,
    subcontent: (@Composable () -> Unit)?,
    compact: Boolean,
    onSubmenuNavigate: (() -> Unit)?,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = slateColors()
    val scheme = MaterialTheme.colorScheme
    val local = LocalContentColor.current
    val onColored = local != c.text && (local == scheme.onPrimary || local == scheme.onSecondary || local == scheme.onTertiary)
    val textColor = if (onColored) local else c.text
    val subTextColor = if (onColored) local.copy(alpha = 0.8f) else c.sub

    val mainClick = onSubmenuNavigate ?: onClick
    Row(
        modifier
            .slateSelfCard()
            .fillMaxWidth()
            .heightIn(min = if (compact) 50.dp else Poster.ListRow)
            .let { if (mainClick != null) it.clickable(enabled = !disabled) { mainClick() } else it }
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(14.dp))
        val gutter = LocalSlateIconGutter.current
        if (icon != null) {
            if (gutter != null && !gutter.value) SideEffect { gutter.value = true }
            Box(Modifier.defaultMinSize(minWidth = SlateIconSlot).alpha(if (disabled) 0.5f else 1f), contentAlignment = Alignment.Center) {
                CompositionLocalProvider(LocalContentColor provides c.icon) { icon() }
            }
            Spacer(Modifier.width(12.dp))
        } else if (gutter?.value == true) {
            // Another row on this page has an icon: line the text up with it
            Spacer(Modifier.width(SlateIconSlot + 12.dp))
        }
        Column(
            Modifier
                .weight(1f)
                .padding(vertical = if (compact) 9.dp else 12.dp)
                .alpha(if (disabled) 0.5f else 1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(title, style = slateRowTitle(), color = textColor)
            if (subtitle != null) {
                Text(subtitle, style = slateRowSubtitle(), color = subTextColor)
            } else if (subcontent != null) {
                CompositionLocalProvider(LocalContentColor provides subTextColor, LocalTextStyle provides slateRowSubtitle()) {
                    // Min height: the row measures at its min intrinsic height, and fill-height content
                    // (the swipe page's suggestion-bar previews) would otherwise collapse to nothing.
                    Box(Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 32.dp), propagateMinConstraints = true) {
                        subcontent()
                    }
                }
            }
        }
        if (onSubmenuNavigate != null) {
            Spacer(Modifier.width(12.dp))
            VerticalDivider(Modifier.height(28.dp), color = c.lip)
            Row(
                Modifier
                    .fillMaxHeight()
                    .let { if (onClick != null) it.clickable(enabled = !disabled) { onClick() } else it }
                    .padding(start = 14.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(contentAlignment = Alignment.Center) { content() }
            }
        } else {
            SlateTrailingSlot {
                CompositionLocalProvider(LocalContentColor provides c.sub) { content() }
            }
        }
    }
}

/**
 * A row's trailing control with 12dp before and 16dp after it. Empty content takes no space, so
 * a row with nothing on the right keeps a symmetric 16dp end margin (e.g. dropdown rows).
 */
@Composable
private fun SlateTrailingSlot(content: @Composable BoxScope.() -> Unit) {
    Layout(content = { Box(contentAlignment = Alignment.Center) { content() } }) { measurables, constraints ->
        val p = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
        val start = 12.dp.roundToPx()
        val end = 16.dp.roundToPx()
        if (p.width == 0) {
            layout(end, p.height) {}
        } else {
            layout(start + p.width + end, p.height) { p.placeRelative(start, 0) }
        }
    }
}

@Composable
internal fun SlateNavigationItem(
    title: String,
    style: NavigationItemStyle,
    navigate: () -> Unit,
    icon: Painter?,
    subtitle: String?,
    compact: Boolean
) {
    val iconSlot: (@Composable () -> Unit)? = if (icon != null) {
        { SlateRowIcon(icon, title) }
    } else null
    SettingItem(title = title, subtitle = subtitle, onClick = navigate, compact = compact, icon = iconSlot) {
        val tint = if (slateColors().isLight) Poster.Ink3 else Poster.NightInk3
        when (style) {
            NavigationItemStyle.Misc -> Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = tint)
            NavigationItemStyle.Mail -> Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            NavigationItemStyle.ExternalLink -> Icon(painterResource(R.drawable.external_link), contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            else -> {}
        }
    }
}

/** Big "main switch" card: coral with ink text when on, a plain card when off. */
@Composable
internal fun SlatePrimaryToggle(title: String, enabled: Boolean, setValue: (Boolean) -> Unit, semantics: Modifier) {
    val c = slateColors()
    Row(
        Modifier
            .padding(horizontal = SlateMargin, vertical = 6.dp)
            .fillMaxWidth()
            .then(semantics)
            .let { if (enabled) it.slateCoralCard(radius = Poster.RadiusCard) else it.slateCard(radius = Poster.RadiusCard) }
            .clickable { setValue(!enabled) }
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = slateTileTitle().copy(fontSize = 19.sp),
            color = if (enabled) c.onFill else c.text,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(16.dp))
        SlateSwitch(checked = enabled, onCheckedChange = null, onCoral = enabled)
    }
}

/** Tip keycap with a leading outline icon (info, or warning on a soft red card). */
@Composable
internal fun SlateTip(text: String, warning: Boolean) {
    val c = slateColors()
    val bg = if (warning) c.warningCard else c.card
    val fg = if (warning) c.onWarningCard else c.text
    val iconTint = if (warning) c.warningIcon else c.icon
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = SlateMargin, vertical = 6.dp)
            .slateKeycap(bg, if (warning) bg else c.lip, radius = Poster.RadiusRow)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Icon(
            if (warning) Icons.Outlined.Warning else Icons.Outlined.Info,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.padding(top = 1.dp).size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(text, style = slateBodyStyle().copy(fontSize = 14.sp, lineHeight = 20.sp), color = fg)
    }
}

@Composable
fun slateTextFieldColors() = slateColors().let { c ->
    OutlinedTextFieldDefaults.colors(
        focusedContainerColor = c.card,
        unfocusedContainerColor = c.card,
        disabledContainerColor = c.card,
        focusedBorderColor = c.text,
        unfocusedBorderColor = c.lip,
        cursorColor = c.fill,
        focusedLabelColor = c.accentText,
        unfocusedLabelColor = c.sub,
        focusedTextColor = c.text,
        unfocusedTextColor = c.text,
        focusedPlaceholderColor = c.sub,
        unfocusedPlaceholderColor = c.sub,
    )
}

/** Text field setting: outlined field in card color with the title as its label. */
@Composable
internal fun SlateTextField(title: String, placeholder: String, value: String, onValueChange: (String) -> Unit) {
    val inCard = LocalSlateCardMode.current == SlateCardMode.InGroup
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(title) },
        placeholder = { Text(placeholder) },
        shape = RoundedCornerShape(Poster.RadiusInput),
        colors = slateTextFieldColors(),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (inCard) 16.dp else SlateMargin, vertical = 6.dp)
    )
}

/** Slider: 6dp lavender track with an indigo fill, white thumb with an ink ring. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlateSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val c = slateColors()
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        enabled = enabled,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = c.accentText, inactiveTrackColor = c.track),
        modifier = modifier,
        thumb = {
            Canvas(Modifier.size(22.dp)) {
                val r = 10.dp.toPx()
                drawCircle(c.text, radius = r)
                drawCircle(if (c.isLight) Color.White else Poster.Butter, radius = r - 2.dp.toPx())
            }
        },
        track = { state ->
            Canvas(Modifier.fillMaxWidth().height(6.dp)) {
                val span = state.valueRange.endInclusive - state.valueRange.start
                val frac = if (span <= 0f) 0f else ((state.value - state.valueRange.start) / span).coerceIn(0f, 1f)
                val r = CornerRadius(size.height / 2)
                drawRoundRect(c.track, cornerRadius = r)
                drawRoundRect(c.accentText, size = Size(size.width * frac, size.height), cornerRadius = r)
            }
        }
    )
}

/** Slider setting as a keycap: title with the value at the end (tap it to type a number), then the slider. */
@Composable
internal fun <T : Number> SlateSliderItem(
    title: String,
    item: DataStoreItem<T>,
    default: T,
    range: ClosedFloatingPointRange<Float>,
    transform: (Float) -> T,
    indicator: (T) -> String,
    hardRange: ClosedFloatingPointRange<Float>,
    power: Float,
    subtitle: String?,
    steps: Int,
) {
    val c = slateColors()
    val (value, setValue) = item
    var virtualValue by remember {
        mutableFloatStateOf(value.toFloat().let {
            if (it == Float.POSITIVE_INFINITY || it == Float.NEGATIVE_INFINITY) it else it.pow(1.0f / power)
        })
    }
    var isTextFieldVisible by remember { mutableStateOf(false) }
    var hasTextFieldFocusedYet by remember { mutableStateOf(false) }
    var textFieldValue by remember(value) {
        val s = value.toString()
        mutableStateOf(TextFieldValue(s, selection = TextRange(0, s.length)))
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(isTextFieldVisible) {
        if (isTextFieldVisible) focusRequester.requestFocus()
    }

    val apply = {
        if (isTextFieldVisible) {
            val number = textFieldValue.text.trim().toFloatOrNull()
            val newValue = if (number != null) transform(number.coerceIn(hardRange)) else default
            setValue(newValue)
            virtualValue = newValue.toFloat().pow(1.0f / power)
            isTextFieldVisible = false
            textFieldValue = TextFieldValue()
        }
    }

    Column(
        Modifier
            .slateSelfCard()
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = slateRowTitle(), color = c.text, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            val pill = Modifier
                .heightIn(min = 32.dp)
                .clip(RoundedCornerShape(10.dp))
            if (isTextFieldVisible) {
                BasicTextField(
                    value = textFieldValue,
                    onValueChange = { textFieldValue = it },
                    modifier = pill
                        .background(c.chip)
                        .width(96.dp)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .focusRequester(focusRequester)
                        .onFocusChanged {
                            if (it.isFocused) hasTextFieldFocusedYet = true
                            else if (hasTextFieldFocusedYet) apply()
                        },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    keyboardActions = KeyboardActions(onDone = { apply() }),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.labelLarge.copy(color = c.text),
                    cursorBrush = SolidColor(c.accentText)
                )
            } else {
                Box(
                    pill
                        .clickable {
                            hasTextFieldFocusedYet = false
                            isTextFieldVisible = true
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(indicator(value), style = slateRowSubtitle().copy(fontWeight = FontWeight.Medium), color = c.sub)
                }
            }
        }
        if (subtitle != null) {
            Text(subtitle, style = slateRowSubtitle(), color = c.sub, modifier = Modifier.padding(top = 2.dp))
        }
        SlateSlider(
            value = virtualValue,
            onValueChange = {
                virtualValue = it
                setValue(transform(it.pow(power)))
            },
            valueRange = range.start.pow(1.0f / power)..range.endInclusive.pow(1.0f / power),
            enabled = !isTextFieldVisible,
            steps = steps,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Helpers for pages with their own layout

/** Wraps a setting row in its own keycap when it is not inside a Slate list (e.g. a LazyColumn). */
@Composable
fun SlateRowCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val mode = LocalSlateCardMode.current
    if (mode == SlateCardMode.Auto || mode == SlateCardMode.Lazy) return content()
    Column(
        modifier
            .padding(horizontal = SlateMargin)
            .padding(bottom = SlateRowGap)
            .fillMaxWidth()
            .slateCard(radius = Poster.RadiusRow)
    ) {
        CompositionLocalProvider(LocalSlateCardMode provides SlateCardMode.InGroup) { content() }
    }
}

/** Container color of the shared settings text field (null: FUTO's own). */
@Composable
fun slateTextEditColor(error: Boolean): Color? {
    if (!slateActive()) return null
    val c = slateColors()
    return if (error) c.warningCard else c.card
}

/** Border of the shared settings text field (null: FUTO's own). */
@Composable
fun slateTextEditBorder(error: Boolean): androidx.compose.foundation.BorderStroke? {
    if (!slateActive()) return null
    val c = slateColors()
    return androidx.compose.foundation.BorderStroke(1.5.dp, if (error) c.warningIcon else c.text)
}

/** Rows inside [content] (a LazyColumn page) draw themselves as keycaps with the list margin. */
@Composable
fun SlateLazyRows(content: @Composable () -> Unit) {
    if (!slateActive()) return content()
    CompositionLocalProvider(LocalSlateCardMode provides SlateCardMode.Lazy, content = content)
}

/** Frame for preview tiles (layout and theme previews): a keycap with the list margin; FUTO's frame otherwise. */
@Composable
fun Modifier.slatePreviewFrame(fallback: Modifier.() -> Modifier): Modifier {
    if (!slateActive()) return fallback()
    return this
        .padding(horizontal = SlateMargin, vertical = 4.dp)
        .fillMaxWidth()
        .slateCard()
}

/** Keycap card for a block of content (payment notices and the like), max 560dp wide, centered. */
@Composable
fun SlateContentCard(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val c = slateColors()
    Box(Modifier.fillMaxWidth().padding(horizontal = SlateMargin, vertical = 4.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .slateCard(radius = Poster.RadiusCard)
                .let { if (onClick != null) it.clickable { onClick() } else it }
                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompositionLocalProvider(LocalContentColor provides c.text) { content() }
        }
    }
}

/** Label / value details (e.g. a model's metadata) as one keycap with thin dividers. */
@Composable
fun SlateDetailsCard(rows: List<List<String>>) {
    val c = slateColors()
    Column(
        Modifier
            .padding(horizontal = SlateMargin)
            .fillMaxWidth()
            .slateCard()
    ) {
        rows.forEachIndexed { i, row ->
            if (i > 0) androidx.compose.material3.HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = 1.dp, color = c.lip.copy(alpha = 0.7f))
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(row.getOrElse(0) { "" }, style = slateRowSubtitle(), color = c.sub)
                Text(row.drop(1).joinToString(" "), style = slateRowTitle().copy(fontWeight = FontWeight.Normal), color = c.text)
            }
        }
    }
}

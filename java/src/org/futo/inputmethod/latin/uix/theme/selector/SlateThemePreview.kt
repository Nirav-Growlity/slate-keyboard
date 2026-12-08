package org.futo.inputmethod.latin.uix.theme.selector

// Slate: theme picker tile, used in Settings > Theme and in the keyboard's theme panel. A small
// keyboard drawn with keycaps (with the theme's lip, if it has one), a coral Enter, the theme name
// on a strip, and a coral ring plus check badge when selected. "Slate auto" shows light and dark
// halves. Hooked from ThemePicker.kt with one line per entry point.

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.futo.inputmethod.latin.uix.KeyboardBackground
import org.futo.inputmethod.latin.uix.KeyboardColorScheme
import org.futo.inputmethod.latin.uix.theme.Slate
import org.futo.inputmethod.latin.uix.theme.SlateFonts
import org.futo.inputmethod.latin.uix.theme.presets.SlateDarkTheme
import org.futo.inputmethod.latin.uix.theme.presets.SlateLightTheme

private val TileShape = RoundedCornerShape(14.dp)

/** Mini keyboard: three rows of keycaps, a spacebar and a coral (theme primary) Enter. */
@Composable
private fun MiniKeys(colors: KeyboardColorScheme, modifier: Modifier) {
    val advanced = colors.extended.advancedThemeOptions
    val key = colors.keyboardContainer
    val function = colors.keyboardContainerVariant
    val lip = advanced.keyLipColor ?: Color.Black.copy(alpha = 0.18f).compositeOver(key)
    val action = colors.primary
    val actionLip = advanced.actionKeyLipColor ?: Color.Black.copy(alpha = 0.18f).compositeOver(action)
    Canvas(modifier) {
        val gap = 3.dp.toPx()
        val rows = 4
        val rowH = (size.height - gap * (rows - 1)) / rows
        val lipH = 1.5.dp.toPx()
        val r = CornerRadius(3.dp.toPx())
        fun cap(x: Float, y: Float, w: Float, c: Color, l: Color) {
            drawRoundRect(l, topLeft = Offset(x, y + lipH), size = Size(w, rowH - lipH), cornerRadius = r)
            drawRoundRect(c, topLeft = Offset(x, y), size = Size(w, rowH - lipH), cornerRadius = r)
        }
        val cols = 10
        val keyW = (size.width - gap * (cols - 1)) / cols
        for (row in 0 until 3) {
            val y = row * (rowH + gap)
            val n = if (row == 0) 10 else 9
            val start = (size.width - (n * keyW + (n - 1) * gap)) / 2
            for (i in 0 until n) {
                val isFn = row == 2 && (i == 0 || i == n - 1)
                cap(start + i * (keyW + gap), y, keyW, if (isFn) function else key, lip)
            }
        }
        val y = 3 * (rowH + gap)
        val fnW = keyW * 1.6f
        cap(0f, y, fnW, function, lip)
        cap(fnW + gap, y, keyW, key, lip)
        val spaceX = fnW + keyW + gap * 2
        val enterW = keyW * 1.6f
        val spaceW = size.width - spaceX - gap * 2 - keyW - enterW
        cap(spaceX, y, spaceW, key, lip)
        cap(spaceX + spaceW + gap, y, keyW, key, lip)
        cap(size.width - enterW, y, enterW, action, actionLip)
    }
}

@Composable
private fun TileBody(colors: KeyboardColorScheme, name: String) {
    Box(Modifier.fillMaxSize()) {
        KeyboardBackground(colors, useThumbnail = true)
        Text(
            text = name,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = SlateFonts.family, fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
            color = colors.onBackground,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(colors.keyboardSurfaceDim.copy(alpha = if (colors.extended.advancedThemeOptions.thumbnailImage == null) 1f else 0.4f))
                .padding(horizontal = 6.dp, vertical = 5.dp)
        )
        MiniKeys(
            colors,
            Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                .fillMaxWidth()
                .height(78.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TileFrame(isSelected: Boolean, modifier: Modifier, onLongClick: (() -> Unit)?, onClick: () -> Unit, content: @Composable () -> Unit) {
    val outline = MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier
            .padding(10.dp)
            .height(128.dp)
            .semantics { selected = isSelected }
            .border(if (isSelected) 3.dp else 1.dp, if (isSelected) Slate.Coral else outline, TileShape)
            .padding(if (isSelected) 3.dp else 0.dp)
            .clip(if (isSelected) RoundedCornerShape(11.dp) else TileShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, role = Role.RadioButton)
    ) {
        content()
        if (isSelected) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Slate.Coral),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = Slate.Ink, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
internal fun SlateThemeTile(
    colors: KeyboardColorScheme,
    name: String,
    isSelected: Boolean,
    modifier: Modifier,
    onLongClick: (() -> Unit)?,
    onClick: () -> Unit
) {
    TileFrame(isSelected, modifier, onLongClick, onClick) { TileBody(colors, name) }
}

/** "Slate auto": the light theme on the left, the dark one on the right, split diagonally. */
@Composable
internal fun SlateAutoThemeTile(name: String, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit, poster: Boolean = false) {
    val context = LocalContext.current
    val light = remember(poster) { (if (poster) org.futo.inputmethod.latin.uix.theme.presets.PosterLightTheme else SlateLightTheme).obtainColors(context) }
    val dark = remember(poster) { (if (poster) org.futo.inputmethod.latin.uix.theme.presets.PosterDarkTheme else SlateDarkTheme).obtainColors(context) }
    TileFrame(isSelected, modifier, null, onClick) {
        Box(Modifier.fillMaxSize()) {
            TileBody(light, name)
            Box(Modifier.fillMaxSize().clip(GenericShape { size, _ ->
                addPath(Path().apply {
                    moveTo(size.width * 0.62f, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width, size.height)
                    lineTo(size.width * 0.38f, size.height)
                    close()
                })
            })) {
                TileBody(dark, name)
            }
        }
    }
}

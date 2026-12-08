package org.futo.inputmethod.latin.uix

// Slate: keyboard panel chrome. Same behavior as FUTO's, restyled as keycaps in the keyboard theme's
// own colors (so any theme still looks right): the action window title bar with round keycap
// buttons, the suggestion-bar notice as a pill with a coral dot, action tiles with a lip, and pill
// tabs with a selected state. Hooked from upstream files with one line each.

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.futo.inputmethod.latin.R
import org.futo.inputmethod.latin.uix.theme.SlateFonts

/** Lip color for panel keycaps: the theme's key lip, or a darker shade of the key color. */
@Composable
fun slatePanelLip(base: Color = LocalKeyboardScheme.current.keyboardContainer): Color =
    if (LocalKeyboardScheme.current.extended.advancedThemeOptions.posterKeys) Color.Transparent // Slate Poster: flat, no lips or borders
    else LocalKeyboardScheme.current.extended.advancedThemeOptions.keyLipColor
        ?: Color.Black.copy(alpha = 0.22f).compositeOver(base)

fun Modifier.slatePanelKeycap(color: Color, lip: Color, radius: Dp, lipHeight: Dp = 2.dp): Modifier = this
    .padding(bottom = lipHeight)
    .drawBehind {
        val r = CornerRadius(radius.toPx())
        drawRoundRect(lip, topLeft = Offset(0f, lipHeight.toPx()), size = size, cornerRadius = r)
        drawRoundRect(color, size = size, cornerRadius = r)
    }
    .clip(RoundedCornerShape(radius))

private val PanelTitleStyle = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp)

/** Round 36dp keycap button for panel bars. */
@Composable
fun SlatePanelRoundButton(icon: Int, contentDescription: String?, onClick: () -> Unit) {
    val k = LocalKeyboardScheme.current
    Box(
        Modifier
            .padding(horizontal = 4.dp)
            .slatePanelKeycap(k.keyboardContainer, slatePanelLip(), radius = 18.dp)
            .size(36.dp)
            .clickable(role = Role.Button, onClickLabel = contentDescription) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(painterResource(icon), contentDescription = contentDescription, tint = k.onKeyboardContainer, modifier = Modifier.size(20.dp))
    }
}

/** Action window title bar: round back button, the window's title row, round dock button. */
@Composable
fun SlateActionWindowBar(
    windowTitleBar: @Composable RowScope.() -> Unit,
    canExpand: Boolean,
    onBack: () -> Unit,
    onExpand: () -> Unit
) {
    val k = LocalKeyboardScheme.current
    Row(
        Modifier.fillMaxSize().safeKeyboardPadding().padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SlatePanelRoundButton(R.drawable.arrow_left_26, stringResource(R.string.keyboard_actionbar_return_from_action_window_talkback), onBack)
        Spacer(Modifier.width(6.dp))
        CompositionLocalProvider(
            LocalTextStyle provides PanelTitleStyle.copy(fontFamily = SlateFonts.family),
            LocalContentColor provides k.onBackground
        ) {
            windowTitleBar()
        }
        if (canExpand) {
            SlatePanelRoundButton(R.drawable.arrow_up, stringResource(R.string.keyboard_actionbar_dock_action_window_above_keyboard_talkback), onExpand)
        }
    }
}

/** Suggestion-bar notice (e.g. "Update available"): a pill with a coral dot; tap opens, x dismisses. */
@Composable
fun RowScope.SlateImportantNoticeView(importantNotice: ImportantNotice) {
    val context = LocalContext.current
    val k = LocalKeyboardScheme.current
    Row(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .padding(start = 4.dp, end = 6.dp, top = 5.dp, bottom = 5.dp)
            .slatePanelKeycap(k.keyboardContainer, slatePanelLip(), radius = 12.dp)
            .clickable(role = Role.Button) { importantNotice.onOpen(context) }
            .padding(start = 12.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(k.primary))
        Spacer(Modifier.width(8.dp))
        Text(
            importantNotice.getText(),
            style = TextStyle(fontFamily = SlateFonts.family, fontSize = 13.5.sp, fontWeight = FontWeight.Medium),
            color = k.onKeyboardContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button) { importantNotice.onDismiss(context) },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painterResource(R.drawable.close),
                contentDescription = stringResource(R.string.keyboard_actionbar_dismiss_important_notice_talkback),
                tint = k.onKeyboardContainer.copy(alpha = 0.75f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/** Tile in the More-actions grid (and the actions editor): a keycap with icon and label. */
@Composable
fun SlateActionItem(action: Action, modifier: Modifier, dragIcon: Boolean, dragIconModifier: Modifier) {
    val k = LocalKeyboardScheme.current
    // In the settings app (Edit actions) the tiles follow the settings palette, not the keyboard theme
    val settings = if (org.futo.inputmethod.latin.uix.settings.slateActive()) org.futo.inputmethod.latin.uix.settings.slateColors() else null
    val tile = settings?.card ?: k.keyboardContainer
    val tileLip = settings?.lip ?: slatePanelLip()
    val onTile = settings?.text ?: k.onKeyboardContainer
    Box(
        modifier
            .fillMaxWidth()
            .height(92.dp)
            .slatePanelKeycap(tile, tileLip, radius = 16.dp, lipHeight = 2.5.dp)
            .padding(8.dp)
    ) {
        CompositionLocalProvider(LocalContentColor provides onTile) {
            if (dragIcon) {
                Icon(
                    painterResource(R.drawable.move),
                    contentDescription = null,
                    modifier = dragIconModifier.size(16.dp).align(Alignment.TopEnd),
                    tint = onTile.copy(alpha = 0.6f)
                )
            }
            Column(
                Modifier.align(Alignment.Center).padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(painterResource(action.icon), contentDescription = null, modifier = Modifier.size(24.dp))
                Text(
                    stringResource(action.name),
                    style = TextStyle(fontFamily = SlateFonts.family, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Pill tabs: the selected one is a coral (theme primary) pill with an ink label. */
@Composable
fun SlatePillTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val k = LocalKeyboardScheme.current
    Row(
        modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        labels.forEachIndexed { i, label ->
            val isSelected = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .semantics { this.selected = isSelected }
                    .clip(CircleShape)
                    .background(if (isSelected) k.primary else k.keyboardContainer.copy(alpha = 0.6f))
                    .clickable(role = Role.Tab) { onSelect(i) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = SlateFonts.family, fontSize = 14.sp, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium),
                    color = if (isSelected) k.onPrimary else k.onKeyboardContainer
                )
            }
        }
    }
}

/** Background for a selected item in a panel (emoji category, etc.): a soft coral (theme primary) tint. */
@Composable
fun slateSelectedTint(): Color? = when {
    // Slate Poster: a solid coral pill (ink content)
    LocalKeyboardScheme.current.extended.advancedThemeOptions.posterKeys -> org.futo.inputmethod.latin.uix.theme.Poster.Coral
    org.futo.inputmethod.latin.uix.settings.usesGboardSettings() -> LocalKeyboardScheme.current.primary.copy(alpha = 0.28f)
    else -> null
}

package org.futo.inputmethod.latin.uix.settings.pages

// Slate: home screen, "Poster" direction. "Slate." wordmark with a coral dot and a profiles chip,
// a search field, then a bento of the things you check daily (typing stats, text shortcuts, theme,
// AI in Signal), then the rest of the settings as grouped list cards (Typing / More / Slate) and the
// modified-version notice. The rows are FUTO's own home entries (HomeScreenLite), so search and
// navigation are unchanged. Hooked from Home.kt with one line.

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import org.futo.inputmethod.latin.BuildConfig
import org.futo.inputmethod.latin.R
import org.futo.inputmethod.latin.SlateShortcuts
import org.futo.inputmethod.latin.SlateStats
import org.futo.inputmethod.latin.uix.THEME_KEY
import org.futo.inputmethod.latin.uix.TextEditPopupActivity
import org.futo.inputmethod.latin.uix.settings.NavigationItem
import org.futo.inputmethod.latin.uix.settings.NavigationItemStyle
import org.futo.inputmethod.latin.uix.settings.ScrollableList
import org.futo.inputmethod.latin.uix.settings.SlateFlatColumn
import org.futo.inputmethod.latin.uix.settings.SlateMargin
import org.futo.inputmethod.latin.uix.settings.SlateSectionHeader
import org.futo.inputmethod.latin.uix.settings.SlateSwitch
import org.futo.inputmethod.latin.uix.settings.posterPress
import org.futo.inputmethod.latin.uix.settings.slateBrandTitleStyle
import org.futo.inputmethod.latin.uix.settings.slateColors
import org.futo.inputmethod.latin.uix.settings.slateRowSubtitle
import org.futo.inputmethod.latin.uix.settings.slateTileTitle
import org.futo.inputmethod.latin.uix.settings.useDataStore
import org.futo.inputmethod.latin.uix.settings.useDataStoreValue
import org.futo.inputmethod.latin.uix.theme.Poster
import org.futo.inputmethod.latin.uix.theme.PosterFonts
import org.futo.inputmethod.latin.uix.theme.getThemeOption
import org.futo.inputmethod.latin.uix.theme.orDefault
import org.futo.inputmethod.updates.ConditionalMigrateUpdateNotice
import java.util.Calendar

// Home entries shown in the bento instead of the list
private val BentoEntries = setOf(R.string.slate_shortcuts_title, R.string.slate_stats_title, R.string.theme_settings_title)

private val TypingEntries
    get() = listOf(
        R.string.language_settings_title,
        R.string.settings_keyboard_typing_title,
        SwipeMenu.title,
        R.string.prediction_settings_title,
        R.string.voice_input_settings_title,
    )

private val MoreEntries = listOf(
    R.string.action_settings_title,
    R.string.gif_sticker_settings_title,
    R.string.dev_settings_title,
    R.string.misc_settings_title,
)

@Composable
internal fun SlateHomeScreen(navController: NavHostController, isPaid: Boolean) {
    val c = slateColors()
    val context = LocalContext.current

    ScrollableList {
        // Wordmark and profiles chip
        Row(
            Modifier.fillMaxWidth().padding(start = SlateMargin, end = SlateMargin, top = 20.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                buildAnnotatedString {
                    append(stringResource(if (BuildConfig.FLAVOR == "signal") R.string.signal_app_name else R.string.english_ime_settings))
                    withStyle(SpanStyle(color = Poster.Coral)) { append(".") }
                },
                style = slateBrandTitleStyle(),
                color = c.text,
                maxLines = 1,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            PosterChip(
                text = stringResource(R.string.slate_profiles_title),
                icon = R.drawable.poster_ic_user,
                onClick = { navController.navigate(SLATE_PROFILES_NAV_PATH) }
            )
        }

        // Search field (opens the search page)
        Row(
            Modifier
                .padding(horizontal = SlateMargin)
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .drawBehind {
                    val w = 1.5.dp.toPx()
                    drawRoundRect(c.card, cornerRadius = CornerRadius(size.height / 2))
                    drawRoundRect(
                        c.text,
                        topLeft = Offset(w / 2, w / 2),
                        size = Size(size.width - w, size.height - w),
                        cornerRadius = CornerRadius((size.height - w) / 2),
                        style = Stroke(w)
                    )
                }
                .clickable(role = Role.Button) { navController.navigate("search") }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Search, contentDescription = null, tint = c.sub, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.settings_search_menu_title), style = slateRowSubtitle().copy(fontSize = 15.sp), color = c.sub)
        }

        ConditionalMigrateUpdateNotice()
        ConditionalUnpaidNoticeWithNav(navController)

        Bento(navController)

        SlateSectionHeader(stringResource(R.string.poster_home_typing))
        HomeEntries(TypingEntries)
        SlateFlatColumn {
            NavigationItem(
                title = stringResource(R.string.settings_try_typing_here),
                style = NavigationItemStyle.MiscNoArrow,
                icon = painterResource(R.drawable.edit_text),
                navigate = {
                    val intent = Intent()
                    intent.setClass(context, TextEditPopupActivity::class.java)
                    intent.setFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    )
                    context.startActivity(intent)
                }
            )
        }

        SlateSectionHeader(stringResource(R.string.poster_home_more))
        SlateFlatColumn {
            NavigationItem(
                title = stringResource(R.string.slate_profiles_title),
                subtitle = stringResource(R.string.slate_profiles_subtitle),
                style = NavigationItemStyle.HomeSecondary,
                icon = painterResource(R.drawable.poster_ic_layers),
                navigate = { navController.navigate(SLATE_PROFILES_NAV_PATH) }
            )
            HomeEntriesInline(MoreEntries)
        }

        SlateSectionHeader(stringResource(R.string.signal_app_name))
        HomeEntries(null)

        // Footer: version and the modified-version notice (FUTO Source First License)
        Column(Modifier.fillMaxWidth().padding(start = SlateMargin + 4.dp, end = SlateMargin, top = 20.dp, bottom = 28.dp)) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontFamily = PosterFonts.display, fontWeight = FontWeight.ExtraBold, color = c.text)) {
                        append(stringResource(R.string.signal_app_name))
                    }
                    append(" v${BuildConfig.VERSION_NAME}")
                },
                style = slateRowSubtitle().copy(fontSize = 12.sp, lineHeight = 19.sp),
                color = c.sub
            )
            if (isPaid || LocalInspectionMode.current) {
                Text(stringResource(R.string.payment_paid_version_indicator), style = slateRowSubtitle().copy(fontSize = 12.sp, lineHeight = 19.sp), color = c.sub)
            }
            Text(stringResource(R.string.slate_about_modified_notice), style = slateRowSubtitle().copy(fontSize = 12.sp, lineHeight = 19.sp), color = c.sub)
        }
    }
}

/** Home entries in [order] (null: every entry not in Typing, More or the bento), joined into one card. */
@Composable
private fun HomeEntries(order: List<Int>?) {
    SlateFlatColumn { HomeEntriesInline(order) }
}

@Composable
private fun HomeEntriesInline(order: List<Int>?) {
    val all = HomeScreenLite.settings.filter { it.name != 0 }
    val picked = if (order != null) {
        order.mapNotNull { id -> all.firstOrNull { it.name == id } }
    } else {
        val taken = TypingEntries.toSet() + MoreEntries + BentoEntries
        all.filter { it.name !in taken }
    }
    picked.forEach { if (it.visibilityCheck?.invoke() != false) it.component() }
}

/** Lavender pill with an icon, label and a chevron (the profiles chip). */
@Composable
private fun PosterChip(text: String, icon: Int, onClick: () -> Unit) {
    val c = slateColors()
    Row(
        Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(c.chip)
            .clickable(role = Role.Button) { onClick() }
            .padding(start = 12.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = c.text, modifier = Modifier.size(16.dp))
        Text(text, style = TextStyle(fontFamily = PosterFonts.text, fontWeight = FontWeight.Bold, fontSize = 13.5.sp), color = c.text, maxLines = 1)
        Icon(painterResource(R.drawable.chevron_down), contentDescription = null, tint = c.text, modifier = Modifier.size(16.dp))
    }
}

// ---------------------------------------------------------------------------------------------
// Bento

@Composable
private fun Bento(navController: NavHostController) {
    val context = LocalContext.current
    val c = slateColors()
    remember { SlateStats.init(context); SlateShortcuts.init(context) }
    val version by SlateStats.version.collectAsState()
    val shortcuts by SlateShortcuts.list.collectAsState()
    val themeKey = useDataStoreValue(THEME_KEY)
    val themeName = getThemeOption(context, themeKey).orDefault(context).name.takeIf { it != 0 }?.let { stringResource(it) }
        ?: stringResource(R.string.poster_theme_custom)

    // Last 7 days of words (stats are on-device numbers only)
    val week = remember(version) {
        val days = SlateStats.snapshot()
        val cal = Calendar.getInstance()
        (6 downTo 0).map { back ->
            val d = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -back) }
            days[SlateStats.dayKey(d)] ?: SlateStats.Day()
        }
    }
    val weekWords = week.sumOf { it.words }
    val weekSwiped = week.sumOf { it.swiped }
    val swipePct = if (weekWords > 0) (100.0 * weekSwiped / weekWords).toInt() else 0

    Row(
        Modifier.fillMaxWidth().padding(start = SlateMargin, end = SlateMargin, top = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Typing stats: indigo, two rows tall
        PosterTile(
            color = c.tileStats,
            content = c.onTileStats,
            modifier = Modifier.weight(1f).height(234.dp),
            onClick = { navController.navigate(SLATE_STATS_NAV_PATH) }
        ) {
            Icon(painterResource(R.drawable.activity), contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                "%,d".format(weekWords),
                style = TextStyle(fontFamily = PosterFonts.display, fontWeight = FontWeight.ExtraBold, fontSize = 40.sp, lineHeight = 42.sp, letterSpacing = (-1.2).sp),
                maxLines = 1,
                modifier = Modifier.padding(top = 10.dp)
            )
            Text(
                stringResource(R.string.poster_tile_stats_sub, swipePct),
                style = slateRowSubtitle(),
                color = LocalContentColor.current.copy(alpha = 0.85f)
            )
            Spacer(Modifier.weight(1f))
            val counts = week.map { it.words }
            val max = (counts.maxOrNull() ?: 0).coerceAtLeast(1)
            val barColor = c.onTileStats.copy(alpha = 0.35f)
            Canvas(Modifier.fillMaxWidth().height(44.dp).semantics {
                contentDescription = "Words per day for the last 7 days: " + counts.joinToString(", ")
            }) {
                val gap = 5.dp.toPx()
                val w = (size.width - gap * 6) / 7
                counts.forEachIndexed { i, v ->
                    val h = if (v == 0) 3.dp.toPx() else (size.height * v / max).coerceAtLeast(4.dp.toPx())
                    drawRoundRect(
                        if (i == 6) Poster.Butter else barColor,
                        topLeft = Offset(i * (w + gap), size.height - h),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(4.dp.toPx())
                    )
                }
            }
            Text(stringResource(R.string.slate_stats_title), style = slateTileTitle(), modifier = Modifier.padding(top = 8.dp))
        }

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PosterTile(
                color = Poster.Butter,
                content = Poster.Ink,
                modifier = Modifier.fillMaxWidth().height(112.dp),
                onClick = { navController.navigate(SLATE_SHORTCUTS_NAV_PATH) }
            ) {
                Icon(painterResource(R.drawable.edit_text), contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.slate_shortcuts_title), style = slateTileTitle(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (shortcuts.isEmpty()) stringResource(R.string.slate_shortcuts_subtitle)
                    else pluralStringOf(shortcuts.size),
                    style = slateRowSubtitle(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = LocalContentColor.current.copy(alpha = 0.85f)
                )
            }
            PosterTile(
                color = Poster.Coral,
                content = Poster.Ink,
                modifier = Modifier.fillMaxWidth().height(112.dp),
                onClick = { navController.navigate("themes") }
            ) {
                Icon(painterResource(R.drawable.slate_ic_palette), contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.theme_settings_title), style = slateTileTitle(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(themeName, style = slateRowSubtitle(), maxLines = 1, overflow = TextOverflow.Ellipsis, color = LocalContentColor.current.copy(alpha = 0.85f))
            }
        }
    }

    AiInSignalTile(navController)
}

@Composable
private fun pluralStringOf(n: Int): String =
    androidx.compose.ui.res.pluralStringResource(R.plurals.poster_tile_shortcuts_count, n, n)

/** "AI in Signal": the switch adds or removes Signal from the apps where the AI model runs. */
@Composable
private fun AiInSignalTile(navController: NavHostController) {
    val c = slateColors()
    val (allowed, setAllowed) = useDataStore(AiAppAllowlist.KEY)
    val on = allowed.contains(AiAppAllowlist.SIGNAL)
    PosterTile(
        color = c.tileAi,
        content = c.text,
        modifier = Modifier.padding(start = SlateMargin, end = SlateMargin, top = 10.dp).fillMaxWidth().heightIn(min = 64.dp),
        onClick = { navController.navigate("aiApps") },
        padding = 12.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(Poster.RadiusIcon)).background(c.card), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.poster_ic_sparkle), contentDescription = null, tint = c.text, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.poster_tile_ai), style = slateTileTitle().copy(fontSize = 16.sp), modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            SlateSwitch(
                checked = on,
                onCheckedChange = { enable ->
                    setAllowed(if (enable) allowed + AiAppAllowlist.SIGNAL else allowed - AiAppAllowlist.SIGNAL)
                }
            )
        }
    }
}

/** Bento tile: flat fill, 24dp corners, presses to 0.97 (100 ms). */
@Composable
private fun PosterTile(
    color: Color,
    content: Color,
    modifier: Modifier,
    onClick: () -> Unit,
    padding: androidx.compose.ui.unit.Dp = 14.dp,
    body: @Composable ColumnScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Column(
        modifier
            .posterPress(source)
            .clip(RoundedCornerShape(Poster.RadiusCard))
            .background(color)
            .clickable(source, LocalIndication.current, role = Role.Button) { onClick() }
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        CompositionLocalProvider(LocalContentColor provides content) { body() }
    }
}

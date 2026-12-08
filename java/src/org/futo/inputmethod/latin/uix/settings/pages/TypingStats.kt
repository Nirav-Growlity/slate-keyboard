package org.futo.inputmethod.latin.uix.settings.pages

// Slate: Typing stats — numbers only, kept on the phone (org.futo.inputmethod.latin.SlateStats)

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.navigation.NavHostController
import org.futo.inputmethod.latin.SlateEmojiHabits
import org.futo.inputmethod.latin.SlateStats
import org.futo.inputmethod.latin.uix.settings.NavigationItem
import org.futo.inputmethod.latin.uix.settings.NavigationItemStyle
import org.futo.inputmethod.latin.uix.settings.ScreenTitle
import org.futo.inputmethod.latin.uix.settings.ScrollableList
import org.futo.inputmethod.latin.uix.settings.SlateCardBox
import org.futo.inputmethod.latin.uix.settings.SlateMargin
import org.futo.inputmethod.latin.uix.settings.SlateSectionHeader
import org.futo.inputmethod.latin.uix.settings.Tip
import org.futo.inputmethod.latin.uix.settings.slateColors
import org.futo.inputmethod.latin.uix.settings.slateRowSubtitle
import org.futo.inputmethod.latin.uix.settings.slateRowTitle
import java.util.Calendar

const val SLATE_STATS_NAV_PATH = "slateStats"

private fun pct(part: Int, whole: Int) = if (whole <= 0) "0%" else "${(100.0 * part / whole).toInt()}%"
private fun n(v: Int) = "%,d".format(v)

@Composable
private fun Big(value: String, label: String, modifier: Modifier) {
    val c = slateColors()
    androidx.compose.foundation.layout.Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall.copy(fontSize = 26.sp), color = c.onTileStats, maxLines = 1)
        Text(label, style = slateRowSubtitle(), color = c.onTileStats.copy(alpha = 0.85f))
    }
}

@Composable
private fun StatLine(title: String, value: String, detail: String? = null) {
    val c = slateColors()
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(title, style = slateRowTitle(), color = c.text)
            if (detail != null) Text(detail, style = slateRowSubtitle(), color = c.sub)
        }
        Text(value, style = slateRowTitle().copy(fontWeight = FontWeight.SemiBold), color = c.text)
    }
}

@Composable
fun TypingStatsScreen(navController: NavHostController) {
    val context = LocalContext.current
    remember { SlateStats.init(context); SlateEmojiHabits.init(context) }
    val version by SlateStats.version.collectAsState()
    val days = remember(version) { SlateStats.snapshot() }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmEmoji by remember { mutableStateOf(false) }
    val c = slateColors()

    val cal = Calendar.getInstance()
    val last14 = (13 downTo 0).map { back ->
        val d = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -back) }
        SlateStats.dayKey(d) to d.get(Calendar.DAY_OF_WEEK)
    }
    val today = days[SlateStats.today()] ?: SlateStats.Day()
    val week = last14.takeLast(7).map { days[it.first] ?: SlateStats.Day() }.fold(SlateStats.Day()) { a, b -> a + b }
    val all = days.values.fold(SlateStats.Day()) { a, b -> a + b }

    ScrollableList {
        ScreenTitle("Typing stats", showBack = true, navController)

        // Slate Poster: the summary is the indigo hero card (white text, today's bar in butter)
        androidx.compose.foundation.layout.Column(
            Modifier
                .padding(horizontal = SlateMargin)
                .fillMaxWidth()
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(org.futo.inputmethod.latin.uix.theme.Poster.RadiusCard))
                .background(c.tileStats)
                .padding(16.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Big(n(today.words), "words today", Modifier.weight(1f))
                Big(n(week.words), "this week", Modifier.weight(1f))
                Big(n(all.words), "all time", Modifier.weight(1f))
            }
            // Words per day, last 14 days
            val counts = last14.map { (days[it.first] ?: SlateStats.Day()).words }
            val max = (counts.maxOrNull() ?: 0).coerceAtLeast(1)
            Spacer(Modifier.height(16.dp))
            Canvas(Modifier.fillMaxWidth().height(72.dp).semantics {
                contentDescription = "Words per day for the last 14 days: " + counts.joinToString(", ")
            }) {
                val gap = 4.dp.toPx()
                val w = (size.width - gap * 13) / 14
                counts.forEachIndexed { i, v ->
                    val h = if (v == 0) 2.dp.toPx() else (size.height * v / max).coerceAtLeast(3.dp.toPx())
                    drawRoundRect(
                        if (i == 13) org.futo.inputmethod.latin.uix.theme.Poster.Butter else c.onTileStats.copy(alpha = 0.35f),
                        topLeft = Offset(i * (w + gap), size.height - h),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(3.dp.toPx())
                    )
                }
            }
            Text("Last 14 days", style = slateRowSubtitle(), color = c.onTileStats.copy(alpha = 0.85f), modifier = Modifier.padding(top = 6.dp))
        }

        SlateSectionHeader("This week")
        SlateCardBox(Modifier.padding(horizontal = SlateMargin), contentPadding = PaddingValues(16.dp, 10.dp)) {
            StatLine("Swiped", n(week.swiped), "${pct(week.swiped, week.words)} of your words")
            StatLine("Fixed by autocorrect", n(week.corrected),
                if (week.corrected > 0) "You undid ${n(week.undone)} (${pct(week.undone, week.corrected)})" else null)
            StatLine("Suggestions tapped", n(week.picked))
            StatLine("Letters you didn't type", n(week.saved), "Thanks to suggestions and shortcuts")
            StatLine("Text shortcuts used", n(week.shortcuts))
            StatLine("Emoji", n(week.emoji))
        }

        SlateSectionHeader("All time")
        SlateCardBox(Modifier.padding(horizontal = SlateMargin), contentPadding = PaddingValues(16.dp, 10.dp)) {
            StatLine("Swiped", n(all.swiped), "${pct(all.swiped, all.words)} of your words")
            StatLine("Fixed by autocorrect", n(all.corrected),
                if (all.corrected > 0) "You undid ${n(all.undone)} (${pct(all.undone, all.corrected)})" else null)
            StatLine("Letters you didn't type", n(all.saved))
            StatLine("Emoji", n(all.emoji))
        }

        Tip("Only these numbers are kept, on this phone. Nothing you type is stored for them. " +
            "Nothing is counted in incognito or password fields.")

        NavigationItem(
            title = "Forget emoji habits",
            subtitle = "Slate suggests the emoji you usually send after a word (${SlateEmojiHabits.count()} words learned)",
            style = NavigationItemStyle.MiscNoArrow,
            navigate = { confirmEmoji = true }
        )
        NavigationItem(
            title = "Reset stats",
            style = NavigationItemStyle.MiscNoArrow,
            navigate = { confirmReset = true }
        )
        Spacer(Modifier.height(24.dp))
    }

    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text("Reset stats?") },
        text = { Text("All typing stats are set back to zero.") },
        confirmButton = { TextButton(onClick = { SlateStats.reset(context); confirmReset = false }) { Text("Reset") } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } }
    )
    if (confirmEmoji) AlertDialog(
        onDismissRequest = { confirmEmoji = false },
        title = { Text("Forget emoji habits?") },
        text = { Text("Slate forgets which emoji you send after which words, in every profile.") },
        confirmButton = { TextButton(onClick = { SlateEmojiHabits.forgetAll(context); confirmEmoji = false }) { Text("Forget") } },
        dismissButton = { TextButton(onClick = { confirmEmoji = false }) { Text("Cancel") } }
    )
}

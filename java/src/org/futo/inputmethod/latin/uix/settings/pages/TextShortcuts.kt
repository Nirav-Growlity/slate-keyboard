package org.futo.inputmethod.latin.uix.settings.pages

// Slate: Text shortcuts — "omw" + space becomes "on my way" (org.futo.inputmethod.latin.SlateShortcuts)

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import org.futo.inputmethod.latin.R
import org.futo.inputmethod.latin.uix.settings.slateKeycap
import org.futo.inputmethod.latin.uix.settings.slateTileTitle
import org.futo.inputmethod.latin.uix.theme.Poster
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import org.futo.inputmethod.latin.SlateShortcuts
import org.futo.inputmethod.latin.uix.settings.ScreenTitle
import org.futo.inputmethod.latin.uix.settings.ScrollableList
import org.futo.inputmethod.latin.uix.settings.SettingToggleRaw
import org.futo.inputmethod.latin.uix.settings.SlateButton
import org.futo.inputmethod.latin.uix.settings.SlateCardBox
import org.futo.inputmethod.latin.uix.settings.SlateMargin
import org.futo.inputmethod.latin.uix.settings.SlateSectionHeader
import org.futo.inputmethod.latin.uix.settings.Tip
import org.futo.inputmethod.latin.uix.settings.slateColors
import org.futo.inputmethod.latin.uix.settings.slateRowSubtitle
import org.futo.inputmethod.latin.uix.settings.slateRowTitle
import org.futo.inputmethod.latin.uix.settings.slateTextFieldColors
import org.futo.inputmethod.latin.uix.settings.useSharedPrefsBool

const val SLATE_SHORTCUTS_NAV_PATH = "slateShortcuts"


private val Ideas = listOf(
    "omw" to "on my way",
    "brb" to "be right back",
    "ty" to "thank you",
    "np" to "no problem",
    "ttyl" to "talk to you later",
    "gn" to "good night",
    "gm" to "good morning",
    "lmk" to "let me know",
)

/** The shortcut letters as an ink keycap (Bricolage 800). */
@Composable
private fun KeyPill(key: String) {
    val c = slateColors()
    Box(
        Modifier
            .widthIn(min = 58.dp, max = 120.dp)
            .height(34.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(c.text)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            key,
            style = androidx.compose.ui.text.TextStyle(fontFamily = org.futo.inputmethod.latin.uix.theme.PosterFonts.display, fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp),
            color = c.page,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** Inputs on the butter card: white fields with ink text and a 2dp ink ring when focused. */
@Composable
private fun onButterFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color.White,
    unfocusedContainerColor = Color.White,
    focusedBorderColor = Poster.Ink,
    unfocusedBorderColor = Color.Transparent,
    errorContainerColor = Color.White,
    cursorColor = Poster.Coral,
    focusedLabelColor = Poster.Ink2,
    unfocusedLabelColor = Poster.Ink2,
    focusedTextColor = Poster.Ink,
    unfocusedTextColor = Poster.Ink,
    focusedPlaceholderColor = Poster.Ink3,
    unfocusedPlaceholderColor = Poster.Ink3,
)

@Composable
private fun ShortcutFields(
    key: String, onKey: (String) -> Unit,
    text: String, onText: (String) -> Unit,
    existing: SlateShortcuts.Shortcut?, editing: SlateShortcuts.Shortcut?,
    onButter: Boolean = false,
) {
    val c = slateColors()
    val fieldColors = if (onButter) onButterFieldColors() else slateTextFieldColors()
    val noteColor = if (onButter) Poster.Ink2 else c.sub
    val problem = SlateShortcuts.keyProblem(key.trim())
    OutlinedTextField(
        value = key, onValueChange = { onKey(it.replace(" ", "").take(SlateShortcuts.MAX_KEY)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Shortcut") }, placeholder = { Text("e.g. omw") },
        singleLine = true, isError = problem != null,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Next),
        shape = RoundedCornerShape(Poster.RadiusInput), colors = fieldColors
    )
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = text, onValueChange = { onText(it.take(SlateShortcuts.MAX_TEXT)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Turns into") }, placeholder = { Text("e.g. on my way") },
        minLines = 1, maxLines = 5,
        // Exactly what the person types: no autocorrect, no forced capital
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
        shape = RoundedCornerShape(Poster.RadiusInput), colors = fieldColors
    )
    val note = when {
        problem != null -> problem
        existing != null && existing != editing -> "Replaces \"${existing.key}\" → ${existing.text.take(30)}"
        else -> null
    }
    if (note != null) {
        Text(note, style = slateRowSubtitle(),
            color = if (problem != null) (if (onButter) Color(0xFFB3261E) else MaterialTheme.colorScheme.error) else noteColor,
            modifier = Modifier.padding(top = 6.dp, start = 4.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextShortcutsScreen(navController: NavHostController) {
    val context = LocalContext.current
    remember { SlateShortcuts.init(context); SlateShortcuts.reload() }
    val shortcuts by SlateShortcuts.list.collectAsState()
    val expand = useSharedPrefsBool(SlateShortcuts.PREF_EXPAND, true)
    val c = slateColors()

    var newKey by remember { mutableStateOf("") }
    var newText by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<SlateShortcuts.Shortcut?>(null) }

    ScrollableList {
        ScreenTitle("Text shortcuts", showBack = true, navController)
        Tip(if (expand.value)
            "Type a shortcut and press space: it turns into the full text. Press backspace right after to get the shortcut back."
        else
            "Type a shortcut and tap its full text in the suggestion bar.")

        // Add a new one: a butter card (ink text in light and dark)
        Column(
            Modifier
                .padding(horizontal = SlateMargin)
                .fillMaxWidth()
                .clip(RoundedCornerShape(Poster.RadiusHero))
                .background(Poster.Butter)
                .padding(16.dp)
        ) {
            Text("New shortcut", style = slateTileTitle(), color = Poster.Ink, modifier = Modifier.padding(bottom = 12.dp))
            ShortcutFields(newKey, { newKey = it }, newText, { newText = it },
                existing = SlateShortcuts.find(newKey.trim()), editing = null, onButter = true)
            val ok = newKey.isNotBlank() && newText.isNotBlank() && SlateShortcuts.keyProblem(newKey.trim()) == null
            SlateButton("Add shortcut", {
                SlateShortcuts.save(context, null, newKey, newText)
                newKey = ""; newText = ""
            }, Modifier.padding(top = 10.dp).fillMaxWidth(), enabled = ok, icon = painterResource(R.drawable.plus_circle),
                fillOverride = Poster.Ink, contentOverride = Poster.Butter)
        }

        SettingToggleRaw(
            title = "Expand when I press space",
            subtitle = if (expand.value) "On" else "Off: shortcuts only show up as a suggestion to tap",
            enabled = expand.value,
            setValue = { expand.setValue(it) }
        )

        // One-tap ideas for ones not added yet
        val ideas = Ideas.filter { (k, _) -> SlateShortcuts.find(k) == null }
        if (ideas.isNotEmpty()) {
            SlateSectionHeader("Quick add")
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = SlateMargin),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ideas.forEach { (k, t) ->
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(c.chip)
                            .clickable { SlateShortcuts.save(context, null, k, t) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("+ $k", style = slateRowTitle().copy(fontSize = 14.sp), color = c.text)
                        Text("  $t", style = slateRowSubtitle(), color = c.sub)
                    }
                }
            }
        }

        SlateSectionHeader(if (shortcuts.isEmpty()) "Your shortcuts" else "Your shortcuts (${shortcuts.size})")
        if (shortcuts.isEmpty()) {
            Text("None yet. Add one above.", style = slateRowSubtitle(), color = c.sub,
                modifier = Modifier.padding(horizontal = SlateMargin + 8.dp))
        }
        if (shortcuts.size > 6) {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = SlateMargin),
                placeholder = { Text("Search shortcuts") }, singleLine = true,
                shape = RoundedCornerShape(24.dp), colors = slateTextFieldColors()
            )
        }
        val q = query.trim()
        shortcuts.filter { q.isEmpty() || it.key.contains(q, true) || it.text.contains(q, true) }.forEach { s ->
            Row(
                Modifier
                    .padding(horizontal = SlateMargin, vertical = 4.dp)
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .slateKeycap(c.card, c.lip, radius = Poster.RadiusRow)
                    .clickable { editing = s }
                    .padding(start = 8.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                KeyPill(s.key)
                Icon(painterResource(R.drawable.chevron_right), contentDescription = "turns into", tint = Poster.Coral,
                    modifier = Modifier.padding(horizontal = 6.dp).size(16.dp))
                Text(s.text, style = slateRowTitle().copy(fontWeight = FontWeight.Medium, fontSize = 15.sp), color = c.text, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    editing?.let { s ->
        var key by remember(s) { mutableStateOf(s.key) }
        var text by remember(s) { mutableStateOf(s.text) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit shortcut") },
            text = {
                Column {
                    ShortcutFields(key, { key = it }, text, { text = it },
                        existing = SlateShortcuts.find(key.trim()), editing = s)
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { SlateShortcuts.delete(context, s); editing = null }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { editing = null }) { Text("Cancel") }
                    TextButton(
                        onClick = { SlateShortcuts.save(context, s, key, text); editing = null },
                        enabled = key.isNotBlank() && text.isNotBlank() && SlateShortcuts.keyProblem(key.trim()) == null
                    ) { Text("Save") }
                }
            }
        )
    }
}

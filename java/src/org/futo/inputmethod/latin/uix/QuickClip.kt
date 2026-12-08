package org.futo.inputmethod.latin.uix

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment.Companion.CenterVertically
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.futo.inputmethod.accessibility.AccessibilityUtils
import org.futo.inputmethod.latin.R
import org.futo.inputmethod.latin.common.Constants
import org.futo.inputmethod.latin.uix.actions.clipboard.ClipboardQuickClipsEnabled
import org.futo.inputmethod.latin.uix.theme.Typography

enum class QuickClipKind {
    FullString,
    NumericCode,
    EmailAddress,
    Link
}

@get:DrawableRes
val QuickClipKind.icon: Int get() =
    when(this) {
        QuickClipKind.FullString -> R.drawable.clipboard
        QuickClipKind.NumericCode -> R.drawable.hash
        QuickClipKind.EmailAddress -> R.drawable.at_sign
        QuickClipKind.Link -> R.drawable.link
    }

@get:StringRes
val QuickClipKind.accessibilityDescription: Int get() =
    when(this) {
        QuickClipKind.FullString -> R.string.quick_clip_full_string
        QuickClipKind.NumericCode -> R.string.quick_clip_numeric_code
        QuickClipKind.EmailAddress -> R.string.quick_clip_email_address
        QuickClipKind.Link -> R.string.quick_clip_url
    }

// The order here defines which ones to favor when theres a duplicate
// (e.g. if the text is only an email, EmailAddress will be favored over FullString)
private val regexes = mapOf(
    QuickClipKind.EmailAddress to """[\w\-\.\+]+@([\w-]+\.)+[\w-]{2,}""".toRegex(),
    QuickClipKind.Link to """https?:\/\/(www\.)?[-a-zA-Z0-9@:%._\+~#=]{1,256}\.[a-zA-Z0-9()]{1,6}\b([-a-zA-Z0-9()@:%_\+.~#?&\/\/=]*)""".toRegex(),
    QuickClipKind.NumericCode to """\b(?=[A-Z0-9]{5,8}\b)(?=.*\d)[A-Z0-9]+\b""".toRegex(),
    QuickClipKind.FullString to """.+""".toRegex(setOf(RegexOption.DOT_MATCHES_ALL)),
)

private val sensitiveRegexes = mapOf(
    QuickClipKind.FullString to """.+""".toRegex(setOf(RegexOption.DOT_MATCHES_ALL))
)

data class QuickClipItem(
    val kind: QuickClipKind,
    val text: String,
    val occurrenceIndex: Int,
)

data class QuickClipState(
    val texts: List<QuickClipItem>,
    val image: Uri?,
    val imageMimeTypes: List<String>,
    val validUntil: Long,
    val isSensitive: Boolean,
    val createdAt: Long = System.currentTimeMillis()
)

fun QuickClipState?.filterIfDismissed(): QuickClipState? = when {
    this == null -> null
    this.createdAt < QuickClip.timeOfDismissal -> null
    else -> this
}

/** Slate Poster: the paste chip as a butter pill (ink text) with the kind icon in an ink dot. */
@Composable
private fun PosterQuickClipPill(icon: Painter, contentDescription: String, text: String?, uri: Uri?, onActivate: () -> Unit) {
    val ink = org.futo.inputmethod.latin.uix.theme.Poster.Ink
    val butter = org.futo.inputmethod.latin.uix.theme.Poster.Butter
    Box(
        Modifier
            .fillMaxHeight()
            .padding(horizontal = 3.dp)
            .clearAndSetSemantics {
                this.role = Role.Button
                this.contentDescription = contentDescription
                this.onClick(action = { onActivate(); true })
            },
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier
                .height(36.dp)
                .widthIn(max = 240.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(butter)
                .clickable { onActivate() }
                .padding(start = 5.dp, end = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = CenterVertically
        ) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(ink), contentAlignment = Alignment.Center) {
                Icon(if (uri != null && text == null) painterResource(R.drawable.image) else icon, contentDescription = null, tint = butter, modifier = Modifier.size(15.dp))
            }
            if (text != null) {
                Text(
                    text.replace("\n", " "),
                    style = androidx.compose.ui.text.TextStyle(
                        fontFamily = org.futo.inputmethod.latin.uix.theme.PosterFonts.text,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        fontSize = 14.sp
                    ),
                    color = ink,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun QuickClipPill(icon: Painter, contentDescription: String, text: String?, uri: Uri?, onActivate: () -> Unit) {
    if (LocalKeyboardScheme.current.extended.advancedThemeOptions.posterKeys) return PosterQuickClipPill(icon, contentDescription, text, uri, onActivate) // Slate Poster
    Box(Modifier.fillMaxHeight().clickable {
        onActivate()
    }.padding(4.dp).clearAndSetSemantics {
        this.role = Role.Button
        this.contentDescription = contentDescription
        this.onClick(action = { onActivate(); true })
    }) {
        Surface(
            color = LocalKeyboardScheme.current.keyboardContainer,
            shape = RoundedCornerShape(8.dp)
        ) {
            CompositionLocalProvider(LocalContentColor provides LocalKeyboardScheme.current.onKeyboardContainer) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = CenterVertically,
                    modifier = Modifier.padding(6.dp).fillMaxHeight()
                ) {
                    Icon(icon, contentDescription = null)

                    if (text != null) {
                        Text(text.replace("\n", " "), style = Typography.Small)
                    } else if (uri != null) {
                        Icon(painterResource(R.drawable.image), contentDescription = null)
                    }
                }
            }
        }
    }
}

@Composable
fun RowScope.QuickClipView(state: QuickClipState, dismiss: () -> Unit) {
    val manager = if(!LocalInspectionMode.current) {
        LocalManager.current
    } else {
        null
    }
    val context = LocalContext.current

    val shouldObscure = if(!LocalInspectionMode.current) remember(state.isSensitive) {
        if(state.isSensitive) {
            AccessibilityUtils.init(context)
            AccessibilityUtils.getInstance().shouldObscureInput()
        } else {
            false
        }
    } else state.isSensitive

    val view = LocalView.current

    // Slate Poster: the chip comes in once (200 ms: fade, scale 0.95 -> 1, 4dp rise; reduced motion:
    // 120 ms fade). It leaves instantly, because it leaves when you start typing.
    val poster = LocalKeyboardScheme.current.extended.advancedThemeOptions.posterKeys
    val reduced = org.futo.inputmethod.latin.uix.theme.posterReducedMotion()
    val inspection = LocalInspectionMode.current
    val appear = remember(state.createdAt) { Animatable(if (poster && !inspection) 0f else 1f) }
    LaunchedEffect(state.createdAt) {
        if (appear.value < 1f) appear.animateTo(
            1f,
            tween(
                if (reduced) org.futo.inputmethod.latin.uix.theme.PosterMotion.ReducedMs else org.futo.inputmethod.latin.uix.theme.PosterMotion.ChipEnterMs,
                easing = if (reduced) LinearEasing else org.futo.inputmethod.latin.uix.theme.PosterMotion.Ease
            )
        )
    }
    val appearModifier = if (poster) Modifier.graphicsLayer {
        val p = appear.value
        if (p < 1f) {
            alpha = p
            if (!reduced) {
                val s = 0.95f + 0.05f * p
                scaleX = s; scaleY = s
                translationY = (1f - p) * 4.dp.toPx()
            }
        }
    } else Modifier

    LazyRow(
        Modifier.weight(1.0f).then(appearModifier),
        horizontalArrangement = if (poster) Arrangement.Center else Arrangement.Start,
        verticalAlignment = CenterVertically
    ) {
        state.image?.let { uri ->
            item {
                QuickClipPill(
                    icon = painterResource(R.drawable.clipboard),
                    contentDescription = stringResource(R.string.quick_clip_image),
                    text = null,
                    uri = uri
                ) {
                    manager!!.performHapticAndAudioFeedback(Constants.CODE_TAB, view)
                    manager!!.typeUri(uri, state.imageMimeTypes)
                    QuickClip.markQuickClipDismissed()
                    dismiss()
                }
            }
        }

        state.texts.forEach {
            item {
                QuickClipPill(
                    icon = painterResource(it.kind.icon),
                    contentDescription = if(shouldObscure) {
                        stringResource(it.kind.accessibilityDescription,
                            stringResource(R.string.quick_clip_content_obscured))
                    } else {
                        stringResource(it.kind.accessibilityDescription, it.text)
                    },
                    text = it.text.let { txt ->
                        when(it.kind) {
                            QuickClipKind.FullString -> if (txt.length > 12) txt.take(10) + "..." else txt
                            QuickClipKind.NumericCode -> txt
                            QuickClipKind.EmailAddress -> txt
                            QuickClipKind.Link -> txt
                                .replace("http://", "")
                                .replace("https://", "")
                                .split("/", limit = 2)
                                .let {
                                    if(it.size == 2)
                                        it[0] + "/" + if(it[1].length > 6) it[1].take(6) + "..." else it[1]
                                    else
                                        it[0]
                                }
                        }
                    }.let {
                        if(state.isSensitive) {
                            "•".repeat(it.length)
                        } else {
                            it
                        }
                    },
                    uri = null
                ) {
                    manager!!.performHapticAndAudioFeedback(Constants.CODE_TAB, view)
                    manager!!.typeText(it.text)
                    QuickClip.markQuickClipDismissed()
                    dismiss()
                }
            }
        }
    }
}

object QuickClip {
    internal var timeOfDismissal = 0L

    // This shall be called when a quick clip is either used or it was dismissed.
    // It can be dismissed by typing something
    fun markQuickClipDismissed() {
        timeOfDismissal = System.currentTimeMillis()
    }

    private fun getStateForItem(validUntil: Long, mimeTypes: List<String>, item: ClipData.Item, isSensitive: Boolean): QuickClipState? {
        val texts = mutableListOf<QuickClipItem>()
        val currTexts = mutableSetOf<String>()

        val regexesToUse = if(isSensitive) {
            sensitiveRegexes
        } else {
            regexes
        }

        val text = item.text
        // Slate: the link/code/email search runs while the keyboard opens; skip it for long clips
        // (a link or code is short), offering the whole text as one chip.
        if(text != null && text.length > 2_000) {
            if(text.length > 500_000) return null

            // Skip any processing for huge strings
            return QuickClipState(
                texts = listOf(QuickClipItem(QuickClipKind.FullString, text.toString(), 0)),
                image = item.uri,
                imageMimeTypes = mimeTypes,
                validUntil = validUntil,
                isSensitive = isSensitive
            )
        }

        item.text?.toString()?.let { text ->
            regexesToUse.forEach { entry ->
                entry.value.findAll(text).forEach {
                    if(!currTexts.contains(it.value)) {
                        texts.add(
                            QuickClipItem(
                                kind = entry.key,
                                text = it.value,
                                occurrenceIndex = it.range.first
                            )
                        )
                        currTexts.add(it.value)
                    }
                }
            }
        }

        return QuickClipState(
            texts = texts.sortedBy {
                it.occurrenceIndex
            },
            image = item.uri,
            imageMimeTypes = mimeTypes,
            validUntil = validUntil,
            isSensitive = isSensitive
        )
    }

    private val ClipDescription.mimeTypes: List<String>
        get() = (0 until mimeTypeCount).map { getMimeType(it) }.toList()

    // Slate: keyed by the copy time (ClipData items are new objects on every read, so comparing
    // them never matched and the regexes ran on every keyboard open)
    private var cachedPreviousTimestamp: Long = -1L
    private var cachedPreviousState: QuickClipState? = null
    fun getCurrentState(context: Context): QuickClipState? {
        if(Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        if(context.getSetting(ClipboardQuickClipsEnabled) == false) return null

        val clipboardManager =
            context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

        // Slate: check the small description first; the clip itself (up to 500k chars) is only
        // read for a new copy within the last minute
        val description = try {
            clipboardManager.primaryClipDescription
        } catch(_: Exception) {
            null
        }
        if(description == null) return null

        val timestamp = description.timestamp

        // Only display if copied within the last minute
        val now = System.currentTimeMillis()
        val minimumTimeForQuickClip = now - (60L * 1000L)
        if(timestamp < minimumTimeForQuickClip || timestamp < timeOfDismissal) return null

        if(timestamp == cachedPreviousTimestamp) return cachedPreviousState?.takeIf { it.validUntil > now }

        val clip = try {
            clipboardManager.primaryClip
        } catch(_: Exception) {
            null
        }
        if(clip == null) return null

        val firstItem = clip.getItemAt(0)
        if(firstItem == null) return null

        val isSensitive = clip.description?.extras?.getBoolean(
            ClipDescription.EXTRA_IS_SENSITIVE, false
        ) == true

        return getStateForItem(
            // Valid for one minute
            validUntil = System.currentTimeMillis() + (60L * 1000L),
            item = firstItem,
            mimeTypes = description.mimeTypes,
            isSensitive = isSensitive
        ).also {
            cachedPreviousTimestamp = timestamp
            cachedPreviousState = it
        }
    }
}

@Preview
@Composable
private fun PreviewQuickClips() {
    Row(Modifier.height(ActionBarHeight)) {
        QuickClipView(QuickClipState(
            texts = listOf(QuickClipItem(
                kind = QuickClipKind.FullString,
                text = "Some text goes here!",
                occurrenceIndex = 0
            )),
            image = null,
            imageMimeTypes = emptyList(),
            validUntil = 0L,
            isSensitive = false
        )) { }
    }
}
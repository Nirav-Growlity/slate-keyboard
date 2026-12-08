package org.futo.inputmethod.latin.uix.settings

// Slate: setup / onboarding, "Poster" direction. An indigo hero with the step count in butter and the
// stacked-slate mark as three flat pills (coral, white, indigo-dark), then a big Bricolage title with a
// coral dot, one line of body text and one coral action. Same actions as FUTO's setup screens (hooked
// from Setup.kt with one line each).

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.futo.inputmethod.latin.uix.theme.Poster
import org.futo.inputmethod.latin.uix.theme.PosterFonts

@Composable
internal fun SlateSetupScreen(
    step: Int,
    stepCount: Int,
    title: String,
    body: String,
    button: String,
    warning: String? = null,
    onClick: () -> Unit,
) {
    val c = slateColors()
    Column(Modifier.fillMaxSize()) {
        // Hero
        Box(
            Modifier
                .fillMaxWidth()
                .height(340.dp)
                .clip(RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp))
                .background(Poster.Indigo)
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Step $step of $stepCount" }
            ) {
                for (i in 1..stepCount) {
                    Spacer(
                        Modifier
                            .width(28.dp)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(if (i <= step) Poster.Butter else Color.White.copy(alpha = 0.35f))
                    )
                }
                Text(
                    "$step / $stepCount",
                    style = TextStyle(fontFamily = PosterFonts.display, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp),
                    color = Color.White
                )
            }
            // The stacked-slate mark
            Column(
                Modifier.align(Alignment.Center).padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Spacer(Modifier.width(150.dp).height(58.dp).clip(CircleShape).background(Poster.Coral))
                Spacer(Modifier.width(196.dp).height(58.dp).clip(CircleShape).background(Color.White))
                Spacer(Modifier.width(240.dp).height(58.dp).clip(CircleShape).background(Poster.IndigoDark))
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 28.dp)
        ) {
            if (warning != null) {
                Text(
                    warning,
                    style = slateRowSubtitle().copy(fontSize = 14.sp, lineHeight = 20.sp),
                    color = c.onWarningCard,
                    modifier = Modifier
                        .padding(bottom = 18.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Poster.RadiusRow))
                        .background(c.warningCard)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
            Text(
                buildAnnotatedString {
                    append(title)
                    withStyle(SpanStyle(color = Poster.Coral)) { append(".") }
                },
                style = TextStyle(fontFamily = PosterFonts.display, fontWeight = FontWeight.ExtraBold, fontSize = 52.sp, lineHeight = 50.sp, letterSpacing = (-2.3).sp),
                color = c.text,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(12.dp))
            Text(body, style = slateBodyStyle().copy(fontSize = 17.sp, lineHeight = 25.sp), color = c.sub)
            Spacer(Modifier.height(24.dp))
        }

        SlateButton(button, onClick, Modifier.padding(horizontal = 24.dp).fillMaxWidth(), coral = true)
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
internal fun SlateSetupEnableIME(onOpen: () -> Unit) = SlateSetupScreen(
    step = 1,
    stepCount = 2,
    title = "Turn on\nSlate",
    body = "Slate has to be switched on as a keyboard in Android's settings first. Open the keyboard list, find Slate and switch it on, then come back here.",
    button = "Open keyboard settings",
    onClick = onOpen
)

@Composable
internal fun SlateSetupChangeDefaultIME(doublePackage: Boolean, onSwitch: () -> Unit) = SlateSetupScreen(
    step = 2,
    stepCount = 2,
    title = "Choose\nSlate",
    body = "Pick Slate as the keyboard you type with.",
    button = "Choose keyboard",
    warning = if (doublePackage) "Another copy of this keyboard is installed. Keep only one, so the right one is picked." else null,
    onClick = onSwitch
)

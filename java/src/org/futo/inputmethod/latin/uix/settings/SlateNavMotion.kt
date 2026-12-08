package org.futo.inputmethod.latin.uix.settings

import android.os.Build
import android.view.RoundedCorner
import android.view.View
import androidx.activity.BackEventCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOut
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------------------------
// Slate page motion, modelled on Android 14+ / OxygenOS activity transitions:
//  - Opening a page: the new page slides in over the old one, which drifts a quarter of the way
//    left and dims.
//  - Back (arrow or button): the reverse.
//  - Back gesture (predictive back): the page shrinks in place with the phone's own screen-corner
//    radius, then follows the finger off screen while the page underneath slides in and brightens.
//    Letting go finishes it; cancelling puts everything back.
// The dim comes from fading the page underneath over a black backdrop behind the NavHost.

// Poster: opening a page 260 ms, going back 180 ms (exits faster than enters), ease-out.
private const val NavMs = 260
private const val BackMs = 180
private const val ReducedMs = 120
private const val GestureMs = 400
/** Part of the back gesture timeline (ms) spent shrinking the page in place. */
private const val ShrinkMs = 100
private const val GestureScale = 0.9f
/** The page underneath moves 1/Parallax of the width. */
private const val Parallax = 4

class SlateNavMotion(
    private val navController: NavController,
    private val view: View,
    private val density: Density,
    isLight: Boolean,
    private val reduced: Boolean = false,
) {
    /** Alpha of a page under another page (it's drawn over black, so this is the dim). */
    private val dim = if (isLight) 0.88f else 0.62f

    /** The phone's screen corner radius, so a shrinking page matches the display (28dp when unknown). */
    val cornerPx: Float by lazy {
        val r = if (Build.VERSION.SDK_INT >= 31) {
            view.rootWindowInsets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0
        } else 0
        if (r > 0) r.toFloat() else with(density) { 28.dp.toPx() }
    }

    fun enter(): EnterTransition =
        if (reduced) fadeIn(tween(ReducedMs)) else
        slideInHorizontally(tween(NavMs, easing = EmphasizedEasing)) { it }

    fun exit(): ExitTransition =
        if (reduced) fadeOut(tween(ReducedMs), targetAlpha = dim) else
        slideOutHorizontally(tween(NavMs, easing = EmphasizedEasing)) { -it / Parallax } +
                fadeOut(tween(NavMs, easing = EmphasizedEasing), targetAlpha = dim)

    fun popEnter(): EnterTransition =
        if (reduced) fadeIn(tween(ReducedMs), initialAlpha = dim) else
        slideInHorizontally(tween(BackMs, easing = EmphasizedEasing)) { -it / Parallax } +
                fadeIn(tween(BackMs, easing = EmphasizedEasing), initialAlpha = dim)

    fun popExit(): ExitTransition =
        if (reduced) fadeOut(tween(ReducedMs)) else
        slideOutHorizontally(tween(BackMs, easing = EmphasizedEasing)) { it }

    // The gesture timeline is scrubbed by the finger, so it is linear apart from the shrink.
    private fun dir(edge: Int) = if (edge == BackEventCompat.EDGE_RIGHT) -1 else 1

    // The page underneath stays in place (sliding it would show the backdrop around the shrunken
    // page) and only brightens.
    @Suppress("UNUSED_PARAMETER")
    fun gestureEnter(edge: Int): EnterTransition =
        fadeIn(tween(GestureMs, easing = LinearEasing), initialAlpha = dim)

    fun gestureExit(edge: Int): ExitTransition {
        val d = dir(edge)
        val nudge = (view.rootView.width * 0.05f).roundToInt() * d
        return scaleOut(
            keyframes {
                durationMillis = GestureMs
                1f at 0 using FastOutSlowInEasing
                GestureScale at ShrinkMs using LinearEasing
            },
            targetScale = GestureScale
        ) + slideOut(
            keyframes {
                durationMillis = GestureMs
                IntOffset.Zero at 0 using FastOutSlowInEasing
                IntOffset(nudge, 0) at ShrinkMs using LinearEasing
            }
        ) { IntOffset(d * it.width, 0) }
    }

    /**
     * True when [entry] is the page on top that is going away: during a back gesture it is still the
     * current entry; after a back press it is no longer right under the new current page. (When a
     * page is opened, the page going away is the one right under it.)
     */
    fun isTopLeaving(entry: NavBackStackEntry): Boolean =
        navController.currentBackStackEntry?.id == entry.id ||
                navController.previousBackStackEntry?.id != entry.id
}

val LocalSlateNavMotion = staticCompositionLocalOf<SlateNavMotion?> { null }

/** Slate motion for a NavHost, or null outside Slate (then the caller keeps its old transitions). */
@Composable
fun rememberSlateNavMotion(navController: NavController): SlateNavMotion? {
    if (!usesGboardSettings()) return null
    val view = LocalView.current
    val density = LocalDensity.current
    val isLight = slateColors().isLight
    val reduced = org.futo.inputmethod.latin.uix.theme.posterReducedMotion()
    return remember(navController, view, density, isLight, reduced) { SlateNavMotion(navController, view, density, isLight, reduced) }
}

/** Black backdrop behind the NavHost, so a page fading out under another one dims. */
fun Modifier.slateNavBackdrop(motion: SlateNavMotion?): Modifier =
    if (motion != null) background(Color.Black) else this

// Library defaults for the back gesture, kept for the non-Slate look.
fun legacyGestureEnter(): EnterTransition = fadeIn(androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 1600f))
fun legacyGestureExit(): ExitTransition = scaleOut(targetScale = 0.7f)

/**
 * A page in a Slate NavHost: gives it an opaque page background (pages slide over each other) and
 * rounds its corners while it is the page going away on back.
 */
@Composable
fun AnimatedContentScope.SlatePage(entry: NavBackStackEntry, content: @Composable () -> Unit) {
    val motion = LocalSlateNavMotion.current ?: return content()
    val t = transition
    val corner by t.animateFloat(
        transitionSpec = {
            keyframes {
                durationMillis = GestureMs
                0f at 0
                1f at ShrinkMs
            }
        },
        label = "slatePageCorner"
    ) { if (it == EnterExitState.PostExit) 1f else 0f }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                // Read here (not in composition) so the layer updates as soon as the back starts.
                // A cancelled gesture sets the target back to Visible, which squares the corners.
                val topLeaving = t.targetState == EnterExitState.PostExit && motion.isTopLeaving(entry)
                val r = if (topLeaving) corner * motion.cornerPx else 0f
                if (r > 0.5f) {
                    shape = RoundedCornerShape(r)
                    clip = true
                } else {
                    clip = false
                }
            }
            .background(MaterialTheme.colorScheme.background)
    ) {
        content()
    }
}

/** composable() for a Slate settings page (see [SlatePage]). */
fun NavGraphBuilder.page(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit
) = composable(route, arguments) { entry -> SlatePage(entry) { content(entry) } }

/** Typed-route composable() for a Slate settings page (see [SlatePage]). */
inline fun <reified T : Any> NavGraphBuilder.page(
    noinline content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit
) = composable<T> { entry -> SlatePage(entry) { content(entry) } }

// ---------------------------------------------------------------------------------------------
// Small screen changes outside a NavHost (setup steps, keyboard panels): the new screen comes in
// from the side it belongs to and fades up; the old one is gone straight away.

/** Animates content in when [key] changes, coming [fromEnd] (or from the start side). */
@Composable
fun Modifier.slateEnterFrom(key: Any?, fromEnd: Boolean, enabled: Boolean = true, distance: Float = 0.08f): Modifier {
    // Poster panels: 200 ms fade + 8dp rise, ease-out; reduced motion: 120 ms fade only.
    val reduced = org.futo.inputmethod.latin.uix.theme.posterReducedMotion()
    val a = remember(key) { Animatable(if (enabled) 0f else 1f) }
    LaunchedEffect(key) {
        if (a.value < 1f) a.animateTo(1f, tween(if (reduced) 120 else 200, easing = if (reduced) LinearEasing else EmphasizedEasing))
    }
    return graphicsLayer {
        val p = a.value
        if (p < 1f) {
            alpha = p
            if (!reduced) translationY = (1f - p) * 8.dp.toPx()
        }
    }
}

/** Setup step switching: a short fade-through with a slight scale, like a system dialog step. */
@Composable
fun <S> SlateStepSwitcher(target: S, content: @Composable (S) -> Unit) {
    if (!usesGboardSettings()) return content(target)
    val reduced = org.futo.inputmethod.latin.uix.theme.posterReducedMotion()
    AnimatedContent(
        targetState = target,
        transitionSpec = {
            if (reduced) {
                fadeIn(tween(120, easing = LinearEasing)) togetherWith fadeOut(tween(90, easing = LinearEasing))
            } else {
                (fadeIn(tween(220, delayMillis = 40, easing = EmphasizedEasing)) +
                        scaleIn(tween(260, easing = EmphasizedEasing), initialScale = 0.97f)) togetherWith
                        fadeOut(tween(90, easing = LinearEasing))
            }
        },
        label = "slateStep"
    ) { content(it) }
}

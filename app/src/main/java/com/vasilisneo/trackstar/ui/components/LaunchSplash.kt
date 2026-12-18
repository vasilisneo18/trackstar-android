package com.vasilisneo.trackstar.ui.components

// The logo (ring and star) in the colour of the account's plan, shown as the app opens: the ring
// draws itself round, then the star springs out of the middle; then it fades away over the app.
// Android 12+ plays this in the system launch screen (splash_logo_*.xml, held by MainActivity until
// SplashGate is ready); LaunchSplash draws it in Compose only on older versions. iOS: LaunchSplash.swift.

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.vasilisneo.trackstar.R
import com.vasilisneo.trackstar.data.billing.AppPlan
import com.vasilisneo.trackstar.ui.theme.TrackstarBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Home has something to show (its cached or freshly loaded week): the launch screen may go. */
object SplashGate {
    @Volatile var ready = false
        private set
    fun markReady() { ready = true }

    /** Android 12+: the system launch screen is up, showing [plan]'s logo. */
    @Volatile var showing = false
    @Volatile var plan = AppPlan.FREE
    /** Set by the welcome screen while the launch screen is up: it has the same logo in the same
     *  place, so when the launch screen goes it just fades and the welcome screen moves the logo on. */
    @Volatile var handoff: (() -> Unit)? = null
}

/** The launch screen's ring and star images for a plan. */
fun splashLogoRes(plan: AppPlan): Pair<Int, Int> = when (plan) {
    AppPlan.FREE -> R.drawable.splash_ring_free to R.drawable.splash_star_free
    AppPlan.BRONZE -> R.drawable.splash_ring_bronze to R.drawable.splash_star_bronze
    AppPlan.SILVER -> R.drawable.splash_ring_silver to R.drawable.splash_star_silver
    AppPlan.GOLD -> R.drawable.splash_ring_gold to R.drawable.splash_star_gold
}

/** Drawn in Compose: on Android 8–11 as the app opens, and on every version after logging out
 *  ([fadeIn]: faded in over the screen being left, the logo already drawn, handed over sooner).
 *  Hands over to the welcome screen like the system one. */
@Composable
fun LaunchSplash(fadeIn: Boolean = false) {
    var shown by remember { mutableStateOf(true) }
    if (!shown) return
    val plan = remember { SplashGate.plan }
    val alpha = remember { Animatable(if (fadeIn) 0f else 1f) }
    val scale = remember { Animatable(1f) }
    // How far round the ring has drawn (0 → 1), and the star's pop.
    val drawn = fadeIn   // logging out: the finished logo from the start
    val ring = remember { Animatable(if (drawn) 1f else 0f) }
    val starScale = remember { Animatable(if (drawn) 1f else 0.2f) }
    val starAngle = remember { Animatable(if (drawn) 0f else -72f) }
    val starAlpha = remember { Animatable(if (drawn) 1f else 0f) }
    LaunchedEffect(Unit) {
        // Past the first busy frames, so the ring isn't half drawn before it's seen.
        repeat(2) { withFrameNanos { } }
        if (fadeIn) {
            alpha.animateTo(1f, tween(200))
            delay(500)
        } else {
            launch { ring.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
            // The star comes out as the ring closes: a quick fade, a spring with a little overshoot.
            launch { delay(550); starAlpha.animateTo(1f, tween(200)) }
            launch { delay(550); starScale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow)) }
            launch { delay(550); starAngle.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow)) }
            delay(1700)
        }
        val handoff = SplashGate.handoff
        SplashGate.handoff = null
        SplashGate.showing = false
        if (handoff != null) {
            // The welcome screen has the logo in the same place: just fade, it takes it from here.
            handoff()
            alpha.animateTo(0f, tween(300))
        } else {
            launch { scale.animateTo(1.08f, tween(350, easing = FastOutLinearInEasing)) }
            alpha.animateTo(0f, tween(350, easing = FastOutLinearInEasing))
        }
        shown = false
    }
    val (ringRes, starRes) = splashLogoRes(plan)
    Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value }.background(TrackstarBackground), contentAlignment = Alignment.Center) {
        Box(Modifier.size(120.dp).graphicsLayer { scaleX = scale.value; scaleY = scale.value }, contentAlignment = Alignment.Center) {
            Image(painterResource(ringRes), null, Modifier.fillMaxSize()
                // Revealed by a sweep that starts at the top and runs clockwise.
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    // Cut away the part the sweep hasn't reached yet.
                    if (ring.value < 1f) drawArc(Color.Black, startAngle = -90f + 360f * ring.value, sweepAngle = 360f * (1f - ring.value),
                        useCenter = true, topLeft = Offset(-size.width, -size.height), size = Size(size.width * 3, size.height * 3),
                        blendMode = BlendMode.DstOut)
                    if (ring.value <= 0f) drawRect(Color.Black, blendMode = BlendMode.DstOut)
                })
            Image(painterResource(starRes), null, Modifier.fillMaxSize().graphicsLayer {
                scaleX = starScale.value; scaleY = starScale.value
                rotationZ = starAngle.value
                this.alpha = starAlpha.value
            })
        }
    }
}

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
import com.vasilisneo.trackstar.data.billing.BillingManager
import com.vasilisneo.trackstar.ui.theme.TrackstarBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Home has something to show (its cached or freshly loaded week): the launch screen may go. */
object SplashGate {
    @Volatile var ready = false
        private set
    fun markReady() { ready = true }
}

@Composable
fun LaunchSplash() {
    var shown by remember { mutableStateOf(true) }
    if (!shown) return
    val plan = remember { BillingManager.lastKnownPlan }
    val alpha = remember { Animatable(1f) }
    val scale = remember { Animatable(1f) }
    // How far round the ring has drawn (0 → 1), and the star's pop.
    val ring = remember { Animatable(0f) }
    val starScale = remember { Animatable(0.2f) }
    val starAngle = remember { Animatable(-72f) }
    val starAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        // Past the first busy frames, so the ring isn't half drawn before it's seen.
        repeat(2) { withFrameNanos { } }
        launch { ring.animateTo(1f, tween(450, easing = FastOutSlowInEasing)) }
        // The star comes out as the ring closes: a quick fade, a spring with a little overshoot.
        launch { delay(320); starAlpha.animateTo(1f, tween(150)) }
        launch { delay(320); starScale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) }
        launch { delay(320); starAngle.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) }
        delay(1150)
        launch { scale.animateTo(1.08f, tween(350, easing = FastOutLinearInEasing)) }
        alpha.animateTo(0f, tween(350, easing = FastOutLinearInEasing))
        shown = false
    }
    val tier = when (plan) { AppPlan.FREE -> 0; AppPlan.BRONZE -> 1; AppPlan.SILVER -> 2; AppPlan.GOLD -> 3 }
    val ringRes = listOf(R.drawable.splash_ring_free, R.drawable.splash_ring_bronze, R.drawable.splash_ring_silver, R.drawable.splash_ring_gold)[tier]
    val starRes = listOf(R.drawable.splash_star_free, R.drawable.splash_star_bronze, R.drawable.splash_star_silver, R.drawable.splash_star_gold)[tier]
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

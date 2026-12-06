package com.vasilisneo.trackstar.ui.components

// Pull to refresh with our logo instead of the system spinner: the medallion (disc, ring, star) in
// the plan's icon colour turns as you pull and spins while it refreshes. iOS: LogoRefreshControl.

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.vasilisneo.trackstar.data.billing.AppPlan
import com.vasilisneo.trackstar.data.billing.BillingManager
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** A PullToRefreshBox with the logo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogoPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = onRefresh, modifier = modifier, state = state,
        indicator = { LogoRefreshIndicator(state, isRefreshing, Modifier.align(Alignment.TopCenter)) }, content = content)
}

/** The medallion, placed in the gap above the list: shows after a little pull, turns half a turn by
 *  a full pull, and spins while refreshing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogoRefreshIndicator(state: PullToRefreshState, isRefreshing: Boolean, modifier: Modifier = Modifier) {
    val plan by BillingManager.currentPlan.collectAsState()
    val pull = state.distanceFraction
    val spin = if (isRefreshing) rememberInfiniteTransition(label = "logoSpin")
        .animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "turn").value else 0f
    // Nothing shows for the first bit of a pull (a scroll that bounces at the top).
    val alpha = if (isRefreshing) 1f else ((pull - 0.4f) / 0.6f).coerceIn(0f, 1f)
    val color = logoColor(plan)
    Canvas(
        modifier
            .offset { IntOffset(0, ((if (isRefreshing) 1f else pull.coerceAtMost(1.4f)) * 36.dp.toPx()).roundToInt()) }
            .size(28.dp)
            .graphicsLayer {
                this.alpha = alpha
                rotationZ = pull.coerceAtMost(1f) * 180f + spin
            }
    ) {
        val r = size.minDimension / 2
        val c = Offset(size.width / 2, size.height / 2)
        val path = Path().apply {
            fillType = PathFillType.EvenOdd
            addOval(androidx.compose.ui.geometry.Rect(c, r))
            addOval(androidx.compose.ui.geometry.Rect(c, r * 0.784f))
            addOval(androidx.compose.ui.geometry.Rect(c, r * 0.727f))
            val outer = r * 0.433f; val inner = r * 0.179f
            for (i in 0 until 10) {
                val radius = if (i % 2 == 0) outer else inner
                val angle = -Math.PI / 2 + i * Math.PI / 5
                val x = c.x + radius * cos(angle).toFloat(); val y = c.y + radius * sin(angle).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        drawPath(path, color)
    }
}

/** The medallion's colour in the plan's app icon (graphite when free). */
private fun logoColor(plan: AppPlan): Color = when (plan) {
    AppPlan.FREE -> Color(0xFF7C8493)
    AppPlan.BRONZE -> Color(0xFFCE8946)
    AppPlan.SILVER -> Color(0xFF9E9E9E)
    AppPlan.GOLD -> Color(0xFFD3AF37)
}

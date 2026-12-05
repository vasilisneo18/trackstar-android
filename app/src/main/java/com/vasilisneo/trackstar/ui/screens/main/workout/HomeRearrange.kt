package com.vasilisneo.trackstar.ui.screens.main.workout

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent

/** Rearrange mode on Home: where each widget is on screen, and the one being dragged (ports the
 *  drag / drop delegate in iOS HomeLayout.swift). Positions are in the page's own coordinates. */
class HomeDragState {
    val rects = mutableStateMapOf<HomeWidget, Rect>()
    var dragging by mutableStateOf<HomeWidget?>(null)
    var draggingHalf by mutableStateOf(false)
    /** The finger, and where it grabbed the widget (from the widget's top-left). */
    var finger by mutableStateOf(Offset.Zero)
    var grab by mutableStateOf(Offset.Zero)
    /** The dragged widget's size, kept in case its place scrolls off screen. */
    var size by mutableStateOf(Size.Zero)
    var hint by mutableStateOf<Pair<HomeWidget, HomeDropZone>?>(null)
    internal var container: LayoutCoordinates? = null

    fun widgetAt(p: Offset, except: HomeWidget? = null): HomeWidget? =
        rects.entries.firstOrNull { it.key != except && it.value.contains(p) }?.key

    /** The widget under the finger and which side of it — beside it only when the two can pair. */
    fun zoneAt(p: Offset, canPair: (HomeWidget, HomeWidget) -> Boolean): Pair<HomeWidget, HomeDropZone>? {
        val dragged = dragging ?: return null
        val target = widgetAt(p, except = dragged) ?: return null
        val r = rects[target] ?: return null
        if (r.width <= 0f || r.height <= 0f) return null
        val fx = (p.x - r.left) / r.width
        val fy = (p.y - r.top) / r.height
        if (canPair(dragged, target)) {
            if (fx < 0.3f) return target to HomeDropZone.Left
            if (fx > 0.7f) return target to HomeDropZone.Right
        }
        return target to (if (fy < 0.5f) HomeDropZone.Above else HomeDropZone.Below)
    }

    fun end() { dragging = null; hint = null }
}

/** The page: remembers its own position so widget rects can be measured against it. */
fun Modifier.homeDragContainer(state: HomeDragState): Modifier = onGloballyPositioned { state.container = it }

/** Records a widget's place on the page. */
fun Modifier.homeCell(state: HomeDragState, widget: HomeWidget): Modifier = onGloballyPositioned { coords ->
    val origin = state.container?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
    state.rects[widget] = coords.boundsInRoot().translate(-origin)
}

/** Hold a widget to pick it up, then drag; a quick swipe still scrolls the page. Runs before the
 *  list sees the touch, so once a widget is picked up the page stops scrolling. */
@Composable
fun Modifier.homeRearrangeGestures(
    state: HomeDragState,
    enabled: Boolean,
    onPickUp: () -> Unit,
    canPair: (HomeWidget, HomeWidget) -> Boolean,
    onDrop: (HomeWidget, HomeWidget, HomeDropZone) -> Unit,
): Modifier {
    // The gesture outlives recompositions; read the latest layout through these.
    val pickUp by rememberUpdatedState(onPickUp)
    val pair by rememberUpdatedState(canPair)
    val drop by rememberUpdatedState(onDrop)
    return if (!enabled) this else pointerInput(state) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val widget = state.widgetAt(down.position) ?: return@awaitEachGesture
        // Wait for the hold: lifting or moving first means a tap or a scroll, not a pickup.
        val notHeld = withTimeoutOrNull(260) {
            var waiting = true
            while (waiting) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                waiting = change != null && change.pressed &&
                    (change.position - down.position).getDistance() <= viewConfiguration.touchSlop
            }
            true
        }
        if (notHeld != null) return@awaitEachGesture
        val rect = state.rects[widget] ?: return@awaitEachGesture
        state.grab = down.position - rect.topLeft
        state.size = rect.size
        state.finger = down.position
        state.dragging = widget
        pickUp()
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                state.zoneAt(change.position, pair)?.let { (target, zone) -> drop(widget, target, zone) }
                break
            }
            state.finger = change.position
            state.hint = state.zoneAt(change.position, pair)
            event.changes.forEach { it.consume() }
        }
        state.end()
    }
    }
}

/** A gentle wobble while widgets can be dragged, like the Home Screen in edit mode. */
@Composable
fun Modifier.homeJiggle(active: Boolean, seed: Int): Modifier {
    if (!active) return this
    val transition = rememberInfiniteTransition(label = "jiggle")
    val angle = if (seed % 2 == 0) 0.7f else -0.7f
    val t by transition.animateFloat(-1f, 1f, infiniteRepeatable(tween(140 + (seed % 3) * 15), RepeatMode.Reverse), label = "jiggleAngle")
    return graphicsLayer { rotationZ = angle * t }
}

/** Where the dragged widget would land: a bar above / below, or the half it'd take. */
@Composable
fun HomeDropIndicator(zone: HomeDropZone?, modifier: Modifier = Modifier) {
    if (zone == null) return
    Box(modifier) {
        when (zone) {
            HomeDropZone.Above, HomeDropZone.Below -> Box(
                Modifier.fillMaxWidth().height(4.dp)
                    .align(if (zone == HomeDropZone.Above) Alignment.TopCenter else Alignment.BottomCenter)
                    .offset(y = if (zone == HomeDropZone.Above) (-7).dp else 7.dp)
                    .clip(CircleShape).background(TrackstarAccent)
            )
            HomeDropZone.Left, HomeDropZone.Right -> Row(Modifier.fillMaxSize()) {
                if (zone == HomeDropZone.Right) Spacer(Modifier.weight(1f))
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp))
                    .background(TrackstarAccent.copy(alpha = 0.18f))
                    .border(2.dp, TrackstarAccent, RoundedCornerShape(20.dp)))
                if (zone == HomeDropZone.Left) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Shown at the top of Home while rearranging. */
@Composable
fun RearrangeHint(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(TrackstarAccent.copy(alpha = 0.15f)).padding(14.dp),
        verticalAlignment = Alignment.Top) {
        Icon(Icons.Filled.PanTool, null, tint = TrackstarAccent, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(10.dp))
        Text("Hold and drag a widget to move it. Drop it on the side of another to put the two side by side.",
            fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f))
    }
}

package com.vasilisneo.trackstar.ui.components

// The intros in Add widget: an empty card says what it's for, shows "Tap to add", and has the real
// card filled with made-up data shrunk and tilted running off its right edge, like a promo.
// Ports iOS promoPreview (WeightViews.swift) and RecordTileIntro.swift.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.DownhillSkiing
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text as RawText
import com.google.android.gms.maps.model.LatLng
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.screens.main.activity.RouteSketch
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import kotlin.math.cos
import kotlin.math.sin

/** A full-size Home card shrunk into an intro: tilted, with a shadow (Add widget only, where a tap
 *  layer covers the cards). Takes
 *  `width × scale` by `height × scale`; the card is laid out at `width`. */
@Composable
fun PromoPreview(width: Dp = 340.dp, height: Dp = 164.dp, scale: Float = 0.5f, modifier: Modifier = Modifier,
                 content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    // Its own size even where there's less room: the preview runs off the card's edge.
    Box(modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(width * scale, height * scale)
        .graphicsLayer { rotationZ = -6f }) {
        Box(
            Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredWidth(width).requiredHeight(height)
                .graphicsLayer {
                    scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0f)
                    shadowElevation = 14.dp.toPx(); this.shape = shape; clip = true
                }
                .background(Color(0xFF212121)).border(1.5.dp, Color.White.copy(alpha = 0.1f), shape)
        ) { content() }
    }
}

/** "+ Tap to add" (Add widget) / "+ Tap to start" — a label: the whole card is the button. */
@Composable
fun IntroStartLabel(preview: Boolean = true) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clip(CircleShape).background(TrackstarAccent).padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(4.dp))
        Text(if (preview) "Tap to add" else "Tap to start", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

/** The empty record tiles (Activity, Slopes, Hiking) in Add widget: what the tile is for and Tap to
 *  add, with the sample session running off the right edge. Sits under the tile's title. */
@Composable
fun BoxScope.RecordTileIntro(text: String, sample: SampleSession) {
    Column(Modifier.fillMaxSize().padding(start = 10.dp, top = 48.dp, bottom = 10.dp, end = 130.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.8f))
        Spacer(Modifier.weight(1f))
        IntroStartLabel()
    }
    Box(Modifier.align(Alignment.TopEnd).width(140.dp)) {
        PromoPreview(height = SampleSession.CARD_HEIGHT, modifier = Modifier.offset(x = 24.dp, y = (-4).dp)) {
            SampleSessionCard(sample)
        }
    }
}

/** A made-up recorded session for an intro. */
class SampleSession(
    val icon: ImageVector,
    val title: String,
    val time: String,
    val stats: List<Triple<String, String, String>>,   // value, unit, label
    val route: List<LatLng>,
    /** No route: the machine's Cardio backdrop instead. */
    val cardio: com.vasilisneo.trackstar.data.activity.ActivityType? = null,
) {
    companion object {
        val CARD_HEIGHT = 250.dp

        val activity = SampleSession(Icons.Filled.DirectionsRun, "Morning run", "07:12",
            listOf(Triple("5.24", "km", "Distance"), Triple("28:41", "", "Time"), Triple("5:28", "/km", "Avg pace")),
            sketch { t -> (cos(t) + 0.25 * cos(3 * t)) to (sin(t) * 0.7 + 0.15 * sin(2 * t)) })

        val hiking = SampleSession(Icons.Filled.Hiking, "Ridge trail", "09:30",
            listOf(Triple("12.6", "km", "Distance"), Triple("3:48:10", "", "Time"), Triple("3.3", "km/h", "Avg speed")),
            sketch(0.0, 2.6 * Math.PI) { t -> (t * 0.5 + 0.12 * sin(5 * t)) to (sin(t * 0.8) * 0.8 + 0.1 * cos(7 * t)) })

        // Up the lift in a straight line, then down in wide turns.
        val slopes = SampleSession(Icons.Filled.DownhillSkiing, "Ski day", "09:05",
            listOf(Triple("34.2", "km", "Distance"), Triple("4:12:00", "", "Time"), Triple("18", "", "Runs")),
            sketch(0.0, 1.0) { t ->
                if (t < 0.2) (t / 0.2 * 0.6) to (t / 0.2)
                else (0.6 - (t - 0.2) / 0.8 * 0.6 + 0.25 * sin((t - 0.2) / 0.8 * 5 * Math.PI)) to (1 - (t - 0.2) / 0.8)
            })

        val cardio = SampleSession(Icons.Filled.DirectionsRun, "Treadmill run", "18:40",
            listOf(Triple("6.02", "km", "Distance"), Triple("35:10", "", "Time"), Triple("5:50", "/km", "Avg pace")),
            emptyList(), cardio = com.vasilisneo.trackstar.data.activity.ActivityType.Run)

        /** A route made from a parametric curve; the thumbnail only needs its shape. */
        private fun sketch(from: Double = 0.0, to: Double = 2 * Math.PI, f: (Double) -> Pair<Double, Double>): List<LatLng> =
            (0..120).map { i ->
                val (x, y) = f(from + (to - from) * i / 120)
                LatLng(40 + y * 0.01, 20 + x * 0.013)
            }
    }
}

/** The sample session laid out like a page of the Home activities card: name and time, stats, route. */
@Composable
fun SampleSessionCard(session: SampleSession) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Icon(session.icon, null, tint = TrackstarAccent, modifier = Modifier.size(17.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(session.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                RawText(session.time, fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            session.stats.forEach { (value, unit, label) ->
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        RawText(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                        if (unit.isNotEmpty()) RawText(" $unit", fontSize = 12.sp, fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.5f), modifier = Modifier.padding(bottom = 3.dp))
                    }
                    Text(label, fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
                }
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.07f))) {
            val machine = session.cardio
            if (machine != null) com.vasilisneo.trackstar.ui.screens.main.activity.CardioBackdrop(Modifier.fillMaxSize(),
                type = machine, icon = session.icon, iconSize = 46.dp, beltHeight = 18.dp)
            else RouteSketch(session.route, Modifier.fillMaxSize().padding(14.dp))
        }
    }
}

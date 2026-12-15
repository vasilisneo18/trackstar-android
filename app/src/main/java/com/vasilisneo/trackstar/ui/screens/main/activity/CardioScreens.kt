@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.vasilisneo.trackstar.ui.screens.main.activity

// Cardio: the Home card for indoor machines — treadmill run / walk (distance from the step counter),
// bike, rower, elliptical and stair climber — recorded without GPS. The card opens a list of the
// machines; the recorder then opens for the one picked. Ports iOS CardioViews.swift.

import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text as RawText
import com.vasilisneo.trackstar.data.activity.ActivityFormat
import com.vasilisneo.trackstar.data.activity.ActivityRecorder
import com.vasilisneo.trackstar.data.activity.ActivityStore
import com.vasilisneo.trackstar.data.activity.ActivityType
import com.vasilisneo.trackstar.data.activity.isIndoor
import com.vasilisneo.trackstar.ui.components.RecordTileIntro
import com.vasilisneo.trackstar.ui.components.SampleSession
import com.vasilisneo.trackstar.ui.components.TrackstarBottomSheet
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private val CardFill = Color.White.copy(alpha = 0.06f)

/** The Cardio card's own red (no machine uses it). */
private val CardGradient = listOf(Color(0xFF3D121F), Color(0xFF8C2933))

/** Each machine's colour, dark to light: treadmill run orange, walk gold, bike blue, rower teal,
 *  elliptical purple, stairs green. */
val ActivityType.cardioGradient: List<Color> get() = when (this) {
    ActivityType.Walk -> listOf(Color(0xFF3D300A), Color(0xFF94781A))
    ActivityType.Ride -> listOf(Color(0xFF0F1A42), Color(0xFF294D9E))
    ActivityType.Row -> listOf(Color(0xFF082E33), Color(0xFF12737A))
    ActivityType.Elliptical -> listOf(Color(0xFF291242), Color(0xFF663399))
    ActivityType.Stairs -> listOf(Color(0xFF0D301A), Color(0xFF267840))
    else -> listOf(Color(0xFF4D1F08), Color(0xFFB85214))
}

/** The Cardio look — a gradient (red on the card, the machine's colour elsewhere), a treadmill belt
 *  along the bottom and a faint figure — also the header of a saved machine session. */
@Composable
fun CardioBackdrop(modifier: Modifier = Modifier, type: ActivityType? = null, icon: ImageVector? = Icons.Filled.Favorite,
                   iconSize: Dp = 64.dp, beltHeight: Dp = 26.dp) {
    Box(modifier.background(Brush.linearGradient(type?.cardioGradient ?: CardGradient))) {
        // A belt: a band with slanted slats.
        Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(beltHeight)) {
            val top = size.height * 0.3f; val bottom = size.height * 0.7f
            val c = Color.White.copy(alpha = 0.07f)
            drawRect(c, Offset(0f, top), androidx.compose.ui.geometry.Size(size.width, 2.dp.toPx()))
            drawRect(c, Offset(0f, bottom - 2.dp.toPx()), androidx.compose.ui.geometry.Size(size.width, 2.dp.toPx()))
            var x = 0f
            val u = 1.dp.toPx()
            while (x < size.width) {
                drawPath(Path().apply {
                    moveTo(x, bottom); lineTo(x + 6 * u, top); lineTo(x + 9 * u, top); lineTo(x + 3 * u, bottom); close()
                }, c)
                x += 16 * u
            }
        }
        if (icon != null) Icon(icon, null, tint = Color.White.copy(alpha = 0.16f),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = iconSize * 0.28f, bottom = beltHeight * 0.15f).size(iconSize))
    }
}

// MARK: - Home card

/** Full-width card: tap to pick a machine and record. This week's sessions and km. */
@Composable
fun CardioHomeCard(date: LocalDate, onRecord: () -> Unit, modifier: Modifier = Modifier,
                   onLongPress: (() -> Unit)? = null, preview: Boolean = false) {
    val all by ActivityStore.activities.collectAsState()
    val loaded by ActivityStore.hasLoaded.collectAsState()
    // In Add widget only, before the first machine session.
    val intro = preview && loaded && all.none { it.isIndoor }
    val weekStart = date.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
    val week = all.filter {
        it.isIndoor && Instant.ofEpochMilli(it.startedAt).atZone(ZoneId.systemDefault()).toLocalDate()
            .let { d -> !d.isBefore(weekStart) && d.isBefore(weekStart.plusDays(7)) }
    }
    val km = week.sumOf { it.distanceMeters }
    Box(
        modifier.fillMaxWidth().height(164.dp).clip(RoundedCornerShape(20.dp)).background(CardFill)
            .combinedClickable(onClick = onRecord, onLongClick = onLongPress).padding(10.dp)
    ) {
        CardioBackdrop(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)))
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(10.dp)) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Favorite, null, tint = TrackstarAccent, modifier = Modifier.size(15.dp))
            }
            Spacer(Modifier.width(8.dp))
            Column {
                Text("Indoor", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                if (!intro) {
                    RawText(when (week.size) {
                        0 -> tr("Treadmill, bike, rower and more")
                        1 -> tr("1 indoor session this week")
                        else -> trf("%s indoor sessions this week", week.size)
                    }, fontSize = 11.sp, color = Color.White.copy(alpha = 0.75f))
                    if (km > 0) RawText("${ActivityFormat.distance(km)} km", fontSize = 11.sp, color = Color.White.copy(alpha = 0.75f))
                }
            }
        }
        if (intro) RecordTileIntro("Record treadmill, bike, rower and more. Your steps give the distance on a treadmill.",
            SampleSession.cardio)
    }
}

// MARK: - Machine list

/** Tap the Indoor card → pick the machine → the recorder opens for it. Same layout as iOS: an X, a
 *  title that collapses into the bar, and a grid of tiles in each machine's colour. */
@Composable
fun CardioPickerSheet(last: ActivityType?, onPick: (ActivityType) -> Unit, onDismiss: () -> Unit) {
    val scroll = rememberScrollState()
    val thresholdPx = with(androidx.compose.ui.platform.LocalDensity.current) { 40.dp.toPx() }
    val collapse = (scroll.value / thresholdPx).coerceIn(0f, 1f)
    AppSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
                Text("Choose a machine", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                    modifier = Modifier.alpha((collapse * 2.5f - 1.5f).coerceIn(0f, 1f)))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    com.vasilisneo.trackstar.ui.components.GlassCircleIconButton(onClick = onDismiss, contentDescription = tr("Close"), icon = Icons.Filled.Close)
                }
            }
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 16.dp).padding(bottom = 40.dp)) {
                Text("Choose a machine", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White,
                    modifier = Modifier.alpha(1f - collapse))
                Text("Record a session without GPS.", fontSize = 14.sp, color = Color.White.copy(alpha = 0.45f),
                    modifier = Modifier.padding(top = 4.dp, bottom = 18.dp))
                ActivityType.cardio.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                        pair.forEach { type -> MachineTile(type, type == last, Modifier.weight(1f)) { onPick(type) } }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                    Icon(Icons.Outlined.Info, null, tint = Color.White.copy(alpha = 0.4f), modifier = Modifier.size(14.dp).padding(top = 1.dp))
                    Text("On a treadmill your steps give the distance. On the other machines, add the distance from the machine's screen when you finish.",
                        fontSize = 13.sp, color = Color.White.copy(alpha = 0.4f))
                }
            }
        }
    }
}

/** The machine's colour with its belt, like the Indoor card on Home. */
@Composable
private fun MachineTile(type: ActivityType, lastUsed: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier.height(132.dp).clip(shape)
            .then(if (lastUsed) Modifier.border(1.5.dp, Color.White.copy(alpha = 0.35f), shape) else Modifier)
            .clickable(onClick = onClick)
    ) {
        CardioBackdrop(Modifier.matchParentSize(), type = type, icon = null, beltHeight = 16.dp)
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.size(38.dp).background(Color.Black.copy(alpha = 0.3f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(type.cardioIcon(), null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.weight(1f))
                if (lastUsed) {
                    Text("Last used", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.3f)).padding(horizontal = 7.dp, vertical = 3.dp))
                }
            }
            Spacer(Modifier.weight(1f))
            Text(type.cardioTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
            Text(when {
                type.indoorDistanceFromSteps -> "Distance from your steps"
                type.indoorCountsSteps -> "Time and steps"
                else -> "Time"
            }, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.7f), maxLines = 1)
        }
    }
}

// MARK: - Recorder (indoors)

/** In place of the map on a machine: the figure, then steps and cadence (or what's recorded). */
@Composable
fun BoxScope.IndoorRecorderBackdrop(s: ActivityRecorder.Snapshot) {
    val colors = s.type.cardioGradient
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(colors[1].copy(alpha = 0.85f), colors[0], Color.Black))))
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 150.dp),
    ) {
        Icon(s.type.cardioIcon(), null, tint = Color.White, modifier = Modifier.size(64.dp))
        if (s.state == ActivityRecorder.State.Idle) {
            Text(when {
                s.type.indoorDistanceFromSteps -> "Keep your phone on you — your steps give the distance and pace."
                s.type.indoorCountsSteps -> "Keep your phone in your pocket to count your steps. You can add the machine's distance when you finish."
                else -> "Your time is recorded. You can add the distance the machine shows when you finish."
            }, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.55f),
                textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 40.dp))
        } else if (s.type.indoorCountsSteps) {
            Row(horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                BigStat(ActivityFormat.steps(s.steps), "Steps")
                BigStat(s.cadence?.let { String.format(java.util.Locale.US, "%.0f", it) } ?: "–", "Cadence")
            }
        }
    }
}

@Composable
private fun BigStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        RawText(value, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.45f))
    }
}

/** The machine's name in the recorder's top bar (or that steps can't be counted). */
@Composable
fun IndoorBadge(s: ActivityRecorder.Snapshot, stepsUsable: Boolean) {
    val ok = stepsUsable || !s.type.indoorCountsSteps
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clip(RoundedCornerShape(50))
        .background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (ok) Color(0xFF30D158) else Color(0xFFFF453A)))
        Spacer(Modifier.width(6.dp))
        Text(if (ok) s.type.machineName else "Step counter off", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

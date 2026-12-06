@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.vasilisneo.trackstar.ui.screens.main.activity

// Cardio: the Home card for indoor machines — treadmill run / walk (distance from the step counter),
// bike, rower, elliptical and stair climber — recorded without GPS. The card opens a list of the
// machines; the recorder then opens for the one picked. Ports iOS CardioViews.swift.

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
                Text("Cardio", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                if (!intro) {
                    RawText(when (week.size) {
                        0 -> tr("Treadmill, bike, rower and more")
                        1 -> tr("1 cardio session this week")
                        else -> trf("%s cardio sessions this week", week.size)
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

/** Tap the Cardio card → pick the machine → the recorder opens for it. Each row says what's recorded. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardioPickerSheet(last: ActivityType?, onPick: (ActivityType) -> Unit, onDismiss: () -> Unit) {
    TrackstarBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF12121C)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Choose a machine", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White,
                modifier = Modifier.padding(bottom = 6.dp))
            ActivityType.cardio.forEach { type ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardFill)
                        .clickable { onPick(type) }.padding(12.dp),
                ) {
                    Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                        CardioBackdrop(Modifier.fillMaxSize(), type = type, icon = null, beltHeight = 10.dp)
                        Icon(type.cardioIcon(), null, tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(type.cardioTitle, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            if (type == last) {
                                Spacer(Modifier.width(6.dp))
                                Text("Last used", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TrackstarAccent,
                                    modifier = Modifier.clip(RoundedCornerShape(50)).background(TrackstarAccent.copy(alpha = 0.15f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp))
                            }
                        }
                        Text(when {
                            type.indoorDistanceFromSteps -> "Distance, pace and steps from your step counter"
                            type.indoorCountsSteps -> "Time and steps — add the machine's distance after"
                            else -> "Time — add the machine's distance after"
                        }, fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(20.dp))
                }
            }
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

package com.vasilisneo.trackstar.ui.screens.main.workout

// The cards a minimised workout or GPS recording leaves at the top of Home (on every day): what it
// is, whether it's running, the clock, and a summary below. Tapping brings the full screen back.
// Replaces the bottom mini-bar and the in-progress card. Ports iOS Shared/LiveCard.swift.

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text as RawText
import com.vasilisneo.trackstar.data.activity.ActivityFormat
import com.vasilisneo.trackstar.data.activity.ActivityRecorder
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.screens.main.activity.cardioIcon
import com.vasilisneo.trackstar.ui.screens.main.activity.icon
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent

private val Orange = Color(0xFFFF9F0A)
private val Red = Color(0xFFFF453A)

@Composable
private fun LiveCard(icon: ImageVector, title: String, status: String, paused: Boolean, clock: String,
                     onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.06f))
            .clickable(onClick = onClick).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(TrackstarAccent), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                RawText(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiveDot(if (paused) Orange else Red, pulsing = !paused)
                    Spacer(Modifier.width(6.dp))
                    Text(status, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = if (paused) Orange else Color.White.copy(alpha = 0.6f))
                }
            }
            Spacer(Modifier.width(8.dp))
            RawText(clock, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = if (paused) Orange else Color.White)
            Icon(Icons.Filled.KeyboardArrowUp, tr("Open"), tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.size(20.dp))
        }
        content()
    }
}

/** A small "live" dot that gently pulses while running. */
@Composable
private fun LiveDot(color: Color, pulsing: Boolean) {
    val alpha = if (pulsing) {
        val t = rememberInfiniteTransition(label = "liveDot")
        t.animateFloat(1f, 0.35f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "liveDotAlpha").value
    } else 1f
    Box(Modifier.size(8.dp).alpha(alpha).clip(CircleShape).background(color))
}

/** A minimised workout: what you're on now (or resting before it), and the sets done. */
@Composable
fun LiveSessionCard(session: ActiveSessionViewModel, onOpen: () -> Unit) {
    LiveCard(Icons.Filled.FitnessCenter, session.title.ifBlank { tr("Workout") }, "In progress", paused = false,
        clock = elapsed(session.elapsedSeconds), onClick = onOpen) {
        session.currentExercise?.let { current ->
            val (done, total) = session.exerciseProgress(current)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                    Icon(if (session.isResting) Icons.Filled.Timer else Icons.Filled.FitnessCenter, null, tint = TrackstarAccent,
                        modifier = Modifier.size(15.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(if (session.isResting) "Resting · up next" else "Current exercise", fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.45f))
                    RawText(current.name.orEmpty(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                RawText(trf("Set %1\$s of %2\$s", minOf(done + 1, total), total), fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.6f))
            }
        }
        val progress = session.completedSets.toFloat() / maxOf(1, session.totalSets)
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.1f))) {
            Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(TrackstarAccent))
        }
        RawText(trf("%1\$s/%2\$s sets", session.completedSets, session.totalSets), fontSize = 13.sp,
            fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.55f))
    }
}

/** A minimised GPS recording (run, walk, hike, ride, slopes). */
@Composable
fun LiveRecordingCard(s: ActivityRecorder.Snapshot, onOpen: () -> Unit) {
    val paused = s.state == ActivityRecorder.State.Paused
    val indoor = s.isIndoor
    // A bike / rower has only its time (the clock) — nothing else to show.
    val hasStats = !indoor || s.type.indoorCountsSteps
    LiveCard(if (indoor) s.type.cardioIcon() else s.type.icon(), tr(if (indoor) s.type.cardioTitle else s.type.label),
        if (paused) "Paused" else "Recording", paused, clock = ActivityFormat.duration(s.movingSeconds), onClick = onOpen) {
        if (hasStats) Row(Modifier.fillMaxWidth()) {
            if (indoor && !s.type.indoorDistanceFromSteps) {
                Stat(ActivityFormat.steps(s.steps), "Steps")
                Stat(s.cadence?.let { String.format(java.util.Locale.US, "%.0f", it) } ?: "–", "Cadence")
            } else if (indoor) {
                Stat(ActivityFormat.distance(s.distanceMeters), "Kilometers")
                Stat(ActivityFormat.pace(s.currentPaceSecondsPerKm), "Pace /km")
                Stat(ActivityFormat.steps(s.steps), "Steps")
            } else if (s.type.isSlope) {
                Stat("${s.slopeRuns}", "Runs")
                Stat(String.format(java.util.Locale.US, "%.0f m", s.slopeVerticalMeters), "Vertical")
                Stat(String.format(java.util.Locale.US, "%.0f", s.slopeTopSpeedKmh), "Top km/h")
            } else {
                Stat(ActivityFormat.distance(s.distanceMeters), "Kilometers")
                if (s.type.usesPace) Stat(ActivityFormat.pace(s.currentPaceSecondsPerKm), "Pace /km")
                else Stat(ActivityFormat.speed(s.currentSpeedKmh), "km/h")
                Stat(String.format(java.util.Locale.US, "%.0f m", s.elevationGainMeters), "Elevation")
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Stat(value: String, label: String) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        RawText(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.45f))
    }
}

private fun elapsed(seconds: Int): String {
    val h = seconds / 3600; val m = (seconds % 3600) / 60; val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

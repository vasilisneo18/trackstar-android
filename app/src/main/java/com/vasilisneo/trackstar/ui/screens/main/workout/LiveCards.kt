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
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import kotlinx.coroutines.launch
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

/** A minimised workout: what you're on now (or resting before it), and the sets done. One started
 *  over 12 hours ago was left, so it asks what to do with it instead (UnfinishedSessionCard). */
@Composable
fun LiveSessionCard(session: ActiveSessionViewModel, onOpen: () -> Unit, onSaved: () -> Unit = {}, onDiscard: () -> Unit = {}) {
    if (session.isStale) {
        UnfinishedSessionCard(session, onSaved, onDiscard)
        return
    }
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

/** A workout left unfinished: when it was started and what was logged, to save as it is or discard.
 *  iOS: UnfinishedSessionCard. */
@Composable
private fun UnfinishedSessionCard(session: ActiveSessionViewModel, onSaved: () -> Unit, onDiscard: () -> Unit) {
    var confirmDiscard by remember { mutableStateOf(false) }
    val started = remember(session.startedAt) {
        java.time.Instant.ofEpochMilli(session.startedAt).atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", java.util.Locale.ENGLISH))
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.06f)).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(Orange.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.History, null, tint = Orange, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Unfinished workout", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                RawText(listOf(session.title.ifBlank { tr("Workout") }, trf("Started %s", started)).joinToString(" · "),
                    fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.6f),
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        RawText(
            if (session.loggedCount == 0) tr("No sets were logged.")
            else trf("%1\$s of %2\$s sets logged. Save them, or discard the workout.", session.loggedCount, session.totalSets),
            fontSize = 14.sp, color = Color.White.copy(alpha = 0.75f),
        )
        if (session.saveFailed) Text("Couldn't save. Check your connection and try again.", fontSize = 13.sp, color = Red)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.08f))
                    .clickable(enabled = !session.isSaving) { if (session.loggedCount > 0) confirmDiscard = true else onDiscard() },
                contentAlignment = Alignment.Center,
            ) { Text("Discard", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Red) }
            if (session.loggedCount > 0) Box(
                Modifier.weight(1.4f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(TrackstarAccent)
                    .clickable(enabled = !session.isSaving) { session.finish(onSaved) },
                contentAlignment = Alignment.Center,
            ) {
                if (session.isSaving) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                else Text("Save what I logged", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
        }
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            containerColor = Color(0xFF1A1A26),
            title = { Text("Discard workout?", color = Color.White) },
            text = { Text("The sets you logged will be lost.", color = Color.White.copy(alpha = 0.7f)) },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; onDiscard() }) { Text("Discard", color = Red) } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Cancel", color = Color.White) } },
        )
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

/** A recording going on the watch: its clock and stats, with Pause / Resume and Stop that act on
 *  the watch (LiveMirror). Stop asks to save or discard. iOS: the watch recording on Home. */
@Composable
fun WatchRecordingCard(r: com.vasilisneo.trackstar.data.wear.WatchRecording) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    androidx.compose.runtime.LaunchedEffect(r) { while (true) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1_000) } }
    var confirmStop by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var unreachable by remember { mutableStateOf(false) }
    fun send(action: String) {
        sending = true
        scope.launch {
            if (!com.vasilisneo.trackstar.data.wear.LiveMirror.sendToWatch(action)) unreachable = true
            sending = false
        }
    }
    LiveCard(if (r.indoor) r.type.cardioIcon() else r.type.icon(), tr(r.title),
        if (r.paused) "Paused on watch" else "On your watch", r.paused,
        clock = ActivityFormat.duration(r.movingSeconds(now)), onClick = {}) {
        Row(Modifier.fillMaxWidth()) {
            if (r.type.isSlope) {
                Stat("${r.runs}", "Runs")
                Stat(String.format(java.util.Locale.US, "%.0f m", r.verticalMeters), "Vertical")
                Stat(String.format(java.util.Locale.US, "%.0f", r.topSpeedKmh), "Top km/h")
            } else {
                if (r.measuresDistance) Stat(ActivityFormat.distance(r.distanceMeters), "Kilometers")
                if (r.measuresDistance) {
                    if (r.type.usesPace) Stat(ActivityFormat.pace(r.paceSecondsPerKm), "Pace /km")
                    else Stat(ActivityFormat.speed(r.speedKmh), "km/h")
                } else Stat(String.format(java.util.Locale.US, "%.0f", r.calories), "kcal")
                Stat(if (r.heartRate > 0) "${r.heartRate.toInt()}" else "–", "bpm")
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WatchControl(if (r.paused) "Resume" else "Pause", if (r.paused) Color(0xFF30D158) else Orange, !sending) {
                send(if (r.paused) "resume" else "pause")
            }
            WatchControl("Stop", Red, !sending) { confirmStop = true }
        }
    }
    if (confirmStop) AlertDialog(
        onDismissRequest = { confirmStop = false },
        containerColor = Color(0xFF1A1A26),
        title = { Text("End activity?", color = Color.White) },
        confirmButton = { TextButton(onClick = { confirmStop = false; send("save") }) { Text("Save", color = Color.White) } },
        dismissButton = { TextButton(onClick = { confirmStop = false; send("discard") }) { Text("Discard", color = Red) } },
    )
    if (unreachable) AlertDialog(
        onDismissRequest = { unreachable = false },
        containerColor = Color(0xFF1A1A26),
        title = { Text("Couldn't reach your watch", color = Color.White) },
        confirmButton = { TextButton(onClick = { unreachable = false }) { Text("OK", color = Color.White) } },
    )
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.WatchControl(title: String, tint: Color, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.weight(1f).height(40.dp).clip(CircleShape).background(tint.copy(alpha = 0.2f))
        .clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = tint)
    }
}

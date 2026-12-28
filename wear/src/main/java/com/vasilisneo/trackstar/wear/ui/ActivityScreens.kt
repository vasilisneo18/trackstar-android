package com.vasilisneo.trackstar.wear.ui

// The Activity, Indoor and Slopes cards → pick what to record (the phone's icons), then record it:
// Start, then time, distance, pace (speed on a ride) and heart rate — calories instead of distance
// on a machine that has none — with Pause / Resume and Stop. On the slopes: speed, runs, vertical
// and whether you're skiing or on a lift. Stop asks to save or discard; saving sends it to the
// phone. A recording going on the phone opens here with its controls, which act on the phone.
// iOS: ActivityPickerView.swift, ActivityRecordView.swift, PhoneRecordingView.swift.

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.vasilisneo.trackstar.wear.data.ActivityRecorder
import com.vasilisneo.trackstar.wear.data.LiveMirror
import com.vasilisneo.trackstar.wear.data.MirroredRecording
import com.vasilisneo.trackstar.wear.data.RecordKind
import com.vasilisneo.trackstar.wear.data.SlopeAnalyzer
import com.vasilisneo.trackstar.wear.data.WatchFormat
import com.vasilisneo.trackstar.wear.data.WatchStore
import com.vasilisneo.trackstar.wear.data.WorkoutManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private val Orange = Color(0xFFFF9F0A)
private val GreenC = Color(0xFF30D158)
private val RedC = Color(0xFFFF453A)

/** "activity" → Run / Walk / Ride, "indoor" → the machines, "slopes" → Ski / Snowboard. */
@Composable
fun ActivityPickerScreen(group: String, onPick: (String) -> Unit) {
    val (title, kinds) = when (group) {
        "indoor" -> "Indoor" to RecordKind.machines
        "slopes" -> "Slopes" to RecordKind.slopes
        else -> "Activity" to RecordKind.outdoor
    }
    val listState = rememberScalingLazyListState()
    val accent = WatchStore.theme.accent
    ScreenScaffold(scrollState = listState) { _ ->
        ThemedBackground {
            ScalingLazyColumn(state = listState, contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 28.dp, bottom = 40.dp)) {
                item { ListHeader { Text(title, fontWeight = FontWeight.Bold) } }
                kinds.forEach { kind ->
                    item(key = kind.id) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.08f))
                                .clickable { onPick(kind.id) }.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(Modifier.size(40.dp).background(Color.White.copy(alpha = 0.12f), CircleShape), contentAlignment = Alignment.Center) {
                                Icon(activityIcon(kind.type, kind.indoor), null, tint = accent, modifier = Modifier.size(22.dp))
                            }
                            Text(kind.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ActivityRecordScreen(kind: RecordKind, onDone: () -> Unit) {
    val context = LocalContext.current
    val recorder = ActivityRecorder
    val accent = WatchStore.theme.accent
    val recordingThis = recorder.isActive && recorder.kind?.id == kind.id
    var confirmStop by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    DisposableEffect(kind.id) {
        recorder.prepare(kind)
        onDispose { recorder.stopPreparing() }
    }
    // Finished from the phone: back to Today.
    var wasActive by remember { mutableStateOf(recordingThis) }
    LaunchedEffect(recordingThis) {
        if (wasActive && !recordingThis && !saving) onDone()
        wasActive = recordingThis
    }
    // While recording, Back keeps it going (the card on Today brings it back).
    BackHandler(enabled = recordingThis) { onDone() }

    fun finish(keep: Boolean) {
        saving = true
        context.play(if (keep) Haptic.Success else Haptic.Stop)
        recorder.finish(keep)
        saving = false
        onDone()
    }

    ThemedBackground {
        when {
            !recordingThis -> StartScreen(kind, accent) {
                context.play(Haptic.Start)
                recorder.start(kind)
            }
            kind.isSlope -> SlopesRecording(kind, accent) { confirmStop = true }
            else -> Recording(kind, accent) { confirmStop = true }
        }
        ChoiceDialog(confirmStop, "End activity?", null, listOf(
            Choice("Save") { finish(keep = true) },
            Choice("Discard", destructive = true) { finish(keep = false) },
        ), onDismiss = { confirmStop = false })
    }
}

@Composable
private fun StartScreen(kind: RecordKind, accent: Color, onStart: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
        Text(kind.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Box(Modifier.size(56.dp).background(Color.White.copy(alpha = 0.12f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(activityIcon(kind.type, kind.indoor), null, tint = accent, modifier = Modifier.size(28.dp))
        }
        if (kind.indoor) {
            Text(if (kind.measuresDistance) "Distance from your steps" else "Time and heart rate",
                fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(6.dp).background(if (ActivityRecorder.hasFix) GreenC else Orange, CircleShape))
                Text(if (ActivityRecorder.hasFix) "GPS ready" else "Finding GPS…", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
            }
        }
        if (LiveMirror.phoneRecording != null) {
            // One recording at a time: the phone's is controlled from its card on Today.
            Row(Modifier.fillMaxWidth().height(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Smartphone, null, modifier = Modifier.size(14.dp), tint = Color.White.copy(alpha = 0.7f))
                Text(" Recording on phone", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.7f))
            }
        } else {
            Row(Modifier.fillMaxWidth().height(44.dp).clip(CircleShape).background(accent).clickable(onClick = onStart),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                Text(" Start", color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1_000) } }
    return now
}

@Composable
private fun Recording(kind: RecordKind, accent: Color, onStop: () -> Unit) {
    val recorder = ActivityRecorder
    val now = rememberNow()
    val paused = recorder.state == ActivityRecorder.State.Paused
    Column(Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, top = 26.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(WatchFormat.longClock(recorder.movingSeconds(now)), fontSize = 32.sp, fontWeight = FontWeight.SemiBold,
            color = if (paused) Orange else accent)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(if (kind.measuresDistance) WatchFormat.km(recorder.distanceMeters) else "${WorkoutManager.activeCalories.toInt()}",
                fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(if (kind.measuresDistance) " km" else " kcal", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(bottom = 3.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (kind.measuresDistance) Metric(paceOrSpeed(kind, now), if (kind.usesPace) "/km" else "km/h")
            Metric(heartRateText(), "bpm", Icons.Filled.Favorite)
        }
        Spacer(Modifier.weight(1f))
        Controls(paused, onStop)
    }
}

@Composable
private fun SlopesRecording(kind: RecordKind, accent: Color, onStop: () -> Unit) {
    val recorder = ActivityRecorder
    val stats = recorder.slopeStats
    val now = rememberNow()
    val paused = recorder.state == ActivityRecorder.State.Paused
    val phase = when {
        paused -> "Paused"
        recorder.slopePhase == SlopeAnalyzer.Phase.Skiing -> if (kind.type == "snowboard") "Riding" else "Skiing"
        recorder.slopePhase == SlopeAnalyzer.Phase.OnLift -> "On a lift"
        else -> "Waiting"
    }
    Column(Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(WatchFormat.longClock(recorder.movingSeconds(now)), fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                color = if (paused) Orange else accent)
            Spacer(Modifier.weight(1f))
            Text(phase, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.15f)).padding(horizontal = 7.dp, vertical = 3.dp))
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${Math.round(recorder.currentSpeedKmh)}", fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text(" km/h", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.padding(bottom = 4.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Metric("${stats?.runCount ?: 0}", "runs")
            Metric(WatchFormat.grouped((stats?.verticalMeters ?: 0.0).toInt()), "m", Icons.AutoMirrored.Filled.TrendingDown, accent)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Metric("${Math.round(stats?.topSpeedKmh ?: 0.0)}", "top", Icons.Filled.Bolt, Color(0xFFFFD60A))
            Metric(heartRateText(), "bpm", Icons.Filled.Favorite)
        }
        Spacer(Modifier.weight(1f))
        Controls(paused, onStop)
    }
}

private fun heartRateText() = if (WorkoutManager.heartRate > 0) "${WorkoutManager.heartRate.toInt()}" else "--"

private fun paceOrSpeed(kind: RecordKind, now: Long): String {
    val recorder = ActivityRecorder
    if (kind.usesPace) {
        // Indoors there's no GPS for the latest pace: the average so far.
        val pace = if (kind.indoor) recorder.averagePace.takeIf { recorder.state == ActivityRecorder.State.Recording }
        else recorder.currentPaceSecondsPerKm
        return if (pace == null || pace >= 3600) "--" else WatchFormat.clock(pace.toInt())
    }
    val seconds = recorder.movingSeconds(now)
    if (seconds <= 0 || recorder.distanceMeters <= 0) return "--"
    return String.format(Locale.US, "%.1f", recorder.distanceMeters / 1000 / (seconds / 3600.0))
}

@Composable
private fun Controls(paused: Boolean, onStop: () -> Unit) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ControlButton(if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, if (paused) GreenC else Orange) {
            if (paused) { context.play(Haptic.Start); ActivityRecorder.resume() }
            else { context.play(Haptic.Stop); ActivityRecorder.pause() }
        }
        ControlButton(Icons.Filled.Stop, RedC, onClick = onStop)
    }
}

@Composable
private fun RowScope.ControlButton(icon: ImageVector, tint: Color, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.weight(1f).height(44.dp).clip(CircleShape).background(tint.copy(alpha = 0.22f))
        .clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

/** A recording going on the phone, opened from its card on Today. */
@Composable
fun PhoneRecordingScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val recording = LiveMirror.phoneRecording
    var confirmStop by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var unreachable by remember { mutableStateOf(false) }
    val accent = WatchStore.theme.accent

    // Finished on the phone (or from here): back to Today.
    LaunchedEffect(recording == null) { if (recording == null) onDone() }

    fun send(action: String) {
        sending = true
        scope.launch {
            val ok = LiveMirror.sendToPhone(action)
            sending = false
            if (!ok) { context.play(Haptic.Failure); unreachable = true }
        }
    }

    ThemedBackground {
        if (recording != null) PhoneRecordingContent(recording, accent, sending,
            onToggle = {
                context.play(if (recording.paused) Haptic.Start else Haptic.Stop)
                send(if (recording.paused) "resume" else "pause")
            },
            onStop = { confirmStop = true })
        ChoiceDialog(confirmStop, "End activity?", null, listOf(
            Choice("Save") { send("save") },
            Choice("Discard", destructive = true) { send("discard") },
        ), onDismiss = { confirmStop = false })
        ChoiceDialog(unreachable, "Couldn't reach your phone", null, emptyList(), onDismiss = { unreachable = false })
    }
}

@Composable
private fun PhoneRecordingContent(recording: MirroredRecording, accent: Color, sending: Boolean, onToggle: () -> Unit, onStop: () -> Unit) {
    val now = rememberNow()
    Column(Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Smartphone, null, modifier = Modifier.size(12.dp), tint = if (recording.paused) Orange else Color.White.copy(alpha = 0.6f))
            Text(if (recording.paused) " Paused on phone" else " On phone", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                color = if (recording.paused) Orange else Color.White.copy(alpha = 0.6f))
        }
        Text(WatchFormat.longClock(recording.movingSeconds(now)), fontSize = 32.sp, fontWeight = FontWeight.SemiBold,
            color = if (recording.paused) Orange else accent)
        if (recording.isSlope) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Metric("${recording.runs}", "runs")
                Metric(WatchFormat.grouped(recording.verticalMeters.toInt()), "m", Icons.AutoMirrored.Filled.TrendingDown, accent)
            }
            Metric("${Math.round(recording.topSpeedKmh)}", "top", Icons.Filled.Bolt, Color(0xFFFFD60A))
        } else if (recording.measuresDistance) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(WatchFormat.km(recording.distanceMeters), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(" km", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.padding(bottom = 3.dp))
            }
            val pace = recording.paceSecondsPerKm
            Metric(
                if (recording.usesPace) (if (pace == null || pace >= 3600) "--" else WatchFormat.clock(pace.toInt()))
                else if (recording.speedKmh > 0) String.format(Locale.US, "%.1f", recording.speedKmh) else "--",
                if (recording.usesPace) "/km" else "km/h",
            )
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ControlButton(if (recording.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                if (recording.paused) GreenC else Orange, enabled = !sending, onClick = onToggle)
            ControlButton(Icons.Filled.Stop, RedC, enabled = !sending, onClick = onStop)
        }
    }
}

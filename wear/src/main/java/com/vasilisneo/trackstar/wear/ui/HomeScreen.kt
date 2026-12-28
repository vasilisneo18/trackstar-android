package com.vasilisneo.trackstar.wear.ui

// Watch home: full-width cards like the phone's Home — today's sessions (Start, or Done once
// logged), Activity, Indoor, Slopes and Steps, and a recording going on the phone. A workout left
// running (or started on the phone) opens straight up (TrackstarApp). iOS: ContentView.swift.

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.vasilisneo.trackstar.wear.data.ActivityRecorder
import com.vasilisneo.trackstar.wear.data.LiveMirror
import com.vasilisneo.trackstar.wear.data.MirroredRecording
import com.vasilisneo.trackstar.wear.data.PhoneLink
import com.vasilisneo.trackstar.wear.data.StepCounter
import com.vasilisneo.trackstar.wear.data.WatchFormat
import com.vasilisneo.trackstar.wear.data.WatchStore
import com.vasilisneo.trackstar.wear.data.WatchWorkout
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    onOpenWorkout: () -> Unit,
    onOpenPicker: (String) -> Unit,
    onOpenPhoneRecording: () -> Unit,
    onOpenRecording: (String) -> Unit,
) {
    val context = LocalContext.current
    val store = WatchStore
    val accent = store.theme.accent
    val listState = rememberScalingLazyListState()

    // The watch counts steps itself — live even with the phone away.
    LaunchedEffect(Unit) { StepCounter.start(context) }

    ScreenScaffold(scrollState = listState) { padding ->
        ThemedBackground {
            ScalingLazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 28.dp, bottom = 40.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                item { ListHeader { Text("Today", fontWeight = FontWeight.Bold) } }
                LiveMirror.phoneRecording?.let { recording ->
                    item { PhoneRecordingCard(recording, onOpenPhoneRecording) }
                }
                // A recording going here: back to it.
                if (ActivityRecorder.isActive) {
                    ActivityRecorder.kind?.let { kind ->
                        item {
                            WatchTile(activityIcon(kind.type), kind.title, Color(0xFF30D158), onClick = { onOpenRecording(kind.id) },
                                backdrop = { SessionBackdrop() }) {
                                TileDetail(if (ActivityRecorder.state == ActivityRecorder.State.Paused) "Paused" else "Recording")
                                Box(Modifier.padding(top = 4.dp)) { Pill("Open", Icons.Filled.PlayArrow, filled = true) { onOpenRecording(kind.id) } }
                            }
                        }
                    }
                }
                val active = store.active
                when {
                    active != null -> item { ResumeCard(active, onOpenWorkout) }
                    store.todaySessions.isEmpty() -> item { EmptyCard(accent) }
                    else -> store.todaySessions.forEach { workout ->
                        item(key = workout.id) {
                            SessionCard(workout, accent) {
                                store.start(workout, context)
                                onOpenWorkout()
                            }
                        }
                    }
                }
                item {
                    WatchTile(Icons.Filled.Route, "Activity", accent, framed = true, onClick = { onOpenPicker("activity") },
                        backdrop = { ActivityBackdrop(accent) }) {
                        TileDetail("${WatchFormat.km(store.activity?.weekMeters ?: 0.0)} km this week")
                        store.activity?.latest?.let { l ->
                            TileDetail("${l.label} · ${WatchFormat.km(l.distanceMeters)} km · ${WatchFormat.relativeDay(l.startedAtMs)}")
                        }
                    }
                }
                item {
                    val count = store.indoor?.weekCount ?: 0
                    WatchTile(Icons.Filled.Favorite, "Indoor", accent, framed = true, onClick = { onOpenPicker("indoor") },
                        backdrop = { IndoorBackdrop() }) {
                        TileDetail(if (count > 0) "${WatchFormat.count(count, "indoor session")} this week" else "Treadmill, bike, rower and more")
                        store.indoor?.weekMeters?.takeIf { it > 0 }?.let { TileDetail("${WatchFormat.km(it)} km") }
                    }
                }
                item {
                    val runs = store.slopes?.runs ?: 0
                    WatchTile(activityIcon(store.slopes?.type ?: "ski"), "Slopes", accent, framed = true,
                        onClick = { onOpenPicker("slopes") }, backdrop = { SlopesBackdrop() }) {
                        TileDetail(if (runs > 0) "$runs runs this season" else "Ski & snowboard")
                        store.slopes?.verticalMeters?.takeIf { it > 0 }?.let { TileDetail("${it.toInt()} m vertical") }
                    }
                }
                item { StepsCard(accent) }
            }
        }
    }
}

@Composable
private fun SessionCard(workout: WatchWorkout, accent: Color, onStart: () -> Unit) {
    WatchTile(
        if (workout.doneToday) Icons.Filled.Check else Icons.Filled.FitnessCenter,
        workout.title.ifBlank { "Workout" },
        if (workout.doneToday) Color(0xFF30D158) else accent,
        backdrop = { SessionBackdrop() },
    ) {
        TileDetail("${WatchFormat.count(workout.exercises.size, "exercise")} · ${WatchFormat.count(workout.totalSets, "set")}")
        Box(Modifier.padding(top = 4.dp)) {
            if (workout.doneToday) Pill("Done", Icons.Filled.Check, filled = false)
            else Pill("Start", Icons.Filled.PlayArrow, onClick = onStart)
        }
    }
}

@Composable
private fun ResumeCard(workout: WatchWorkout, onOpen: () -> Unit) {
    WatchTile(Icons.Filled.RadioButtonChecked, workout.title, Color(0xFF30D158), onClick = onOpen, backdrop = { SessionBackdrop() }) {
        TileDetail("In progress · ${workout.completedSets} of ${workout.totalSets} sets")
        Box(Modifier.padding(top = 4.dp)) { Pill("Resume", Icons.Filled.PlayArrow, onClick = onOpen) }
    }
}

/** Nothing to start: no Trackstar on the phone, nothing heard from it yet, or a rest day. */
@Composable
private fun EmptyCard(accent: Color) {
    val noApp = !PhoneLink.companionInstalled
    val unheard = !WatchStore.hasHeardFromPhone
    val title = when {
        noApp -> "Get Trackstar on your phone"
        unheard -> "Open Trackstar on your phone"
        else -> "Rest day"
    }
    val detail = when {
        noApp -> "Your plan comes from the phone app."
        unheard -> "Your plan shows here once it opens."
        else -> "No workout planned today"
    }
    WatchTile(if (noApp || unheard) Icons.Filled.Smartphone else Icons.Filled.Bedtime, title, accent,
        backdrop = { SessionBackdrop() }) { TileDetail(detail) }
}

@Composable
private fun PhoneRecordingCard(recording: MirroredRecording, onOpen: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(recording) { while (true) { now = System.currentTimeMillis(); delay(1_000) } }
    val clock = WatchFormat.longClock(recording.movingSeconds(now))
    WatchTile(activityIcon(recording.type), recording.title, if (recording.paused) Color(0xFFFF9F0A) else Color(0xFF30D158),
        onClick = onOpen, backdrop = { SessionBackdrop() }) {
        TileDetail(if (recording.paused) "Paused on phone · $clock" else "On phone · $clock")
        Box(Modifier.padding(top = 4.dp)) { Pill("Open", Icons.Filled.Smartphone, onClick = onOpen) }
    }
}

@Composable
private fun StepsCard(accent: Color) {
    val store = WatchStore
    val progress = if (store.stepGoal > 0) minOf(1f, store.todaySteps / store.stepGoal.toFloat()) else 0f
    WatchTile(Icons.AutoMirrored.Filled.DirectionsWalk, "Steps", accent, backdrop = { PlainBackdrop() }) {
        Text(WatchFormat.grouped(store.todaySteps), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.15f))) {
            Box(Modifier.fillMaxWidth(progress).height(5.dp).clip(CircleShape).background(accent))
        }
        TileDetail("Goal ${WatchFormat.grouped(store.stepGoal)}")
    }
}

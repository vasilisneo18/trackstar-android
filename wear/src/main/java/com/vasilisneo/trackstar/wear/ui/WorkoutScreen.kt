package com.vasilisneo.trackstar.wear.ui

// One exercise per page (a superset's two on one page, round by round): the next set's target,
// adjustable with the crown (tap reps or weight, then turn), Log set (or skip: the set, the
// exercise, or "Do it later" — it comes back once the rest are done), then the set's rest from the
// plan. Timed sets run a countdown. Elapsed time and heart rate along the top; the last page
// finishes (once every set is logged or skipped) or discards the workout.
// iOS: ActiveWorkoutView.swift.

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.HorizontalPageIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import com.vasilisneo.trackstar.wear.data.ExerciseUnit
import com.vasilisneo.trackstar.wear.data.SetKind
import com.vasilisneo.trackstar.wear.data.WatchFormat
import com.vasilisneo.trackstar.wear.data.WatchSet
import com.vasilisneo.trackstar.wear.data.WatchStore
import com.vasilisneo.trackstar.wear.data.WatchWorkout
import com.vasilisneo.trackstar.wear.data.WorkoutManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil

private val Green = Color(0xFF30D158)
private val Red = Color(0xFFFF453A)
private val Yellow = Color(0xFFFFD60A)

private data class Rest(val endsAtMs: Long, val totalSec: Int)

@Composable
fun WorkoutScreen(onClose: () -> Unit, demoRest: Boolean = false, demoTimedRunning: Boolean = false) {
    val workout = WatchStore.active
    if (workout == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = WatchStore.theme.accent
    val units = ExerciseUnit.units(workout.exercises)
    var rest by remember { mutableStateOf(if (demoRest) Rest(System.currentTimeMillis() + 72_000, 90) else null) }
    var confirmLeave by remember { mutableStateOf(false) }

    fun isLater(unit: ExerciseUnit) = unit.exercises.all { it.id in WatchStore.laterIds }

    /** The next exercise to do — those put off for later only once the rest are done. */
    fun firstIncompleteIndex(w: WatchWorkout): Int {
        val all = ExerciseUnit.units(w.exercises)
        val open = all.indices.filter { !all[it].isComplete }
        return open.firstOrNull { !isLater(all[it]) } ?: open.firstOrNull() ?: all.size
    }

    val pager = rememberPagerState(initialPage = firstIncompleteIndex(workout)) { units.size + 1 }

    fun unit(index: Int): ExerciseUnit? = WatchStore.active?.let { ExerciseUnit.units(it.exercises).getOrNull(index) }

    /** When the page's exercise (or superset) is done, move on to the next unfinished one (or Finish). */
    fun advanceIfDone() {
        val w = WatchStore.active ?: return
        val current = unit(pager.currentPage) ?: return
        if (current.isComplete) scope.launch { pager.animateScrollToPage(firstIncompleteIndex(w)) }
    }

    fun endRest() { rest = null; advanceIfDone() }

    fun log(index: Int, reps: Int?, weight: Double?, held: Int?) {
        val next = unit(index)?.next ?: return
        WatchStore.log(next.exercise.id, next.set.id, reps, weight, held)
        context.play(Haptic.Click)
        val finished = WatchStore.active?.isComplete ?: false
        // A superset: straight on to the other exercise's set in the round; the rest comes after it.
        val partnerNext = unit(index)?.next?.let { it.round == next.round } ?: false
        if (next.set.restSeconds > 0 && !finished && !partnerNext) {
            rest = Rest(System.currentTimeMillis() + next.set.restSeconds * 1000L, next.set.restSeconds)
        } else advanceIfDone()
    }

    fun end(keep: Boolean) {
        WatchStore.finish(keep)
        context.play(if (keep) Haptic.Success else Haptic.Click)
        onClose()
    }

    // A set logged on the phone: its rest runs here too …
    val request = WatchStore.restRequest
    LaunchedEffect(request) {
        if (request != null) {
            WatchStore.restRequest = null
            if (request.endsAtMs > System.currentTimeMillis()) rest = Rest(request.endsAtMs, request.totalSec)
        }
    }
    // … and the page moves on with it.
    LaunchedEffect(workout.completedSets + workout.skippedSets) { advanceIfDone() }
    // The rest ran out.
    LaunchedEffect(rest) {
        val r = rest ?: return@LaunchedEffect
        delay(maxOf(0, r.endsAtMs - System.currentTimeMillis()))
        if (rest == r) { context.play(Haptic.Stop); endRest() }
    }

    BackHandler { onClose() }   // back = minimise: the workout keeps going (Resume on Today)

    ThemedBackground {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { index ->
            if (index < units.size) {
                val u = units[index]
                val othersLeft = units.indices.any { it != index && !units[it].isComplete }
                ExerciseFocusPage(
                    unit = u, accent = accent, isLater = isLater(u), active = pager.currentPage == index,
                    demoTimedRunning = demoTimedRunning,
                    onLog = { reps, weight, held -> log(index, reps, weight, held) },
                    onSkip = {
                        u.next?.let { WatchStore.skip(it.exercise.id, it.set.id) }
                        context.play(Haptic.Click); advanceIfDone()
                    },
                    onSkipExercise = {
                        u.orderedSets.filter { !it.set.isHandled }.forEach { WatchStore.skip(it.exercise.id, it.set.id) }
                        context.play(Haptic.Click); advanceIfDone()
                    },
                    onLater = if (othersLeft && !isLater(u)) ({
                        WatchStore.doLater(u.exercises.map { it.id })
                        context.play(Haptic.Click)
                        WatchStore.active?.let { w -> scope.launch { pager.animateScrollToPage(firstIncompleteIndex(w)) } }
                    }) else null,
                    onUndo = { u.lastHandled?.let { WatchStore.undoLast(it.id) } },
                    onMinimise = onClose,
                    onDismiss = { confirmLeave = true },
                )
            } else {
                FinishPage(
                    isComplete = workout.isComplete,
                    remaining = workout.totalSets - workout.completedSets - workout.skippedSets,
                    skipped = workout.skippedSets,
                    onFinish = { end(keep = true) },
                    onDiscard = { end(keep = false) },
                )
            }
        }
        StatusLine(WatchStore.startedAtMs, WorkoutManager.heartRate, Modifier.align(Alignment.TopCenter).padding(top = 6.dp))
        HorizontalPageIndicator(pagerState = pager, modifier = Modifier.align(Alignment.BottomCenter))
        rest?.let { r ->
            RestOverlay(r.endsAtMs, r.totalSec, accent,
                onAdd = { rest = Rest(r.endsAtMs + 30_000, r.totalSec + 30) },
                onSkip = { endRest() })
        }
        // ✕ on an exercise page, like the phone's: keep going, or throw the workout away.
        ChoiceDialog(confirmLeave, "Leave workout?", "Your progress will be lost if you discard.",
            listOf(Choice("Discard workout", destructive = true) { end(keep = false) }),
            onDismiss = { confirmLeave = false })
    }
}

/** Elapsed time and heart rate, along the top. */
@Composable
private fun StatusLine(startedAtMs: Long?, heartRate: Double, modifier: Modifier) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1_000) } }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (startedAtMs != null) {
            Text(WatchFormat.longClock(((now - startedAtMs) / 1000).toInt()), color = Yellow, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        if (heartRate > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Favorite, null, tint = Red, modifier = Modifier.size(11.dp))
                Text(" ${heartRate.toInt()}", color = Red, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private enum class Field { Reps, Weight }

@Composable
private fun ExerciseFocusPage(
    unit: ExerciseUnit,
    accent: Color,
    isLater: Boolean,
    active: Boolean,
    demoTimedRunning: Boolean,
    onLog: (Int?, Double?, Int?) -> Unit,
    onSkip: () -> Unit,
    onSkipExercise: () -> Unit,
    onLater: (() -> Unit)?,
    onUndo: () -> Unit,
    onMinimise: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val next = unit.next
    val set = next?.set
    var reps by remember(set?.id) { mutableFloatStateOf((set?.reps ?: 0).toFloat()) }
    var weight by remember(set?.id) { mutableFloatStateOf((set?.weightValue ?: 0.0).toFloat()) }
    var focus by remember(set?.id) { mutableStateOf(if (set?.kind == SetKind.reps) Field.Reps else null) }
    var timerStartMs by remember(set?.id) {
        mutableStateOf(if (demoTimedRunning && set?.kind == SetKind.duration) System.currentTimeMillis() - 12_000 else null)
    }
    var showSkipOptions by remember { mutableStateOf(false) }
    val crown = remember { FocusRequester() }
    var crownPixels by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(active, set?.id) { if (active) runCatching { crown.requestFocus() } }

    fun stopTimer(s: WatchSet, ranOut: Boolean) {
        val start = timerStartMs ?: return
        timerStartMs = null
        val held = if (ranOut) s.durationSec else minOf(s.durationSec, ((System.currentTimeMillis() - start) / 1000).toInt())
        if (ranOut) context.play(Haptic.Stop)
        onLog(null, null, held)
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(start = 14.dp, end = 14.dp, top = 26.dp, bottom = 14.dp)
                // The crown adjusts whichever value is picked (reps or weight).
                .onRotaryScrollEvent { e ->
                    crownPixels += e.verticalScrollPixels
                    val steps = (crownPixels / 48f).toInt()
                    if (steps != 0) {
                        crownPixels -= steps * 48f
                        when (focus) {
                            Field.Reps -> reps = (reps + steps).coerceIn(0f, 100f)
                            Field.Weight -> weight = (weight + steps * 2.5f).coerceIn(0f, 500f)
                            null -> Unit
                        }
                    }
                    true
                }
                .focusRequester(crown)
                .focusable(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HeaderButton(Icons.Filled.KeyboardArrowDown, "Minimise", onMinimise)
                Text(next?.exercise?.name ?: unit.exercises[0].name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                HeaderButton(Icons.Filled.Close, "Leave workout", onDismiss)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                unit.orderedSets.forEach { item ->
                    val color = when {
                        item.set.isDone -> Green
                        item.set.skipped -> Color.White.copy(alpha = 0.5f)
                        item.set.id == set?.id -> accent
                        else -> Color.Gray.copy(alpha = 0.3f)
                    }
                    Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(color))
                }
            }
            Spacer(Modifier.weight(1f))
            if (next != null && set != null) {
                if (isLater) Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Restore, null, tint = accent, modifier = Modifier.size(12.dp))
                    Text(" Saved for later", fontSize = 11.sp, color = accent)
                }
                Text(
                    if (unit.isSuperset) "Superset · round ${next.round + 1} of ${unit.rounds}"
                    else "Set ${next.round + 1} of ${unit.exercises[0].sets.size}",
                    fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f), maxLines = 1,
                )
                when (set.kind) {
                    SetKind.reps -> {
                        val showsWeight = set.band.isEmpty() && set.weightValue > 0
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ValueBox(reps.toInt().toString(), "reps", focus == Field.Reps, accent) { focus = Field.Reps; runCatching { crown.requestFocus() } }
                            if (showsWeight) ValueBox(WatchFormat.weight(weight.toDouble()), "kg", focus == Field.Weight, accent) {
                                focus = Field.Weight; runCatching { crown.requestFocus() }
                            } else if (set.band.isNotEmpty()) {
                                Text(set.band, fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.align(Alignment.CenterVertically))
                            }
                        }
                        WithSkip({ showSkipOptions = true }) {
                            SetButton("Log set", Modifier.weight(1f)) { onLog(reps.toInt(), if (showsWeight) weight.toDouble() else null, null) }
                        }
                    }
                    SetKind.duration -> {
                        val start = timerStartMs
                        if (start != null) {
                            var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
                            LaunchedEffect(start) {
                                while (true) {
                                    now = System.currentTimeMillis()
                                    if (set.durationSec - ((now - start) / 1000).toInt() <= 0) { stopTimer(set, ranOut = true); break }
                                    delay(250)
                                }
                            }
                            Text(WatchFormat.clock(set.durationSec - ((now - start) / 1000).toInt()), fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
                            SetButton("Done", Modifier.fillMaxWidth()) { stopTimer(set, ranOut = false) }
                        } else {
                            Text(set.target, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            WithSkip({ showSkipOptions = true }) {
                                SetButton("Start", Modifier.weight(1f), Icons.Filled.PlayArrow) {
                                    timerStartMs = System.currentTimeMillis(); context.play(Haptic.Start)
                                }
                            }
                        }
                    }
                    SetKind.distance -> {
                        Text(set.target, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        WithSkip({ showSkipOptions = true }) { SetButton("Log set", Modifier.weight(1f)) { onLog(null, null, null) } }
                    }
                }
            } else {
                Icon(if (unit.isAllSkipped) Icons.Filled.FastForward else Icons.Filled.CheckCircle, null,
                    tint = if (unit.isAllSkipped) Color.White.copy(alpha = 0.6f) else Green, modifier = Modifier.size(32.dp))
                Text(
                    if (unit.isSuperset) (if (unit.isAllSkipped) "Superset skipped" else "Superset complete")
                    else (if (unit.isAllSkipped) "Exercise skipped" else "Exercise complete"),
                    fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f),
                )
            }
            Spacer(Modifier.weight(1f))
            if (unit.handledCount > 0 && timerStartMs == null) {
                Text("Undo last set", fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.clip(CircleShape).clickable(onClick = onUndo).padding(horizontal = 8.dp, vertical = 2.dp))
            }
        }
        // Skip: busy bench → do it later (nothing skipped), or skip the set or the whole exercise.
        ChoiceDialog(showSkipOptions, "Skip", null, buildList {
            onLater?.let { add(Choice("Do it later", action = it)) }
            add(Choice("Skip set", action = onSkip))
            if (unit.orderedSets.count { !it.set.isHandled } > 1) {
                add(Choice(if (unit.isSuperset) "Skip superset" else "Skip exercise", action = onSkipExercise))
            }
        }, onDismiss = { showSkipOptions = false })
    }
}

@Composable
private fun HeaderButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(28.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.15f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
    }
}

/** A tappable value; tapped, the crown adjusts it. */
@Composable
private fun RowScope.ValueBox(text: String, unit: String, focused: Boolean, accent: Color, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
            .border(if (focused) 2.dp else 1.dp, if (focused) accent else Color.White.copy(alpha = 0.15f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(unit, fontSize = 10.sp, color = Color.White.copy(alpha = 0.6f))
    }
}

/** The set's main button with a skip (forward) beside it. */
@Composable
private fun WithSkip(onSkip: () -> Unit, main: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        main()
        Box(Modifier.width(44.dp).height(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable(onClick = onSkip),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.FastForward, "Skip", modifier = Modifier.size(16.dp))
        }
    }
}

/** The set's buttons (Log set, Start, Done): a shorter pill than the system's. */
@Composable
private fun SetButton(title: String, modifier: Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    Row(modifier.height(36.dp).clip(CircleShape).background(Color.White).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(icon, null, tint = Color.Black, modifier = Modifier.size(16.dp))
        Text(title, color = Color.Black, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun RestOverlay(endsAtMs: Long, totalSec: Int, accent: Color, onAdd: () -> Unit, onSkip: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(endsAtMs) { while (true) { now = System.currentTimeMillis(); delay(50) } }
    val remaining = maxOf(0L, endsAtMs - now) / 1000.0
    BackHandler(onBack = onSkip)
    Box(Modifier.fillMaxSize().background(WatchStore.theme.background).clickable(enabled = true, onClick = {})) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().padding(4.dp)) {
                    val stroke = 8.dp.toPx()
                    val d = minOf(size.width, size.height) - stroke
                    val topLeft = androidx.compose.ui.geometry.Offset((size.width - d) / 2, (size.height - d) / 2)
                    val arc = androidx.compose.ui.geometry.Size(d, d)
                    drawArc(Color.Gray.copy(alpha = 0.25f), 0f, 360f, false, topLeft, arc, style = Stroke(stroke))
                    val fraction = if (totalSec > 0) minOf(1.0, remaining / totalSec).toFloat() else 0f
                    drawArc(accent, -90f, 360f * fraction, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("REST", fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f))
                    Text(WatchFormat.clock(ceil(remaining).toInt()), fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Favorite, null, tint = Red, modifier = Modifier.size(11.dp))
                        Text(" " + if (WorkoutManager.heartRate > 0) "${WorkoutManager.heartRate.toInt()}" else "--",
                            color = Red, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallButton("30s", Icons.Filled.Add, accent.copy(alpha = 0.3f), Modifier.weight(1f), onAdd)
                SmallButton("Skip", null, Color.White.copy(alpha = 0.18f), Modifier.weight(1f), onSkip)
            }
        }
    }
}

@Composable
private fun SmallButton(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, fill: Color, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.height(34.dp).clip(CircleShape).background(fill).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(icon, null, modifier = Modifier.size(14.dp))
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun FinishPage(isComplete: Boolean, remaining: Int, skipped: Int, onFinish: () -> Unit, onDiscard: () -> Unit) {
    var confirmDiscard by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
            Icon(if (isComplete) Icons.Filled.Flag else Icons.Filled.Checklist, null,
                tint = if (isComplete) Green else Color.White.copy(alpha = 0.6f), modifier = Modifier.size(26.dp))
            if (isComplete) {
                Text("Finish workout", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                if (skipped > 0) Text(WatchFormat.count(skipped, "set") + " skipped", fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f))
            } else {
                Text("$remaining sets to go", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("Log or skip every set to finish", fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f), textAlign = TextAlign.Center)
            }
            Box(Modifier.fillMaxWidth().height(40.dp).clip(CircleShape)
                .background(if (isComplete) Green else Green.copy(alpha = 0.3f))
                .clickable(enabled = isComplete, onClick = onFinish), contentAlignment = Alignment.Center) {
                Text("Finish", color = if (isComplete) Color.Black else Color.Black.copy(alpha = 0.5f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Text("Discard workout", fontSize = 12.sp, color = Red,
                modifier = Modifier.clip(CircleShape).clickable { confirmDiscard = true }.padding(6.dp))
        }
        ChoiceDialog(confirmDiscard, "Discard this workout?", "Nothing is saved.",
            listOf(Choice("Discard", destructive = true, action = onDiscard)), onDismiss = { confirmDiscard = false })
    }
}


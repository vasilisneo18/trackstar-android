package com.vasilisneo.trackstar.ui.screens.main.workout

// Full-screen active-session flow, closely mirroring iOS's ActiveSessionView.swift: single-UNIT
// focus (one exercise, or one superset pair, worked at a time — not a flat list), a segmented
// per-unit progress bar, "Up next" / "Completed" sections, an inline rest row, and a
// bottom CTA that logs the current set (or, for a superset, the current round via
// LogCompoundSetSheet). Presented as a full-screen overlay from MainAppScreen, mirroring iOS's
// fullScreenCover.

import com.vasilisneo.trackstar.ui.components.LoadingLabel
import com.vasilisneo.trackstar.ui.i18n.tr
import androidx.compose.runtime.key
import com.vasilisneo.trackstar.ui.i18n.trf
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.vasilisneo.trackstar.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.vasilisneo.trackstar.data.api.ExerciseData
import com.vasilisneo.trackstar.data.api.ExerciseSet
import com.vasilisneo.trackstar.data.workout.ExerciseDisplayUnit
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.theme.TrackstarBackground
import com.vasilisneo.trackstar.ui.theme.trackstarBackground

private val CompletedGreen = Color(0xFF34C759)

@Composable
fun ActiveSessionScreen(
    viewModel: ActiveSessionViewModel,
    onMinimize: () -> Unit,
    onDiscard: () -> Unit,
    onFinish: () -> Unit,
) {
    var loggingSet by remember { mutableStateOf<Pair<ExerciseData, ExerciseSet>?>(null) }
    var loggingRound by remember { mutableStateOf<Triple<ExerciseData, ExerciseData, Int>?>(null) }
    var showExitDialog by remember { mutableStateOf(false) }
    // Back minimizes, like the chevron — the workout keeps running in the mini-bar.
    androidx.activity.compose.BackHandler(onBack = onMinimize)
    var addingExercise by remember { mutableStateOf(false) }
    // A logged (or skipped) set being corrected.
    var editingSet by remember { mutableStateOf<ExerciseSet?>(null) }
    // An exercise being corrected (a wrong weight, a set more or less) — logged sets stay.
    var editingExercise by remember { mutableStateOf<ExerciseData?>(null) }
    // Completed exercises opened to show (and edit) their sets.
    var expandedCompleted by remember { mutableStateOf<Set<String>>(emptySet()) }

    Box(modifier = Modifier.fillMaxSize().trackstarBackground()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Header(
                elapsedSeconds = viewModel.elapsedSeconds,
                onMinimize = onMinimize,
                onCancel = { showExitDialog = true },
            )

            when {
                viewModel.isLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = TrackstarAccent)
                }
                viewModel.loadError -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Couldn't load this session.", color = Color.White.copy(alpha = 0.6f))
                }
                else -> {
                    ProgressSection(viewModel = viewModel)

                    LazyColumn(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        when (val current = viewModel.currentUnit) {
                            is ExerciseDisplayUnit.Single -> item {
                                CurrentExerciseSection(
                                    exercise = current.exercise,
                                    loggedSetIds = viewModel.loggedSets.keys + viewModel.skippedSetIds,
                                    skippedSetIds = viewModel.skippedSetIds,
                                    onSkipExercise = { viewModel.skip(current.exercise.sets.orEmpty()) },
                                    onLater = if (viewModel.upNextUnits.isNotEmpty() && !viewModel.isLater(current)) ({ viewModel.doLater(current) }) else null,
                                    onEditExercise = { editingExercise = current.exercise },
                                    currentSetId = viewModel.currentSet?.id,
                                    isResting = viewModel.isResting,
                                    restAfterSetId = viewModel.currentRestSetId,
                                    restRow = { standalone -> RestRow(viewModel, standalone) },
                                    loggedSets = viewModel.loggedSets,
                                    onSetClick = { set ->
                                        when {
                                            // A logged set opens to be corrected.
                                            viewModel.isHandled(set.id) -> editingSet = set
                                            // Timed sets (duration) go through the duration helper
                                            // card, not the numeric LogSetSheet.
                                            set.frequencyValue?.duration != null -> viewModel.openDurationHelper(set)
                                            else -> loggingSet = current.exercise to set
                                        }
                                    }
                                )
                            }
                            is ExerciseDisplayUnit.Pair -> item {
                                CurrentCompoundSection(
                                    a = current.a, b = current.b,
                                    loggedSetIds = viewModel.loggedSets.keys + viewModel.skippedSetIds,
                                    onSkipExercise = { viewModel.skip(current.a.sets.orEmpty() + current.b.sets.orEmpty()) },
                                    onLater = if (viewModel.upNextUnits.isNotEmpty() && !viewModel.isLater(current)) ({ viewModel.doLater(current) }) else null,
                                    currentRound = viewModel.currentCompoundRoundIndex(current.a, current.b),
                                    isResting = viewModel.isResting,
                                    restAfterSetId = viewModel.currentRestSetId,
                                    restRow = { standalone -> RestRow(viewModel, standalone) },
                                    onRoundClick = { round -> loggingRound = Triple(current.a, current.b, round) },
                                )
                            }
                            null -> Unit
                        }
                        val upNext = viewModel.upNextUnits
                        if (upNext.isNotEmpty()) {
                            item { SectionLabel("Up next") }
                            items(upNext, key = { it.id }) { unit ->
                                val (done, total) = viewModel.unitProgress(unit)
                                // Long-press an exercise coming up to do it now, or correct it before getting there.
                                val doNow = com.vasilisneo.trackstar.ui.components.ContextMenuAction(tr("Do it now"), Icons.Filled.Schedule) { viewModel.doNow(unit) }
                                com.vasilisneo.trackstar.ui.components.IosContextMenu(
                                    actions = if (unit is ExerciseDisplayUnit.Single) listOf(doNow, com.vasilisneo.trackstar.ui.components.ContextMenuAction(tr("Edit exercise"), Icons.Filled.Edit) {
                                        editingExercise = unit.exercise
                                    }) else listOf(doNow),
                                ) {
                                    UpNextRow(unit = unit, done = done, total = total,
                                        onDoNow = if (viewModel.isLater(unit)) ({ viewModel.doNow(unit) }) else null)
                                }
                            }
                        }
                        val completed = viewModel.completedUnits
                        if (completed.isNotEmpty()) {
                            item { SectionLabel("Completed") }
                            items(completed, key = { it.id }) { unit ->
                                val sets = when (unit) {
                                    is ExerciseDisplayUnit.Single -> unit.exercise.sets.orEmpty()
                                    is ExerciseDisplayUnit.Pair -> unit.a.sets.orEmpty() + unit.b.sets.orEmpty()
                                }
                                val expanded = unit.id in expandedCompleted
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    // Tap to open its sets — a logged set can still be corrected from there.
                                    CompletedRow(unit = unit, skipped = viewModel.isAllSkipped(sets), expanded = expanded, onClick = {
                                        expandedCompleted = if (expanded) expandedCompleted - unit.id else expandedCompleted + unit.id
                                    })
                                    androidx.compose.animation.AnimatedVisibility(visible = expanded) {
                                        CompletedSets(unit = unit, viewModel = viewModel, onSetClick = { editingSet = it })
                                    }
                                }
                            }
                        }
                        // An exercise that isn't in the plan — logged here and added to the plan too.
                        item(key = "addExercise") { AddExerciseRowButton(onClick = { addingExercise = true }) }
                    }

                    BottomArea(viewModel = viewModel, onLogCurrentSet = {
                        when (val current = viewModel.currentUnit) {
                            is ExerciseDisplayUnit.Single -> {
                                val set = viewModel.currentSet
                                if (set != null) {
                                    if (set.frequencyValue?.duration != null) viewModel.openDurationHelper(set)
                                    else loggingSet = current.exercise to set
                                }
                            }
                            is ExerciseDisplayUnit.Pair -> {
                                val round = viewModel.currentCompoundRoundIndex(current.a, current.b)
                                if (round != null) loggingRound = Triple(current.a, current.b, round)
                            }
                            null -> Unit
                        }
                    }, onFinish = { viewModel.finish(onSaved = onFinish) })
                }
            }
        }
    }

    val pending = loggingSet
    if (pending != null) {
        val (exercise, set) = pending
        LogSetSheet(
            exerciseName = exercise.name ?: "Exercise",
            set = set,
            onLog = { reps, weight, durationText, distanceText, note ->
                viewModel.completeSet(set, reps, weight, durationText, distanceText)
                viewModel.setNote(set, note)
                loggingSet = null
            },
            onDismiss = { loggingSet = null },
        )
    }

    val editing = editingSet
    if (editing != null) {
        LogSetSheet(
            exerciseName = "",
            set = editing,
            initial = viewModel.loggedSets[editing.id],
            initialNote = editing.id?.let { viewModel.setNotes[it] }.orEmpty(),
            onLog = { reps, weight, durationText, distanceText, note ->
                viewModel.updateLoggedSet(editing, reps, weight, durationText, distanceText)
                viewModel.setNote(editing, note)
                editingSet = null
            },
            onDismiss = { editingSet = null },
        )
    }

    val pendingRound = loggingRound
    if (pendingRound != null) {
        val (exerciseA, exerciseB, round) = pendingRound
        val setA = exerciseA.sets.orEmpty().getOrNull(round)
        val setB = exerciseB.sets.orEmpty().getOrNull(round)
        if (setA != null && setB != null) {
            LogCompoundSetSheet(
                round = round + 1,
                nameA = exerciseA.name ?: "Exercise", setA = setA,
                nameB = exerciseB.name ?: "Exercise", setB = setB,
                onLog = { repsA, weightA, repsB, weightB, note ->
                    viewModel.completeCompoundRound(setA, repsA, weightA, setB, repsB, weightB)
                    viewModel.setNote(setA, note)
                    viewModel.setNote(setB, note)
                    loggingRound = null
                },
                onDismiss = { loggingRound = null },
            )
        }
    }

    // Cancel confirmation, mirroring iOS's "Leave Session?" alert — discarding loses progress,
    // so it's gated behind a destructive confirm rather than dismissing silently.
    editingExercise?.let { exercise ->
        key(exercise.id) {
            com.vasilisneo.trackstar.ui.screens.main.plan.ExerciseEditorSheet(
                existing = exercise,
                onSave = { viewModel.editExercise(it); editingExercise = null },
                onDelete = null,
                onDismiss = { editingExercise = null },
            )
        }
    }
    AddExerciseFlow(picking = addingExercise, onPickerClosed = { addingExercise = false }, onAdd = { viewModel.addExercise(it) })

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            containerColor = Color(0xFF1A1A26),
            title = { Text("Leave Session?", color = Color.White) },
            text = { Text("Your progress will be lost if you discard.", color = Color.White.copy(alpha = 0.7f)) },
            confirmButton = {
                TextButton(onClick = { showExitDialog = false; onDiscard() }) {
                    Text("Discard Session", color = Color(0xFFFF453A))
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitDialog = false }) {
                    Text("Keep Running", color = Color.White)
                }
            },
        )
    }
}

@Composable
private fun Header(elapsedSeconds: Int, onMinimize: () -> Unit, onCancel: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        GlassCircleButton(icon = Icons.Filled.KeyboardArrowDown, contentDescription = "Minimize", onClick = onMinimize)
        Spacer(modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(modifier = Modifier.size(7.dp).background(CompletedGreen, CircleShape))
                Text("RECORDING", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, color = Color.White.copy(alpha = 0.6f))
            }
            Text(
                formatElapsed(elapsedSeconds),
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = Color.White,
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        GlassCircleButton(icon = Icons.Filled.Close, contentDescription = "Discard", onClick = onCancel)
    }
}

@Composable
private fun GlassCircleButton(icon: androidx.compose.ui.graphics.vector.ImageVector, contentDescription: String, onClick: () -> Unit) {
    // 44dp circle + 18dp glyph to match iOS's .glassCircle() (44pt frame, 16pt bold icon).
    Box(
        modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun ProgressSection(viewModel: ActiveSessionViewModel) {
    val units = viewModel.units
    val currentIndex = viewModel.currentUnitIndex
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            units.forEach { unit ->
                val (done, total) = viewModel.unitProgress(unit)
                val progress = if (total > 0) done.toFloat() / total else 0f
                val isDone = total > 0 && done == total
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.12f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .fillMaxSize()
                            .background(if (isDone) CompletedGreen else TrackstarAccent, RoundedCornerShape(50))
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                trf("Exercise %1\$s of %2\$s", (currentIndex ?: (units.size - 1)) + 1, units.size),
                fontSize = 12.sp, color = Color.White.copy(alpha = 0.4f)
            )
            Spacer(modifier = Modifier.weight(1f))
            val logged = trf("%1\$s / %2\$s sets logged", viewModel.loggedCount, viewModel.totalSets)
            Text(
                if (viewModel.skippedSetIds.isEmpty()) logged else logged + " · " + trf("%s skipped", viewModel.skippedSetIds.size),
                fontSize = 12.sp, color = Color.White.copy(alpha = 0.4f)
            )
        }
    }
}

@Composable
private fun CurrentExerciseSection(
    exercise: ExerciseData, loggedSetIds: Set<String>, skippedSetIds: Set<String>, currentSetId: String?,
    isResting: Boolean, restAfterSetId: String?, restRow: @Composable (standalone: Boolean) -> Unit,
    loggedSets: Map<String, LoggedSet>,
    onSetClick: (ExerciseSet) -> Unit, onSkipExercise: () -> Unit, onLater: (() -> Unit)?, onEditExercise: () -> Unit,
) {
    val isDuration = exercise.sets?.firstOrNull()?.frequencyValue?.duration != null
    val sets = exercise.sets.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Resting after the previous exercise's last set: the rest row sits above this one.
        if (isResting && restAfterSetId != null && sets.none { it.id == restAfterSetId }) restRow(true)
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(horizontal = 4.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(exercise.name ?: "Exercise", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("${exercise.sets.orEmpty().size} sets planned", fontSize = 14.sp, color = Color.White.copy(alpha = 0.4f))
            }
            SkipExerciseMenu(label = "Skip exercise", onSkip = onSkipExercise, onLater = onLater, onEdit = onEditExercise)
        }

        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.06f))
        ) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text("SET", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = Color.White.copy(alpha = 0.3f), modifier = Modifier.padding(end = 24.dp))
                Text(if (isDuration) "DURATION" else "REPS", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = Color.White.copy(alpha = 0.3f), modifier = Modifier.weight(1f))
                Text("WEIGHT", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = Color.White.copy(alpha = 0.3f))
            }
            exercise.sets.orEmpty().forEachIndexed { index, set ->
                val logged = loggedSetIds.contains(set.id)
                SetRow(
                    index = index + 1,
                    set = set,
                    isLogged = logged,
                    isSkipped = skippedSetIds.contains(set.id),
                    actual = loggedSets[set.id],
                    isCurrent = !logged && set.id == currentSetId,
                    isResting = isResting,
                    onClick = { onSetClick(set) },
                )
                // Resting after this set: the rest row sits right under it.
                if (isResting && set.id == restAfterSetId) restRow(false)
            }
        }
    }
}

// Superset focus — mirrors currentCompoundSection on iOS: a "SUPERSET" label, both names
// joined with " + ", and one row per round showing both exercises' rep/weight stacked with an
// arrow divider between them (instead of one line per set like the single-exercise table).
@Composable
private fun CurrentCompoundSection(
    a: ExerciseData, b: ExerciseData, loggedSetIds: Set<String>, onSkipExercise: () -> Unit, onLater: (() -> Unit)?, currentRound: Int?,
    isResting: Boolean, restAfterSetId: String?, restRow: @Composable (standalone: Boolean) -> Unit, onRoundClick: (Int) -> Unit,
) {
    val rounds = maxOf(a.sets.orEmpty().size, b.sets.orEmpty().size)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (isResting && restAfterSetId != null && (a.sets.orEmpty() + b.sets.orEmpty()).none { it.id == restAfterSetId }) restRow(true)
        Column(modifier = Modifier.padding(horizontal = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Link, contentDescription = null, tint = Color(0xFF64D2FF), modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.padding(start = 5.dp))
                Text("SUPERSET", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = Color(0xFF64D2FF))
            }
            Row(verticalAlignment = Alignment.Top) {
                Text("${a.name ?: "Exercise"} + ${b.name ?: "Exercise"}", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                SkipExerciseMenu(label = "Skip superset", onSkip = onSkipExercise, onLater = onLater)
            }
            Text("$rounds rounds planned", fontSize = 14.sp, color = Color.White.copy(alpha = 0.4f))
        }

        Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.06f))) {
            for (round in 0 until rounds) {
                if (round > 0) Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.06f)))
                val roundLogged = a.sets.orEmpty().getOrNull(round)?.id?.let { loggedSetIds.contains(it) } == true &&
                    b.sets.orEmpty().getOrNull(round)?.id?.let { loggedSetIds.contains(it) } == true
                CompoundRoundRow(
                    round = round + 1,
                    nameA = a.name ?: "Exercise", setA = a.sets.orEmpty().getOrNull(round),
                    nameB = b.name ?: "Exercise", setB = b.sets.orEmpty().getOrNull(round),
                    isLogged = roundLogged,
                    isCurrent = !roundLogged && currentRound == round,
                    isResting = isResting,
                    onClick = { onRoundClick(round) },
                )
                val roundIds = listOfNotNull(a.sets.orEmpty().getOrNull(round)?.id, b.sets.orEmpty().getOrNull(round)?.id)
                if (isResting && restAfterSetId in roundIds) restRow(false)
            }
        }
    }
}

@Composable
private fun CompoundRoundRow(round: Int, nameA: String, setA: ExerciseSet?, nameB: String, setB: ExerciseSet?, isLogged: Boolean, isCurrent: Boolean, isResting: Boolean, onClick: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth()) {
        // Nothing is highlighted while resting — the next round waits until the rest is over.
        if (isCurrent && !isResting) ActiveSetHighlight(flashing = true)
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth().clickable(enabled = !isLogged && !isResting, onClick = onClick).padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            Box(
                modifier = Modifier.size(28.dp).clip(CircleShape).background(
                    when {
                        isLogged -> CompletedGreen
                        isCurrent && !isResting -> TrackstarAccent
                        else -> Color.White.copy(alpha = 0.1f)
                    }
                ),
                contentAlignment = Alignment.Center
            ) {
                if (isLogged) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                else Text("$round", fontSize = 13.sp, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium, color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.45f))
            }
            Spacer(modifier = Modifier.padding(start = 12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CompoundLine(name = nameA, set = setA, isLogged = isLogged)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.weight(1f).height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = Color.White.copy(alpha = 0.25f), modifier = Modifier.size(11.dp))
                    Box(modifier = Modifier.weight(1f).height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                }
                CompoundLine(name = nameB, set = setB, isLogged = isLogged)
            }
        }
    }
}

@Composable
private fun CompoundLine(name: String, set: ExerciseSet?, isLogged: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF64D2FF).copy(alpha = if (isLogged) 0.35f else 0.85f),
            maxLines = 1, modifier = Modifier.width(80.dp)
        )
        if (set != null) {
            Text(set.repsOrDurationText(), fontSize = 15.sp, color = Color.White.copy(alpha = if (isLogged) 0.3f else 1f), modifier = Modifier.weight(1f))
            Text(set.weightText(), fontSize = 15.sp, color = Color.White.copy(alpha = if (isLogged) 0.3f else 1f))
        }
    }
}

// Accent highlight behind the active set — ports iOS's setRow background: while the rest timer is
// running it's a steady tint (0.12); once rest is over it flashes (accent opacity eased between
// 0.04 and 0.18, ~0.9s, forever) to nudge the next set. Place inside a Box; fills the parent inset.
@Composable
private fun BoxScope.ActiveSetHighlight(flashing: Boolean) {
    val alpha = if (flashing) {
        val transition = rememberInfiniteTransition(label = "activeSetFlash")
        val animated by transition.animateFloat(
            initialValue = 0.04f,
            targetValue = 0.18f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "activeSetFlashAlpha",
        )
        animated
    } else {
        0.12f
    }
    Box(
        modifier = Modifier
            .matchParentSize()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(TrackstarAccent.copy(alpha = alpha))
    )
}

@Composable
private fun SetRow(index: Int, set: ExerciseSet, isLogged: Boolean, isSkipped: Boolean = false, actual: LoggedSet? = null, isCurrent: Boolean, isResting: Boolean, onClick: () -> Unit) {
    // A logged set shows what was logged, not what was planned.
    val shown = if (actual != null) set.copy(frequencyValue = actual.frequencyValue, resistanceValue = actual.resistanceValue) else set
    Box(modifier = Modifier.fillMaxWidth()) {
        // The active set flashes; nothing is highlighted while resting (the next set waits for the rest).
        val highlighted = isCurrent && !isResting
        if (highlighted) ActiveSetHighlight(flashing = true)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                // A logged or skipped set can be corrected any time; the next set waits for the rest.
                .clickable(enabled = isLogged || !isResting, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 18.dp)
        ) {
            Box(
                modifier = Modifier.size(28.dp).clip(CircleShape).background(
                    when {
                        isSkipped -> Color.White.copy(alpha = 0.08f)
                        isLogged -> CompletedGreen
                        highlighted -> TrackstarAccent
                        else -> Color.White.copy(alpha = 0.1f)
                    }
                ),
                contentAlignment = Alignment.Center
            ) {
                if (isSkipped) {
                    Icon(Icons.Filled.FastForward, contentDescription = null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.size(12.dp))
                } else if (isLogged) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                } else {
                    Text(
                        "$index",
                        fontSize = 13.sp,
                        fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
                        color = if (highlighted) Color.White else Color.White.copy(alpha = 0.45f),
                    )
                }
            }
            Spacer(modifier = Modifier.padding(start = 12.dp))
            if (isSkipped) {
                Text("Skipped", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.3f), modifier = Modifier.weight(1f))
            } else {
                Text(
                    shown.repsOrDurationText(),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color.White.copy(alpha = if (isLogged) 0.3f else 1f),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    shown.weightText(),
                    fontSize = 17.sp,
                    color = Color.White.copy(alpha = if (isLogged) 0.3f else 1f)
                )
            }
            if (isLogged) {
                Icon(Icons.Filled.Edit, contentDescription = tr("Edit"), tint = Color.White.copy(alpha = 0.25f), modifier = Modifier.size(15.dp).padding(start = 4.dp))
            } else {
                Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Color.White.copy(alpha = if (highlighted) 0.6f else 0.35f), modifier = Modifier.size(16.dp).padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 4.dp))
}

@Composable
private fun UpNextRow(unit: ExerciseDisplayUnit, done: Int, total: Int, onDoNow: (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Box(modifier = Modifier.size(34.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.07f)), contentAlignment = Alignment.Center) {
            Text("$done/$total", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.4f))
        }
        Spacer(modifier = Modifier.padding(start = 12.dp))
        Column {
            Text(unitName(unit), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.65f))
            Text(unitSummary(unit), fontSize = 12.sp, color = Color.White.copy(alpha = 0.3f))
        }
        // Put off for later: back to it whenever it's free.
        if (onDoNow != null) {
            Spacer(modifier = Modifier.weight(1f))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.15f))
                    .clickable(onClick = onDoNow).padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Icon(Icons.Filled.Schedule, contentDescription = null, tint = TrackstarAccent, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.padding(start = 5.dp))
                Text(tr("Do now"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TrackstarAccent)
            }
        }
    }
}

@Composable
private fun CompletedRow(unit: ExerciseDisplayUnit, skipped: Boolean = false, expanded: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp)) {
        Box(modifier = Modifier.size(34.dp).clip(CircleShape).background(if (skipped) Color.White.copy(alpha = 0.08f) else CompletedGreen.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            if (skipped) Icon(Icons.Filled.FastForward, contentDescription = null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.size(14.dp))
            else Icon(Icons.Filled.Check, contentDescription = null, tint = CompletedGreen, modifier = Modifier.size(14.dp))
        }
        Spacer(modifier = Modifier.padding(start = 12.dp))
        Column {
            Text(unitName(unit), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.35f))
            Text(if (skipped) tr("Skipped") else unitSummary(unit), fontSize = 12.sp, color = Color.White.copy(alpha = 0.2f))
        }
        Spacer(modifier = Modifier.weight(1f))
        Icon(
            if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null,
            tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(18.dp),
        )
    }
}

/** A completed exercise's sets, opened from the Completed list; tapping one corrects it. */
@Composable
private fun CompletedSets(unit: ExerciseDisplayUnit, viewModel: ActiveSessionViewModel, onSetClick: (ExerciseSet) -> Unit) {
    val groups: List<Pair<String?, List<ExerciseSet>>> = when (unit) {
        is ExerciseDisplayUnit.Single -> listOf(null to unit.exercise.sets.orEmpty())
        is ExerciseDisplayUnit.Pair -> listOf(unit.a.name to unit.a.sets.orEmpty(), unit.b.name to unit.b.sets.orEmpty())
    }
    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.06f))) {
        groups.forEach { (name, sets) ->
            if (name != null) {
                Text(name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF64D2FF).copy(alpha = 0.85f),
                    modifier = Modifier.padding(start = 20.dp, top = 12.dp))
            }
            sets.forEachIndexed { index, set ->
                SetRow(
                    index = index + 1, set = set,
                    isLogged = viewModel.isHandled(set.id),
                    isSkipped = viewModel.skippedSetIds.contains(set.id),
                    actual = viewModel.loggedSets[set.id],
                    isCurrent = false, isResting = viewModel.isResting,
                    onClick = { onSetClick(set) },
                )
            }
        }
    }
}

private fun unitName(unit: ExerciseDisplayUnit): String = when (unit) {
    is ExerciseDisplayUnit.Single -> unit.exercise.name ?: "Exercise"
    is ExerciseDisplayUnit.Pair -> "${unit.a.name ?: "Exercise"} + ${unit.b.name ?: "Exercise"}"
}

private fun unitSummary(unit: ExerciseDisplayUnit): String = when (unit) {
    is ExerciseDisplayUnit.Single -> exerciseSummary(unit.exercise)
    is ExerciseDisplayUnit.Pair -> "${unit.a.sets.orEmpty().size} rounds · Superset"
}

private fun exerciseSummary(exercise: ExerciseData): String {
    val first = exercise.sets.orEmpty().firstOrNull() ?: return "${exercise.sets.orEmpty().size} sets"
    val r = first.repsOrDurationText()
    val w = first.weightText()
    return if (w != "—" && w.isNotBlank()) "${exercise.sets.orEmpty().size} × $r · $w" else "${exercise.sets.orEmpty().size} × $r"
}

@Composable
private fun BottomArea(viewModel: ActiveSessionViewModel, onLogCurrentSet: () -> Unit, onFinish: () -> Unit) {
    when {
        viewModel.durationSet != null -> DurationHelperCard(viewModel = viewModel)
        viewModel.isResting -> Unit   // the rest row in the list has Skip / +1 min; nothing to log yet
        viewModel.isSessionComplete -> FinishButton(isSaving = viewModel.isSaving, onFinish = onFinish)
        else -> BottomCTA(viewModel = viewModel, onLogCurrentSet = onLogCurrentSet)
    }
}

// Duration timed-set takeover card, mirroring iOS's durationHelperCard four phases:
// Ready (target + delay picker + Start) → Get-ready countdown → Running (elapsed + Stop & Log)
// → Time's up (Log Set).
@Composable
private fun DurationHelperCard(viewModel: ActiveSessionViewModel) {
    val set = viewModel.durationSet ?: return
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 15.dp)
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(30.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 32.dp)
    ) {
        when {
            viewModel.durationDone -> {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = CompletedGreen, modifier = Modifier.size(44.dp))
                Text("Time's up!", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(
                    formatElapsed(viewModel.durationElapsedSeconds),
                    fontSize = 36.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                    color = Color.White.copy(alpha = 0.7f)
                )
                DurationPillButton("Log Set", CompletedGreen.copy(alpha = 0.85f)) { viewModel.logDuration() }
            }
            viewModel.durationCountdown != null -> {
                Text("Get ready…", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.5f))
                Text(
                    "${viewModel.durationCountdown}",
                    fontSize = 64.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                    color = Color(0xFFFF9F0A)
                )
                CancelText { viewModel.cancelDurationHelper() }
            }
            viewModel.durationRunning -> {
                val target = parseDurationSeconds(set.frequencyValue?.duration ?: "")
                Text(if (target > 0) "Time left" else "RUNNING", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = Color.White.copy(alpha = 0.45f))
                Text(
                    formatElapsed(if (target > 0) viewModel.durationSecondsLeft else viewModel.durationElapsedSeconds),
                    fontSize = 52.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = Color.White
                )
                DurationPillButton("Stop & Log", Color(0xFFFF453A).copy(alpha = 0.85f)) { viewModel.stopDurationAndLog() }
            }
            else -> {
                Text("DURATION", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = Color.White.copy(alpha = 0.45f))
                Text(
                    set.repsOrDurationText(),
                    fontSize = 52.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = Color.White
                )
                // Start-delay picker (3 / 5 / 10 s)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.07f)).padding(3.dp)
                ) {
                    listOf(3, 5, 10).forEach { seconds ->
                        val selected = viewModel.startDelay == seconds
                        Text(
                            "${seconds}s",
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.4f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                                .clickable { viewModel.chooseStartDelay(seconds) }
                                .padding(horizontal = 20.dp, vertical = 8.dp)
                        )
                    }
                }
                DurationPillButton(trf("Start in %ss", viewModel.startDelay), TrackstarAccent) { viewModel.beginDurationCountdown() }
                CancelText { viewModel.cancelDurationHelper() }
            }
        }
    }
}

@Composable
private fun DurationPillButton(label: String, color: Color, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(color)
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp)
    ) {
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

@Composable
private fun CancelText(onClick: () -> Unit) {
    Text(
        "Cancel",
        fontSize = 15.sp, color = Color.White.copy(alpha = 0.45f),
        modifier = Modifier.clickable(onClick = onClick).padding(4.dp)
    )
}

@Composable
private fun BottomCTA(viewModel: ActiveSessionViewModel, onLogCurrentSet: () -> Unit) {
    val currentUnit = viewModel.currentUnit
    val set = viewModel.currentSet
    val isDuration = set?.frequencyValue?.duration != null
    val label = when (currentUnit) {
        is ExerciseDisplayUnit.Single -> {
            if (set != null) {
                val r = set.repsOrDurationText()
                val w = set.weightText()
                if (w == "—" || w.isBlank()) trf("Log set · %s", r) else trf("Log set · %1\$s × %2\$s", w, r)
            } else "Log set"
        }
        is ExerciseDisplayUnit.Pair -> {
            val round = viewModel.currentCompoundRoundIndex(currentUnit.a, currentUnit.b)
            if (round != null) trf("Log Round %s", round + 1) else "Log set"
        }
        null -> "Log set"
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        // The timer only means something for a timed set — no disabled button otherwise.
        if (isDuration && set != null) {
            Box(
                modifier = Modifier
                    .size(width = 48.dp, height = 54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { viewModel.openDurationHelper(set) },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Timer, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.1f))
                .clickable(onClick = viewModel::skipCurrent),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.FastForward, contentDescription = tr("Skip set"), tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(20.dp))
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1f)
                .height(54.dp)
                .clip(RoundedCornerShape(50))
                .background(TrackstarAccent)
                .clickable(onClick = onLogCurrentSet)
        ) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.padding(start = 6.dp))
            Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
    }
}

@Composable
private fun FinishButton(isSaving: Boolean, onFinish: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .height(54.dp)
            .clip(RoundedCornerShape(50))
            .background(CompletedGreen.copy(alpha = 0.85f))
            .clickable(enabled = !isSaving, onClick = onFinish)
    ) {
        if (isSaving) {
            LoadingLabel("Saving…", Color.White, 16.sp)
        } else {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.padding(start = 8.dp))
            Text("Finish Session", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
    }
}

/** The rest countdown, in the list where the rest happens: under the set just logged, or above the
 *  next exercise (`standalone`) — with +1 min and Skip, and a bar that empties as the rest runs. */
@Composable
private fun RestRow(viewModel: ActiveSessionViewModel, standalone: Boolean) {
    val progress = viewModel.restSecondsRemaining.toFloat() / maxOf(viewModel.restTotalSeconds, 1)
    val animated by androidx.compose.animation.core.animateFloatAsState(progress, tween(1000, easing = androidx.compose.animation.core.LinearEasing), label = "rest")
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (standalone) Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.06f))
                else Modifier.padding(horizontal = 8.dp).clip(RoundedCornerShape(12.dp)).background(TrackstarAccent.copy(alpha = 0.1f))
            )
            .padding(horizontal = if (standalone) 16.dp else 8.dp, vertical = 18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Filled.Timer, contentDescription = null, tint = TrackstarAccent, modifier = Modifier.size(18.dp))
            Text("Rest", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.7f))
            Text(formatElapsed(viewModel.restSecondsRemaining), fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = Color.White)
            Spacer(Modifier.weight(1f))
            Text(
                "+1 min", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.15f))
                    .clickable(onClick = viewModel::addMinuteToRest).padding(horizontal = 16.dp, vertical = 11.dp)
            )
            Text(
                "Skip", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.25f))
                    .clickable(onClick = viewModel::skipRest).padding(horizontal = 16.dp, vertical = 11.dp)
            )
        }
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.1f))) {
            Box(Modifier.fillMaxWidth(animated.coerceIn(0f, 1f)).fillMaxSize().background(TrackstarAccent, RoundedCornerShape(50)))
        }
    }
}

private fun formatElapsed(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}


/** "⋯" on the current exercise: skip all of its sets that aren't logged yet. */
@Composable
private fun SkipExerciseMenu(label: String, onSkip: () -> Unit, onLater: (() -> Unit)? = null, onEdit: (() -> Unit)? = null) {
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Box {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.1f))
                .clickable { open = true },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.MoreHoriz, contentDescription = tr(label), tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
        }
        com.vasilisneo.trackstar.ui.screens.main.community.TrackstarMenu(expanded = open, onDismissRequest = { open = false }) {
            if (onEdit != null) com.vasilisneo.trackstar.ui.screens.main.community.MenuItem("Edit exercise", Icons.Filled.Edit) { open = false; onEdit() }
            // Busy bench: nothing skipped, it comes back once the rest are done.
            if (onLater != null) com.vasilisneo.trackstar.ui.screens.main.community.MenuItem("Do it later", Icons.Filled.Schedule) { open = false; onLater() }
            com.vasilisneo.trackstar.ui.screens.main.community.MenuItem(label, Icons.Filled.SkipNext) { open = false; onSkip() }
        }
    }
}

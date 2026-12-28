package com.vasilisneo.trackstar.ui.screens.main.workout

import com.vasilisneo.trackstar.ui.screens.main.chat.NoteSharing
import com.vasilisneo.trackstar.ui.i18n.trf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vasilisneo.trackstar.data.api.ActualPerformance
import com.vasilisneo.trackstar.data.api.ExerciseData
import com.vasilisneo.trackstar.data.api.ExerciseSet
import com.vasilisneo.trackstar.data.api.ExerciseSummary
import com.vasilisneo.trackstar.data.api.FrequencyValue
import com.vasilisneo.trackstar.data.api.ResistanceValue
import com.vasilisneo.trackstar.data.api.SetResult
import com.vasilisneo.trackstar.data.api.WorkoutSessionData
import com.vasilisneo.trackstar.data.api.WorkoutSessionRequest
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.workout.ExerciseDisplayUnit
import com.vasilisneo.trackstar.data.workout.PlanRepository
import com.vasilisneo.trackstar.data.workout.SessionRepository
import com.vasilisneo.trackstar.data.workout.groupedForDisplay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

// A logged result for one set — mirrors iOS's ActualPerformance, plus a completion flag so the
// UI can distinguish "logged with zero reps" from "not logged yet".
data class LoggedSet(
    val frequencyValue: FrequencyValue,
    val resistanceValue: ResistanceValue,
)

// Drives the full-screen active-session flow: loads the planned session's exercises, tracks
// per-set logged performance plus a foreground-only rest countdown (kotlinx.coroutines delay —
// no background robustness this pass, matching the plan's scope cut), and POSTs the finished
// session on Finish.
//
// A plain state holder (not a ViewModel) so it can be hoisted to MainAppScreen and *survive
// being minimized* — the session must keep running (timer, rest countdown) while the full-screen
// UI is dismissed to the mini-bar, exactly like iOS's ActiveSessionViewModel outliving its
// fullScreenCover. The repos use the NetworkClient singleton, so no Application/Context is needed.
// The owner must call dispose() when the session ends or is discarded to cancel the scope.
class ActiveSessionViewModel(
    private val date: LocalDate,
    private val sessionId: String,
    /** Debug harness only (see ActivityDemo): these exercises instead of loading the plan. */
    demoExercises: List<ExerciseData>? = null,
    /** A workout the app was closed in the middle of, brought back (see WorkoutDraft). */
    draft: WorkoutDraft? = null,
    /** A finished workout picked back up (Continue workout on its report): saved over it. */
    continuing: com.vasilisneo.trackstar.data.api.WorkoutSessionResponse? = null,
    /** Started on the watch: the watch's start time (SessionLink). */
    startedAtOverrideMs: Long? = null,
) {

    /** The workout so far, saved to the phone as it changes, so it survives the app being closed:
     *  it comes back in the mini-bar with its sets, rest and notes. Per user; removed when the
     *  workout is finished or discarded. A timed set mid-way isn't kept. iOS: WorkoutDraft. */
    data class WorkoutDraft(
        val userId: String,
        val date: String,
        val sessionId: String,
        val title: String,
        val exercises: List<ExerciseData>,
        val planned: com.vasilisneo.trackstar.data.api.PlannedSessionResponse?,
        val startedAtMs: Long,
        val loggedSets: Map<String, LoggedSet>,
        val setNotes: Map<String, String>,
        val sharedNoteIds: List<String>? = null,
        val skippedSetIds: List<String>,
        val restEndsAtWallMs: Long?,
        val restTotalSeconds: Int,
        val currentRestSetId: String?,
        /** When something in the workout last changed — roughly when it was left. Missing in drafts
         *  saved before it was added; the file's date stands in (see savedDraft). */
        val lastChangeAtMs: Long? = null,
        val continuing: com.vasilisneo.trackstar.data.api.WorkoutSessionResponse? = null,
        val laterExerciseIds: List<String>? = null,
        /** The same workout going on the watch (SessionLink). */
        val watchLinkId: String? = null,
    )

    companion object {
        /** A workout this old was most likely left, not still going: Home asks to save or discard it. */
        const val STALE_AFTER_SECONDS = 12 * 3600

        /** A workout the app was closed in the middle of, for the signed-in user. */
        fun savedDraft(): WorkoutDraft? {
            val userId = com.vasilisneo.trackstar.data.auth.AuthTokenHolder.userId ?: return null
            val store = com.vasilisneo.trackstar.data.local.DraftStore
            val draft = store.read(store.WORKOUT, WorkoutDraft::class.java)?.takeIf { it.userId == userId } ?: return null
            return if (draft.lastChangeAtMs != null) draft else draft.copy(lastChangeAtMs = store.modifiedAt(store.WORKOUT))
        }
    }

    /** Saved to the phone and holding off a forced sign-out — off only for the debug demo. */
    private val persists = demoExercises == null
    /** Finished or discarded: nothing more is saved. */
    private var ended = false
    /** Wall-clock start, so the workout's time is right after the app was closed (or asleep). */
    private val continued = continuing ?: draft?.continuing
    /** Continuing a finished workout, the clock carries on from its length. */
    private val startedAtMs = draft?.startedAtMs ?: startedAtOverrideMs
        ?: (System.currentTimeMillis() - (continuing?.sessionData?.durationSeconds ?: 0) * 1000L)
    /** The same workout going on the watch (SessionLink); kept with the draft. */
    var watchLinkId: String? = draft?.watchLinkId
    /** Finish reached the server: the watch is told it was saved, not discarded. */
    private var savedOk = false
    /** When the workout last changed (a set logged, a rest started…) — where a left workout ends. */
    private var lastChangeAtMs = draft?.lastChangeAtMs ?: startedAtMs
    /** When the rest ends, in wall-clock time — what's saved (restEndsAt doesn't survive a restart). */
    private var restEndsAtWallMs: Long? = null
    private var lastSavedFingerprint: Int? = null

    // The planned session this active session was started from — used by the Workout tab to
    // swap the Start Session button for an in-progress card on the matching day.
    val planSessionId: String get() = sessionId

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val planRepository = PlanRepository()
    private val sessionRepository = SessionRepository()

    var isLoading by mutableStateOf(true)
        private set
    var loadError by mutableStateOf(false)
        private set

    var title by mutableStateOf("")
        private set
    var exercises by mutableStateOf<List<ExerciseData>>(emptyList())
        private set

    var elapsedSeconds by mutableStateOf(0)
        private set
    var activeSetId by mutableStateOf<String?>(null)
        private set
    var loggedSets by mutableStateOf<Map<String, LoggedSet>>(emptyMap())
        private set
    /** Optional note per set, typed in the log sheet — saved with the set's result. */
    var setNotes by mutableStateOf<Map<String, String>>(emptyMap())
    /** Sets whose note is shared with the coach ("Share with coach" ticked). */
    var sharedNoteIds by mutableStateOf<Set<String>>(emptySet())
        private set
    /** Sets the athlete skipped: handled (the session can finish) but without a result. */
    var skippedSetIds by mutableStateOf<Set<String>>(emptySet())
        private set
    /** Exercises put off with "Do it later" (the bench was busy): the session comes back to them
     *  once the rest are done. iOS: laterExerciseIds. */
    var laterExerciseIds by mutableStateOf<Set<String>>(emptySet())
        private set
    /** An upcoming exercise picked with "Do it now": it's the current one until it's done. */
    var focusedUnitId by mutableStateOf<String?>(null)
        private set
    var isResting by mutableStateOf(false)
        private set
    var restSecondsRemaining by mutableStateOf(0)
        private set
    /** The rest's full length (grows with +1 min) — drives the rest row's progress bar. */
    var restTotalSeconds by mutableStateOf(0)
        private set
    /** The set the current rest follows: the rest row sits under it, or above the next exercise. */
    var currentRestSetId by mutableStateOf<String?>(null)
        private set
    /** When the rest ends (SystemClock.elapsedRealtime), so the countdown can't drift. */
    private var restEndsAt = 0L
    var isSaving by mutableStateOf(false)
        private set
    /** The last Finish didn't reach the server. */
    var saveFailed by mutableStateOf(false)
        private set

    /** Started over 12 hours ago: left rather than still going. Home shows it as an unfinished
     *  workout to save or discard instead of a live one. iOS: ActiveSessionViewModel.isStale. */
    val isStale: Boolean get() = elapsedSeconds >= STALE_AFTER_SECONDS
    val startedAt: Long get() = startedAtMs

    val totalSets: Int get() = exercises.sumOf { it.sets?.size ?: 0 }
    /** Logged + skipped — what "handled" means for progress and finishing. */
    val completedSets: Int get() = loggedSets.size + skippedSetIds.size
    val loggedCount: Int get() = loggedSets.size

    fun isHandled(id: String?): Boolean = id != null && (loggedSets.containsKey(id) || skippedSetIds.contains(id))
    val isSessionComplete: Boolean get() = totalSets > 0 && completedSets >= totalSets

    // Single-UNIT focus, mirroring ActiveSessionView on iOS: work through one exercise (or
    // superset pair) at a time rather than a flat scrollable list. A "unit" is either a single
    // exercise or two exercises sharing a compoundGroupId (see ExerciseGrouping.kt) — supersets
    // are worked through round-by-round via completeCompoundRound, everything else per-set via
    // completeSet.
    fun isExerciseComplete(exercise: ExerciseData): Boolean {
        val sets = exercise.sets.orEmpty()
        return sets.isNotEmpty() && sets.all { isHandled(it.id) }
    }

    fun exerciseProgress(exercise: ExerciseData): Pair<Int, Int> {
        val sets = exercise.sets.orEmpty()
        return sets.count { isHandled(it.id) } to sets.size
    }

    val units: List<ExerciseDisplayUnit>
        get() = exercises.groupedForDisplay()

    fun isUnitComplete(unit: ExerciseDisplayUnit): Boolean = when (unit) {
        is ExerciseDisplayUnit.Single -> isExerciseComplete(unit.exercise)
        is ExerciseDisplayUnit.Pair -> isExerciseComplete(unit.a) && isExerciseComplete(unit.b)
    }

    fun unitProgress(unit: ExerciseDisplayUnit): Pair<Int, Int> = when (unit) {
        is ExerciseDisplayUnit.Single -> exerciseProgress(unit.exercise)
        is ExerciseDisplayUnit.Pair -> {
            val (doneA, totalA) = exerciseProgress(unit.a)
            val (doneB, totalB) = exerciseProgress(unit.b)
            (doneA + doneB) to (totalA + totalB)
        }
    }

    private fun ExerciseDisplayUnit.exerciseIds(): List<String> = when (this) {
        is ExerciseDisplayUnit.Single -> listOfNotNull(exercise.id)
        is ExerciseDisplayUnit.Pair -> listOfNotNull(a.id, b.id)
    }

    /** Put off with "Do it later". */
    fun isLater(unit: ExerciseDisplayUnit): Boolean =
        unit.exerciseIds().let { ids -> ids.isNotEmpty() && ids.all { it in laterExerciseIds } }

    /** "Do it later": nothing skipped; on to the next exercise, this one comes back at the end. */
    fun doLater(unit: ExerciseDisplayUnit) {
        if (focusedUnitId == unit.id) focusedUnitId = null
        laterExerciseIds = laterExerciseIds + unit.exerciseIds()
    }

    /** "Do it now": a later (or any upcoming) exercise becomes the current one. */
    fun doNow(unit: ExerciseDisplayUnit) {
        laterExerciseIds = laterExerciseIds - unit.exerciseIds().toSet()
        focusedUnitId = unit.id
    }

    /** The exercise being done: one picked with "Do it now", else the first one left — those put
     *  off for later only once the rest are done. */
    val currentUnitIndex: Int?
        get() {
            val all = units
            val open = all.indices.filter { !isUnitComplete(all[it]) }
            focusedUnitId?.let { f -> open.firstOrNull { all[it].id == f } }?.let { return it }
            return open.firstOrNull { !isLater(all[it]) } ?: open.firstOrNull()
        }

    val currentUnit: ExerciseDisplayUnit?
        get() = currentUnitIndex?.let { units[it] }

    // Only meaningful when currentUnit is a Single — kept for the single-exercise UI path.
    val currentExercise: ExerciseData?
        get() = (currentUnit as? ExerciseDisplayUnit.Single)?.exercise

    val currentSet: ExerciseSet?
        get() = currentExercise?.sets.orEmpty().firstOrNull { !isHandled(it.id) }

    // Index of the first not-yet-fully-logged round in a superset pair — mirrors
    // currentCompoundRoundIndex on iOS. Null once every round is logged.
    fun currentCompoundRoundIndex(a: ExerciseData, b: ExerciseData): Int? {
        val rounds = maxOf(a.sets.orEmpty().size, b.sets.orEmpty().size)
        for (i in 0 until rounds) {
            val doneA = a.sets.orEmpty().getOrNull(i)?.let { isHandled(it.id) } ?: true
            val doneB = b.sets.orEmpty().getOrNull(i)?.let { isHandled(it.id) } ?: true
            if (!(doneA && doneB)) return i
        }
        return null
    }

    /** The exercises left after the current one, in order — those put off for later last. */
    val upNextUnits: List<ExerciseDisplayUnit>
        get() {
            val current = currentUnitIndex ?: return emptyList()
            val left = units.filterIndexed { i, u -> i != current && !isUnitComplete(u) }
            return left.filter { !isLater(it) } + left.filter { isLater(it) }
        }

    val completedUnits: List<ExerciseDisplayUnit>
        get() = units.filter { isUnitComplete(it) }

    private var restJob: Job? = null

    /** The planned session as loaded — an exercise added here is saved back into it. */
    private var planned: com.vasilisneo.trackstar.data.api.PlannedSessionResponse? = null
    /** Called once an added exercise is saved to the plan, so Home can refresh. */
    var onPlanChanged: (() -> Unit)? = null

    /** An exercise that wasn't in the plan (e.g. one more for abs): it joins what's being logged and
     *  is added to the planned session too. iOS: addExercise / onExerciseAdded. */
    fun addExercise(exercise: ExerciseData) {
        exercises = exercises + exercise
        val p = planned ?: return
        savePlanned(p.copy(exercises = p.exercises.orEmpty() + exercise))
    }

    /** Corrects an exercise mid-session (a wrong weight, a set more or less). Sets keep their place
     *  — set 1 stays set 1 — so what's already logged stays logged; only sets taken away lose their
     *  logs. The planned session gets the change too. iOS: editExercise / onExerciseEdited. */
    fun editExercise(edited: ExerciseData) {
        val index = exercises.indexOfFirst { it.id == edited.id }
        if (index < 0) return
        val old = exercises[index].sets.orEmpty()
        // The editor makes every set anew; give them back the ids the logs are kept under.
        val newSets = edited.sets.orEmpty().mapIndexed { i, set -> old.getOrNull(i)?.id?.let { set.copy(id = it) } ?: set }
        val removed = old.drop(newSets.size).mapNotNull { it.id }.toSet()
        if (removed.isNotEmpty()) {
            if (activeSetId in removed) activeSetId = null
            if (durationSet?.id in removed) cancelDurationHelper()
            loggedSets = loggedSets - removed
            setNotes = setNotes - removed
            sharedNoteIds = sharedNoteIds - removed
            skippedSetIds = skippedSetIds - removed
        }
        val fixed = edited.copy(sets = newSets)
        exercises = exercises.toMutableList().also { it[index] = fixed }
        val p = planned ?: return
        val planExercises = p.exercises.orEmpty()
        if (planExercises.none { it.id == fixed.id }) return
        savePlanned(p.copy(exercises = planExercises.map { if (it.id == fixed.id) fixed else it }))
    }

    private fun savePlanned(updated: com.vasilisneo.trackstar.data.api.PlannedSessionResponse) {
        planned = updated
        scope.launch {
            val request = com.vasilisneo.trackstar.data.api.PlannedSessionRequest(
                id = updated.id ?: sessionId,
                weekIdentifier = updated.weekIdentifier ?: weekIdentifierFor(date),
                day = updated.day ?: "",
                orderIndex = updated.orderIndex ?: 0,
                title = updated.title ?: "",
                exercises = updated.exercises.orEmpty(),
            )
            if (planRepository.upsertSession(request) is ApiResult.Success) onPlanChanged?.invoke()
        }
    }

    init {
        if (persists) {
            // No forced sign-out until it's finished or discarded (end / dispose), or it'd be lost.
            com.vasilisneo.trackstar.data.auth.SignOutGuard.hold(this)
        }
        if (draft != null) {
            title = draft.title
            exercises = draft.exercises
            planned = draft.planned
            loggedSets = draft.loggedSets
            setNotes = draft.setNotes
            sharedNoteIds = draft.sharedNoteIds.orEmpty().toSet()
            skippedSetIds = draft.skippedSetIds.toSet()
            laterExerciseIds = draft.laterExerciseIds.orEmpty().toSet()
            isLoading = false
            val restLeft = draft.restEndsAtWallMs?.let { ((it - System.currentTimeMillis()) / 1000).toInt() } ?: 0
            val restAfter = draft.currentRestSetId
            if (restAfter != null && restLeft > 0) {
                startRestTimer(restLeft, after = restAfter)
                restTotalSeconds = draft.restTotalSeconds
            }
        } else if (demoExercises != null) {
            title = "Push Day"
            exercises = demoExercises
            isLoading = false
        } else scope.launch {
            val weekId = weekIdentifierFor(date)
            when (val result = planRepository.getPlan(weekId)) {
                is ApiResult.Success -> {
                    val session = result.data.firstOrNull { it.id == sessionId }
                    if (session != null) {
                        planned = session
                        title = session.title ?: "Workout"
                        exercises = session.exercises.orEmpty()
                    } else if (continued == null) {
                        loadError = true
                    }
                }
                is ApiResult.Error -> if (continued == null) loadError = true
            }
            // Continuing: what was logged stays logged (the workout works without its plan too).
            continued?.let { done ->
                title = done.sessionData?.title?.ifBlank { null } ?: title.ifBlank { "Workout" }
                exercises = done.exercisesToContinue(exercises)
                loggedSets = done.loggedSets()
                setNotes = done.loggedNotes()
                sharedNoteIds = done.sharedNoteIds()
            }
            isLoading = false
        }
        startSessionTimer()
    }

    private fun startSessionTimer() {
        scope.launch {
            while (true) {
                elapsedSeconds = ((System.currentTimeMillis() - startedAtMs) / 1000).toInt()
                saveDraftIfChanged()
                delay(1000)
            }
        }
    }

    fun startSet(set: ExerciseSet) {
        if (activeSetId != null) return
        activeSetId = set.id
    }

    fun cancelActiveSet() {
        activeSetId = null
    }

    /** Skips sets that aren't logged yet (one set, a superset round, or the rest of an exercise). */
    fun skip(sets: List<ExerciseSet>) {
        val ids = sets.mapNotNull { it.id }.filter { !isHandled(it) }
        if (ids.isEmpty()) return
        if (activeSetId in ids) activeSetId = null
        if (durationSet?.id in ids) cancelDurationHelper()
        skippedSetIds = skippedSetIds + ids
    }

    /** The ⏭ button: the current set, or both sets of the current superset round. */
    fun skipCurrent() {
        when (val unit = currentUnit) {
            is ExerciseDisplayUnit.Single -> currentSet?.let { skip(listOf(it)) }
            is ExerciseDisplayUnit.Pair -> {
                val round = currentCompoundRoundIndex(unit.a, unit.b) ?: return
                skip(listOfNotNull(unit.a.sets.orEmpty().getOrNull(round), unit.b.sets.orEmpty().getOrNull(round)))
            }
            null -> Unit
        }
    }

    fun isAllSkipped(sets: List<ExerciseSet>): Boolean =
        sets.isNotEmpty() && sets.all { it.id != null && skippedSetIds.contains(it.id) }

    fun completeSet(set: ExerciseSet, reps: Int?, weight: String?, durationText: String?, distanceText: String? = null) {
        val setId = set.id ?: return
        if (loggedSets.containsKey(setId)) return
        activeSetId = null
        skippedSetIds = skippedSetIds - setId   // logging a skipped set after all

        val freq = when {
            durationText != null -> FrequencyValue(duration = durationText)
            distanceText != null -> FrequencyValue(distance = distanceText)
            reps != null -> FrequencyValue(reps = reps)
            else -> FrequencyValue()
        }
        val resistance = if (!weight.isNullOrBlank()) ResistanceValue(weight = weight) else ResistanceValue()

        loggedSets = loggedSets + (setId to LoggedSet(freq, resistance))

        val restSeconds = set.restSeconds ?: 0
        if (restSeconds > 0 && !isSessionComplete) {
            startRestTimer(restSeconds, after = setId)
        }
    }

    /** Keeps the set's note, shared with the coach as the "Share with coach" tick was left; a blank
     *  one clears it (e.g. deleted while correcting the set). */
    fun setNote(set: ExerciseSet, note: String) {
        val setId = set.id ?: return
        val trimmed = note.trim()
        setNotes = if (trimmed.isEmpty()) setNotes - setId else setNotes + (setId to trimmed)
        sharedNoteIds = if (trimmed.isNotEmpty() && NoteSharing.isOn) sharedNoteIds + setId else sharedNoteIds - setId
    }

    /** Corrects a set that's already logged or skipped — no rest, nothing else moves. iOS: updateLoggedSet. */
    fun updateLoggedSet(set: ExerciseSet, reps: Int?, weight: String?, durationText: String?, distanceText: String? = null) {
        val setId = set.id ?: return
        if (!isHandled(setId)) return
        skippedSetIds = skippedSetIds - setId   // logging a skipped set after all
        val freq = when {
            durationText != null -> FrequencyValue(duration = durationText)
            distanceText != null -> FrequencyValue(distance = distanceText)
            reps != null -> FrequencyValue(reps = reps)
            else -> FrequencyValue()
        }
        val resistance = if (!weight.isNullOrBlank()) ResistanceValue(weight = weight) else ResistanceValue()
        loggedSets = loggedSets + (setId to LoggedSet(freq, resistance))
    }

    // Logs both halves of a superset round at once — mirrors completeCompoundRound on iOS.
    // Rest is shared: a single timer for max(setA.restSeconds, setB.restSeconds), not two.
    fun completeCompoundRound(setA: ExerciseSet, repsA: Int?, weightA: String?, setB: ExerciseSet, repsB: Int?, weightB: String?) {
        val idA = setA.id ?: return
        val idB = setB.id ?: return
        if (loggedSets.containsKey(idA) || loggedSets.containsKey(idB)) return
        activeSetId = null

        loggedSets = loggedSets +
            (idA to LoggedSet(FrequencyValue(reps = repsA), if (!weightA.isNullOrBlank()) ResistanceValue(weight = weightA) else ResistanceValue())) +
            (idB to LoggedSet(FrequencyValue(reps = repsB), if (!weightB.isNullOrBlank()) ResistanceValue(weight = weightB) else ResistanceValue()))

        val restSeconds = maxOf(setA.restSeconds ?: 0, setB.restSeconds ?: 0)
        if (restSeconds > 0 && !isSessionComplete) {
            startRestTimer(restSeconds, after = idB)
        }
    }

    // --- Duration timed-set flow (Plank etc.), mirroring iOS's durationHelperCard phases ---
    // Ready (durationSet set) -> Countdown (durationCountdown != null) -> Running (durationRunning)
    // -> Done (durationDone). A duration set is logged from this flow, not the LogSetSheet.
    var durationSet by mutableStateOf<ExerciseSet?>(null)
        private set
    var durationCountdown by mutableStateOf<Int?>(null)
        private set
    var durationRunning by mutableStateOf(false)
        private set
    var durationElapsedSeconds by mutableStateOf(0)
        private set
    /** Seconds left on the running timed set — counts down from its planned length (iOS parity). */
    var durationSecondsLeft by mutableStateOf(0)
        private set
    var durationDone by mutableStateOf(false)
        private set
    var startDelay by mutableStateOf(5)
        private set

    private var durationJob: Job? = null

    fun openDurationHelper(set: ExerciseSet) {
        if (durationSet != null) return
        durationJob?.cancel()
        durationSet = set
        durationCountdown = null
        durationRunning = false
        durationElapsedSeconds = 0
        durationDone = false
        activeSetId = set.id
    }

    fun chooseStartDelay(seconds: Int) { startDelay = seconds }

    fun beginDurationCountdown() {
        val set = durationSet ?: return
        durationJob?.cancel()
        durationJob = scope.launch {
            var c = startDelay
            durationCountdown = c
            while (c > 0) {
                delay(1000)
                c -= 1
                durationCountdown = c
            }
            durationCountdown = null
            com.vasilisneo.trackstar.data.workout.WorkoutSounds.timedSetStart()
            startDurationRunning(set)
        }
    }

    /** Counts down from the set's planned length (0:30, 0:29 … 0:01, then "Time's up"), timed
     *  against the clock so it neither drifts nor stops a second early. Counts up when the planned
     *  length can't be read. */
    private fun startDurationRunning(set: ExerciseSet) {
        val target = parseDurationSeconds(set.frequencyValue?.duration ?: "")
        durationRunning = true
        durationElapsedSeconds = 0
        durationSecondsLeft = target
        durationJob?.cancel()
        val startedAt = android.os.SystemClock.elapsedRealtime()
        durationJob = scope.launch {
            while (true) {
                delay(200)
                val elapsedMs = android.os.SystemClock.elapsedRealtime() - startedAt
                durationElapsedSeconds = (elapsedMs / 1000).toInt()
                if (target > 0) {
                    durationSecondsLeft = secondsLeft(startedAt + target * 1000L)
                    if (durationSecondsLeft == 0) {
                        durationElapsedSeconds = target
                        durationRunning = false
                        durationDone = true
                        com.vasilisneo.trackstar.data.workout.WorkoutSounds.timedSetDone()
                        break
                    }
                }
            }
        }
    }

    // Manual "Stop & Log" — freeze at the current elapsed and move to the Done phase.
    fun stopDurationAndLog() {
        durationJob?.cancel()
        durationRunning = false
        durationDone = true
    }

    fun logDuration() {
        val set = durationSet ?: return
        val target = parseDurationSeconds(set.frequencyValue?.duration ?: "")
        val seconds = if (durationElapsedSeconds > 0) durationElapsedSeconds else target
        val text = formatDurationSecs(seconds)
        resetDurationState()
        completeSet(set, reps = null, weight = null, durationText = text, distanceText = null)
    }

    fun cancelDurationHelper() {
        resetDurationState()
        activeSetId = null
    }

    private fun resetDurationState() {
        durationJob?.cancel()
        durationJob = null
        durationSet = null
        durationCountdown = null
        durationRunning = false
        durationDone = false
        durationElapsedSeconds = 0
        durationSecondsLeft = 0
    }

    /** A set logged, skipped or taken back on the watch (SessionLink). Just logged there (`fresh`):
     *  its rest runs here too. */
    fun applyFromWatch(set: ExerciseSet, logged: LoggedSet?, skipped: Boolean, fresh: Boolean) {
        val setId = set.id ?: return
        if (activeSetId == setId) activeSetId = null
        if (durationSet?.id == setId) cancelDurationHelper()
        when {
            logged != null -> {
                skippedSetIds = skippedSetIds - setId
                loggedSets = loggedSets + (setId to logged)
                val rest = set.restSeconds ?: 0
                if (fresh && rest > 0 && !isSessionComplete) startRestTimer(rest, after = setId)
            }
            skipped -> { loggedSets = loggedSets - setId; skippedSetIds = skippedSetIds + setId }
            else -> { loggedSets = loggedSets - setId; skippedSetIds = skippedSetIds - setId }
        }
    }

    fun skipRest() {
        restJob?.cancel()
        restJob = null
        restEndsAtWallMs = null
        isResting = false
        restSecondsRemaining = 0
        currentRestSetId = null
    }

    fun addMinuteToRest() {
        if (!isResting || restSecondsRemaining + 60 > 3599) return
        restEndsAt += 60_000
        restEndsAtWallMs = restEndsAtWallMs?.plus(60_000)
        restTotalSeconds += 60
        restSecondsRemaining = secondsLeft(restEndsAt)
    }

    private fun startRestTimer(seconds: Int, after: String) {
        restJob?.cancel()
        isResting = true
        currentRestSetId = after
        restTotalSeconds = seconds
        restEndsAt = android.os.SystemClock.elapsedRealtime() + seconds * 1000L
        restEndsAtWallMs = System.currentTimeMillis() + seconds * 1000L
        restSecondsRemaining = seconds
        restJob = scope.launch {
            while (true) {
                delay(200)
                restSecondsRemaining = secondsLeft(restEndsAt)
                if (restSecondsRemaining == 0) break
            }
            isResting = false
            currentRestSetId = null
            restEndsAtWallMs = null
            // Ran out (Skip cancels this job, so skipping stays quiet).
            com.vasilisneo.trackstar.data.workout.WorkoutSounds.restOver()
        }
    }

    /** Whole seconds until `endsAt`, rounded up — so a 3:00 rest reads 3:00, 2:59 … 0:01. The
     *  small allowance absorbs timer jitter. */
    private fun secondsLeft(endsAt: Long): Int =
        maxOf(0, kotlin.math.ceil((endsAt - android.os.SystemClock.elapsedRealtime() - 50) / 1000.0).toInt())

    fun finish(onSaved: () -> Unit) {
        if (isSaving) return
        isSaving = true
        saveFailed = false
        scope.launch {
            val request = buildRequest()
            when (sessionRepository.saveSession(request)) {
                is ApiResult.Success -> { savedOk = true; onSaved() }
                is ApiResult.Error -> saveFailed = true // stay on screen so the user can retry Finish
            }
            isSaving = false
        }
    }

    // Cancels the session/rest/timer coroutines. The owner (MainAppScreen) calls this when the
    // session is finished or discarded so nothing leaks after the holder is dropped.
    fun dispose() {
        scope.cancel()
        if (persists) com.vasilisneo.trackstar.data.auth.SignOutGuard.release(this)
    }

    /** The workout was finished (and saved) or discarded: drop the copy on the phone. */
    fun end() {
        if (!persists || ended) return
        ended = true
        // On the watch too: it ends there as well.
        com.vasilisneo.trackstar.data.wear.SessionLink.phoneEnded(this, saved = savedOk)
        com.vasilisneo.trackstar.data.local.DraftStore.delete(com.vasilisneo.trackstar.data.local.DraftStore.WORKOUT)
    }

    /** Checked every second by the session timer; writes only when something changed. */
    private fun saveDraftIfChanged() {
        if (!persists || ended || isLoading || loadError) return
        val userId = com.vasilisneo.trackstar.data.auth.AuthTokenHolder.userId ?: return
        val fingerprint = listOf(exercises, loggedSets, setNotes, sharedNoteIds, skippedSetIds, laterExerciseIds, currentRestSetId,
            restTotalSeconds, restEndsAtWallMs, title, watchLinkId).hashCode()
        if (fingerprint == lastSavedFingerprint) return
        // The first save after loading (or bringing a draft back) isn't the athlete doing anything.
        if (lastSavedFingerprint != null) lastChangeAtMs = System.currentTimeMillis()
        lastSavedFingerprint = fingerprint
        com.vasilisneo.trackstar.data.local.DraftStore.write(
            com.vasilisneo.trackstar.data.local.DraftStore.WORKOUT,
            WorkoutDraft(
                userId = userId, date = date.toString(), sessionId = sessionId, title = title,
                exercises = exercises, planned = planned, startedAtMs = startedAtMs,
                loggedSets = loggedSets, setNotes = setNotes, sharedNoteIds = sharedNoteIds.toList(), skippedSetIds = skippedSetIds.toList(),
                restEndsAtWallMs = restEndsAtWallMs, restTotalSeconds = restTotalSeconds,
                currentRestSetId = currentRestSetId, lastChangeAtMs = lastChangeAtMs, continuing = continued,
                laterExerciseIds = laterExerciseIds.toList(), watchLinkId = watchLinkId,
            ),
        )
    }

    private fun buildRequest(): WorkoutSessionRequest {
        // A left workout ends when it was last touched, not now — days of clock aren't its length.
        val endMs = if (isStale) lastChangeAtMs else System.currentTimeMillis()
        val nowEpoch = endMs / 1000.0
        val durationSeconds = if (isStale) ((lastChangeAtMs - startedAtMs) / 1000).toInt().coerceAtLeast(0) else elapsedSeconds
        val dateEpoch = date.atStartOfDay(ZoneId.systemDefault()).toEpochSecond().toDouble()

        val summaries = exercises.map { exercise ->
            val results = exercise.sets.orEmpty().mapIndexed { index, set ->
                val logged = set.id?.let { loggedSets[it] }
                SetResult(
                    id = set.id ?: "",
                    index = index + 1,
                    label = set.sessionLabel(),
                    actualPerformance = logged?.let { ActualPerformance(it.frequencyValue, it.resistanceValue) },
                    configuredRestSeconds = set.restSeconds ?: 0,
                    note = set.id?.let { setNotes[it] },
                    shareWithCoach = set.id?.let { id -> if (setNotes[id] == null) null else id in sharedNoteIds },
                    setType = set.setType ?: "Normal",
                )
            }
            ExerciseSummary(
                id = exercise.id ?: "",
                name = exercise.name ?: "",
                sets = results,
                compoundGroupId = exercise.compoundGroupId,
            )
        }

        val sessionData = WorkoutSessionData(
            id = UUID.randomUUID().toString(),
            date = dateEpoch,
            completedAt = nowEpoch,
            durationSeconds = durationSeconds,
            exercises = summaries,
            planSessionId = sessionId.ifEmpty { null },
            title = title,
        )

        val request = WorkoutSessionRequest(
            clientId = UUID.randomUUID().toString(),
            date = date.toString(),
            durationSeconds = durationSeconds,
            sessionData = sessionData,
        )
        return continued?.let { request.over(it, keepTiming = false) } ?: request
    }
}

// e.g. "8-10 reps" or "30 sec" — mirrors ExerciseSet.sessionLabel on iOS (label shown on the
// logged SetResult).
private fun ExerciseSet.sessionLabel(): String {
    val freq = frequencyValue
    return when {
        freq?.reps != null -> {
            val max = repsMax
            if (max != null && max != freq.reps) trf("%s reps", "${minOf(freq.reps, max)}-${maxOf(freq.reps, max)}") else trf("%s reps", freq.reps)
        }
        freq?.duration != null -> freq.duration
        freq?.distance != null -> freq.distance
        else -> ""
    }
}

// e.g. "8-10" or "30 sec" — the REPS/DURATION column value, without the "reps" suffix (mirrors
// ExerciseSet.repsRangeDisplay/repsString(for:actual:) on iOS).
fun ExerciseSet.repsOrDurationText(): String {
    val freq = frequencyValue
    return when {
        freq?.reps != null -> {
            val max = repsMax
            if (max != null && max != freq.reps) "${minOf(freq.reps, max)}-${maxOf(freq.reps, max)}" else "${freq.reps}"
        }
        freq?.duration != null -> freq.duration
        freq?.distance != null -> freq.distance
        else -> ""
    }
}

// Parses a planned duration string into seconds. Handles the TimerPicker formats iOS writes
// ("45 sec", "1 minute 30 sec", "1 hour 5 minute"), short suffixes ("30s", "2m"), colon forms
// ("M:SS", "H:MM:SS"), and a bare integer (seconds). Mirrors iOS's parseDurationSeconds.
fun parseDurationSeconds(raw: String): Int {
    val s = raw.trim().lowercase()
    if (s.isEmpty()) return 0
    if (s.contains("sec") || s.contains("min") || s.contains("hour")) {
        var total = 0
        val tokens = s.split(" ")
        var i = 0
        while (i < tokens.size) {
            val n = tokens[i].toIntOrNull()
            if (n != null) {
                val unit = tokens.getOrNull(i + 1) ?: ""
                when {
                    unit.startsWith("hour") -> total += n * 3600
                    unit.startsWith("min") -> total += n * 60
                    unit.startsWith("sec") -> total += n
                }
                i += 2
            } else i += 1
        }
        return total
    }
    if (s.endsWith("s")) s.dropLast(1).toIntOrNull()?.let { return it }
    if (s.endsWith("m")) s.dropLast(1).toIntOrNull()?.let { return it * 60 }
    val parts = s.split(":")
    if (parts.size == 2) {
        val m = parts[0].toIntOrNull(); val sec = parts[1].toIntOrNull()
        if (m != null && sec != null) return m * 60 + sec
    }
    if (parts.size == 3) {
        val h = parts[0].toIntOrNull(); val m = parts[1].toIntOrNull(); val sec = parts[2].toIntOrNull()
        if (h != null && m != null && sec != null) return h * 3600 + m * 60 + sec
    }
    return s.toIntOrNull() ?: 0
}

fun formatDurationSecs(seconds: Int): String =
    if (seconds >= 60) "%d:%02d".format(seconds / 60, seconds % 60) else "${seconds}s"

// "60 kg" or "—" — mirrors ExerciseSet.weightString(for:actual:) on iOS.
fun ExerciseSet.weightText(): String {
    val weight = resistanceValue?.weight
    val band = resistanceValue?.bandLevel
    return when {
        !weight.isNullOrBlank() -> "$weight kg"
        !band.isNullOrBlank() -> band
        else -> "—"
    }
}

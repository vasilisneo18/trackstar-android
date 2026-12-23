package com.vasilisneo.trackstar.ui.screens.main.workout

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
import com.vasilisneo.trackstar.data.workout.PlanRepository
import com.vasilisneo.trackstar.data.workout.SessionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

// State holder for the Quick Log surface — log an entire planned session at once without a live
// timer, mirroring iOS's QuickLogSheet. Each set is Logged, Skipped, or pending; a per-exercise
// "Log all as planned" bulk-logs the remaining sets with their planned values. On Finish it POSTs
// a WorkoutSession with durationSeconds = 0 (no live timing, same as iOS). Plain class (no
// Application) so it can be held in MainAppScreen; owner calls dispose() when done.
class QuickLogViewModel(
    private val date: LocalDate,
    private val sessionId: String,
    /** A finished workout being completed (Continue workout on its report): starts with what was
     *  logged and is saved over it. */
    private val continuing: com.vasilisneo.trackstar.data.api.WorkoutSessionResponse? = null,
) {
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
    var isSaving by mutableStateOf(false)
        private set

    var loggedSets by mutableStateOf<Map<String, LoggedSet>>(emptyMap())
        private set
    var skippedSetIds by mutableStateOf<Set<String>>(emptySet())
        private set
    /** Optional note per set, typed in the log sheet — saved with the set's result. */
    var setNotes by mutableStateOf<Map<String, String>>(emptyMap())
    /** Sets whose note is shared with the coach ("Share with coach" ticked). */
    var sharedNoteIds by mutableStateOf<Set<String>>(emptySet())
        private set
    var bulkLoggedExerciseIds by mutableStateOf<Set<String>>(emptySet())
        private set

    val totalSets: Int get() = exercises.sumOf { it.sets?.size ?: 0 }
    val handledSets: Int get() = loggedSets.size + skippedSetIds.size
    val isComplete: Boolean get() = totalSets > 0 && handledSets >= totalSets

    fun exerciseProgress(exercise: ExerciseData): Pair<Int, Int> {
        val sets = exercise.sets.orEmpty()
        val handled = sets.count { loggedSets.containsKey(it.id) || skippedSetIds.contains(it.id) }
        return handled to sets.size
    }

    fun hasUnhandledSets(exercise: ExerciseData): Boolean =
        exercise.sets.orEmpty().any { !loggedSets.containsKey(it.id) && !skippedSetIds.contains(it.id) }

    /** The planned session as loaded — an exercise added here is saved back into it. */
    private var planned: com.vasilisneo.trackstar.data.api.PlannedSessionResponse? = null
    /** Called once an added exercise is saved to the plan, so Home can refresh. */
    var onPlanChanged: (() -> Unit)? = null

    /** An exercise that wasn't in the plan (e.g. one more for abs): it joins what's being logged and
     *  is added to the planned session too. iOS: addExercise / onExerciseAdded. */
    fun addExercise(exercise: ExerciseData) {
        exercises = exercises + exercise
        val p = planned ?: return
        val updated = p.copy(exercises = p.exercises.orEmpty() + exercise)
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
        scope.launch {
            val weekId = weekIdentifierFor(date)
            when (val result = planRepository.getPlan(weekId)) {
                is ApiResult.Success -> {
                    val session = result.data.firstOrNull { it.id == sessionId }
                    if (session != null) {
                        planned = session
                        title = session.title ?: "Workout"
                        exercises = session.exercises.orEmpty()
                    } else if (continuing == null) loadError = true
                }
                is ApiResult.Error -> if (continuing == null) loadError = true
            }
            continuing?.let { done ->
                title = done.sessionData?.title?.ifBlank { null } ?: title.ifBlank { "Workout" }
                exercises = done.exercisesToContinue(exercises)
                loggedSets = done.loggedSets()
                setNotes = done.loggedNotes()
                sharedNoteIds = done.sharedNoteIds()
            }
            isLoading = false
        }
    }

    fun logSet(set: ExerciseSet, reps: Int?, weight: String?, durationText: String?, distanceText: String?, note: String = "") {
        val setId = set.id ?: return
        val trimmed = note.trim()
        if (trimmed.isNotEmpty()) {
            setNotes = setNotes + (setId to trimmed)
            sharedNoteIds = if (com.vasilisneo.trackstar.ui.screens.main.chat.NoteSharing.isOn) sharedNoteIds + setId else sharedNoteIds - setId
        }
        val freq = when {
            durationText != null -> FrequencyValue(duration = durationText)
            distanceText != null -> FrequencyValue(distance = distanceText)
            reps != null -> FrequencyValue(reps = reps)
            else -> FrequencyValue()
        }
        val resistance = if (!weight.isNullOrBlank()) ResistanceValue(weight = weight) else ResistanceValue()
        skippedSetIds = skippedSetIds - setId
        loggedSets = loggedSets + (setId to LoggedSet(freq, resistance))
    }

    /** "Skip exercise": every set of these that isn't logged yet. */
    fun skipRemaining(sets: List<ExerciseSet>) {
        val ids = sets.mapNotNull { it.id }.filter { !loggedSets.containsKey(it) }
        skippedSetIds = skippedSetIds + ids
    }

    fun skipSet(set: ExerciseSet) {
        val setId = set.id ?: return
        loggedSets = loggedSets - setId
        skippedSetIds = skippedSetIds + setId
    }

    fun undoSet(set: ExerciseSet) {
        val setId = set.id ?: return
        loggedSets = loggedSets - setId
        skippedSetIds = skippedSetIds - setId
    }

    // Bulk-log every still-unhandled set in the exercise with its planned values.
    fun logExerciseAsPlanned(exercise: ExerciseData) {
        val newLogged = loggedSets.toMutableMap()
        exercise.sets.orEmpty().forEach { set ->
            val id = set.id ?: return@forEach
            if (newLogged.containsKey(id) || skippedSetIds.contains(id)) return@forEach
            newLogged[id] = LoggedSet(
                frequencyValue = set.frequencyValue ?: FrequencyValue(),
                resistanceValue = set.resistanceValue ?: ResistanceValue(),
            )
        }
        loggedSets = newLogged
        exercise.id?.let { bulkLoggedExerciseIds = bulkLoggedExerciseIds + it }
    }

    fun undoBulkLog(exercise: ExerciseData) {
        val newLogged = loggedSets.toMutableMap()
        exercise.sets.orEmpty().forEach { set -> set.id?.let { newLogged.remove(it) } }
        loggedSets = newLogged
        exercise.id?.let { bulkLoggedExerciseIds = bulkLoggedExerciseIds - it }
    }

    /** Logging a past day's session: the sheet asks whether it was done that day or today. */
    val plannedInPast: Boolean get() = continuing == null && date.isBefore(LocalDate.now())
    val plannedWeekday: String get() = date.format(java.time.format.DateTimeFormatter.ofPattern("EEEE", java.util.Locale.getDefault()))

    /** @param onPlannedDay it was done on the planned day (shows there on Home), not today. */
    fun finish(onPlannedDay: Boolean = false, onSaved: () -> Unit) {
        if (isSaving) return
        isSaving = true
        scope.launch {
            when (sessionRepository.saveSession(buildRequest(onPlannedDay))) {
                is ApiResult.Success -> onSaved()
                is ApiResult.Error -> Unit
            }
            isSaving = false
        }
    }

    private fun buildRequest(onPlannedDay: Boolean): WorkoutSessionRequest {
        // Done on the planned day: that day, at the time it is now.
        val nowEpoch = if (onPlannedDay) date.atTime(java.time.LocalTime.now().withSecond(0).withNano(0))
            .atZone(ZoneId.systemDefault()).toEpochSecond().toDouble()
            else System.currentTimeMillis() / 1000.0
        val dateEpoch = date.atStartOfDay(ZoneId.systemDefault()).toEpochSecond().toDouble()

        val summaries = exercises.map { exercise ->
            val results = exercise.sets.orEmpty().mapIndexed { index, set ->
                val logged = set.id?.let { loggedSets[it] }
                SetResult(
                    id = set.id ?: "",
                    index = index + 1,
                    label = set.quickLogLabel(),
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
            durationSeconds = 0,
            exercises = summaries,
            planSessionId = sessionId.ifEmpty { null },
            title = title,
        )
        val request = WorkoutSessionRequest(
            clientId = UUID.randomUUID().toString(),
            date = date.toString(),
            durationSeconds = 0,
            sessionData = sessionData,
        )
        return continuing?.let { request.over(it, keepTiming = true) } ?: request
    }

    fun dispose() {
        scope.cancel()
    }
}

private fun ExerciseSet.quickLogLabel(): String {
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

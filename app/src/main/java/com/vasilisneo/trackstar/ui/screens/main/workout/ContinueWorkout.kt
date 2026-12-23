package com.vasilisneo.trackstar.ui.screens.main.workout

import com.vasilisneo.trackstar.data.api.ActualPerformance
import com.vasilisneo.trackstar.data.api.ExerciseData
import com.vasilisneo.trackstar.data.api.ExerciseSet
import com.vasilisneo.trackstar.data.api.FrequencyValue
import com.vasilisneo.trackstar.data.api.ResistanceUnit
import com.vasilisneo.trackstar.data.api.ResistanceValue
import com.vasilisneo.trackstar.data.api.WorkoutSessionRequest
import com.vasilisneo.trackstar.data.api.WorkoutSessionResponse
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// Picking a finished workout back up — Continue workout on its report, for one finished too soon:
// live (what was logged stays logged, the clock carries on) or quick logging the sets left. Either
// way it's saved over the workout. iOS: WorkoutSession.exercisesToContinue / continuesSessionId.

/** Sets with nothing logged (left or skipped) — the report offers to continue the workout. */
val WorkoutSessionResponse.hasSetsLeft: Boolean
    get() = sessionData?.exercises.orEmpty().any { e -> e.sets.any { it.actualPerformance == null } }

/** The exercises to continue with: the planned session's sets where it still has them, so a set
 *  left keeps its target; otherwise rebuilt from what was logged. */
fun WorkoutSessionResponse.exercisesToContinue(planned: List<ExerciseData>): List<ExerciseData> =
    sessionData?.exercises.orEmpty().map { summary ->
        val plan = planned.firstOrNull { it.id == summary.id }
        val logged = summary.sets.mapNotNull { it.actualPerformance }
        val sets = summary.sets.map { result ->
            plan?.sets.orEmpty().firstOrNull { it.id == result.id } ?: run {
                val model = result.actualPerformance ?: logged.lastOrNull()
                    ?: plan?.sets?.firstOrNull()?.let { ActualPerformance(it.frequencyValue ?: FrequencyValue(), it.resistanceValue ?: ResistanceValue()) }
                ExerciseSet(
                    id = result.id, frequencyValue = model?.frequencyValue ?: FrequencyValue(reps = 0),
                    resistanceValue = model?.resistanceValue ?: ResistanceValue(), restSeconds = result.configuredRestSeconds,
                    setType = result.setType.takeIf { it != "None" } ?: "Normal", repsMax = null,
                )
            }
        }
        val first = sets.firstOrNull()
        val resistance = when {
            first?.resistanceValue?.weight != null -> "Weight"
            first?.resistanceValue?.bandLevel != null -> "Band"
            else -> "None"
        }
        ExerciseData(
            id = summary.id, name = summary.name, sets = sets,
            frequencyType = plan?.frequencyType ?: when {
                first?.frequencyValue?.duration != null -> "Duration"
                first?.frequencyValue?.distance != null -> "Distance"
                else -> "Repetitions"
            },
            resistanceType = plan?.resistanceType ?: resistance,
            resistanceUnit = plan?.resistanceUnit ?: when (resistance) {
                "Weight" -> ResistanceUnit(weight = "KG")
                "Band" -> ResistanceUnit(bandLevel = true)
                else -> ResistanceUnit()
            },
            compoundGroupId = summary.compoundGroupId,
        )
    }

/** What was logged, as the live session and quick log keep it. */
fun WorkoutSessionResponse.loggedSets(): Map<String, LoggedSet> =
    sessionData?.exercises.orEmpty().flatMap { it.sets }.mapNotNull { r ->
        r.actualPerformance?.let { r.id to LoggedSet(it.frequencyValue, it.resistanceValue) }
    }.toMap()

fun WorkoutSessionResponse.loggedNotes(): Map<String, String> =
    sessionData?.exercises.orEmpty().flatMap { it.sets }
        .filter { it.actualPerformance != null }.mapNotNull { r -> r.note?.let { r.id to it } }.toMap()

fun WorkoutSessionResponse.sharedNoteIds(): Set<String> =
    sessionData?.exercises.orEmpty().flatMap { it.sets }
        .filter { it.actualPerformance != null && it.shareWithCoach == true }.map { it.id }.toSet()

/** The workout's planned day. */
val WorkoutSessionResponse.plannedDate: LocalDate
    get() = date?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()

/**
 * Saves [this] (the continued workout as just built) over [original]: the same workout, so the
 * same ids and day, and a set logged before and left as it was keeps its times and rest.
 * @param keepTiming quick log: it keeps its time and length too. Live: a new length, and the time
 *   it's finished — unless it was another day's, which stays on that day.
 */
fun WorkoutSessionRequest.over(original: WorkoutSessionResponse, keepTiming: Boolean): WorkoutSessionRequest {
    val before = original.sessionData ?: return this
    val earlier = before.exercises.flatMap { it.sets }.associateBy { it.id }
    val exercises = sessionData.exercises.map { summary ->
        summary.copy(sets = summary.sets.map { result ->
            val old = earlier[result.id]
            if (old != null && old.actualPerformance != null && old.actualPerformance == result.actualPerformance &&
                old.note == result.note && old.setType == result.setType) old.copy(index = result.index, shareWithCoach = result.shareWithCoach)
            else result
        })
    }
    val doneAnotherDay = Instant.ofEpochSecond(before.completedAt.toLong()).atZone(ZoneId.systemDefault()).toLocalDate() != LocalDate.now()
    val duration = if (keepTiming) before.durationSeconds else durationSeconds
    val data = sessionData.copy(
        id = before.id, date = before.date, exercises = exercises, durationSeconds = duration,
        completedAt = if (keepTiming || doneAnotherDay) before.completedAt else sessionData.completedAt,
    )
    return copy(clientId = original.clientId ?: before.id, date = original.date ?: date, durationSeconds = duration, sessionData = data)
}

package com.vasilisneo.trackstar.wear.data

// The watch's own copies of a planned session, filled from the phone's payload (WearBridge on the
// phone). Kept separate from the phone app's types so the watch module builds on its own; plain
// data classes (Gson) so the day's sessions and a running workout survive a restart.
// iOS: TrackstarWatch Watch App/WatchModels.swift.

import java.util.Locale
import java.util.UUID

enum class SetKind { reps, duration, distance }

data class WatchSet(
    val id: String = UUID.randomUUID().toString(),
    val kind: SetKind = SetKind.reps,
    val reps: Int = 0,
    /** Kilograms as the plan has it; "" = bodyweight. */
    val weight: String = "",
    /** A band set's level ("Blue"), shown instead of a weight. */
    val band: String = "",
    val durationSec: Int = 0,
    val distance: String = "",
    /** The phone's display-ready target ("8 × 90 kg", "8–10 reps", "1m 30s"). */
    val label: String = "",
    val restSeconds: Int = 0,
    val isDone: Boolean = false,
    /** Skipped: handled (the workout can finish) but nothing logged. */
    val skipped: Boolean = false,
    /** What was actually held, for a timed set (the plan's time when it ran to the end). */
    val actualDurationSec: Int? = null,
    /** When it was last logged, skipped or taken back (here or on the phone) — the newer wins. */
    val stamp: Double? = null,
) {
    val isHandled: Boolean get() = isDone || skipped

    val target: String get() {
        if (label.isNotEmpty()) return label
        return when (kind) {
            SetKind.duration -> WatchFormat.duration(durationSec)
            SetKind.distance -> distance
            SetKind.reps -> weight.trim().let { if (it.isEmpty()) "$reps reps" else "$reps × $it kg" }
        }
    }

    val weightValue: Double get() = weight.replace(",", ".").toDoubleOrNull() ?: 0.0
}

data class WatchExercise(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val sets: List<WatchSet>,
    /** Two exercises next to each other with the same group are a superset (the phone's
     *  compoundGroupId): one page, worked round by round. */
    val groupId: String? = null,
) {
    val doneCount: Int get() = sets.count { it.isDone }
    val handledCount: Int get() = sets.count { it.isHandled }
    val isComplete: Boolean get() = sets.isNotEmpty() && sets.all { it.isHandled }
    val isAllSkipped: Boolean get() = sets.isNotEmpty() && sets.all { it.skipped }
}

data class WatchWorkout(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val exercises: List<WatchExercise>,
    val planSessionId: String? = null,
    /** Already logged today (on the phone or here). */
    val doneToday: Boolean = false,
    /** The same workout going on the phone (SessionLink). */
    val linkId: String? = null,
) {
    val totalSets: Int get() = exercises.sumOf { it.sets.size }
    val completedSets: Int get() = exercises.sumOf { it.doneCount }
    val skippedSets: Int get() = exercises.sumOf { e -> e.sets.count { it.skipped } }
    /** Every set logged or skipped: Finish shows. */
    val isComplete: Boolean get() = totalSets > 0 && exercises.all { e -> e.sets.all { it.isHandled } }

    /** A copy with one set changed. */
    fun updatingSet(exerciseId: String, setId: String, change: (WatchSet) -> WatchSet): WatchWorkout =
        copy(exercises = exercises.map { e ->
            if (e.id != exerciseId) e else e.copy(sets = e.sets.map { if (it.id == setId) change(it) else it })
        })
}

/** One set in a page's order, with its exercise and round. */
data class UnitSet(val exercise: WatchExercise, val set: WatchSet, val round: Int)

/** A page of the workout: one exercise, or a superset's two, worked round by round (A then B). */
data class ExerciseUnit(val exercises: List<WatchExercise>) {
    val id: String get() = exercises[0].id
    val isSuperset: Boolean get() = exercises.size > 1
    val isComplete: Boolean get() = exercises.all { it.isComplete }
    val isAllSkipped: Boolean get() = exercises.all { it.isAllSkipped }
    val handledCount: Int get() = exercises.sumOf { it.handledCount }
    val rounds: Int get() = exercises.maxOfOrNull { it.sets.size } ?: 0

    /** The sets in the order they're done: round by round, each exercise's set in turn. */
    val orderedSets: List<UnitSet> get() = (0 until rounds).flatMap { r ->
        exercises.mapNotNull { e -> e.sets.getOrNull(r)?.let { UnitSet(e, it, r) } }
    }

    /** The next set to do. */
    val next: UnitSet? get() = orderedSets.firstOrNull { !it.set.isHandled }

    /** The exercise whose set was logged or skipped last (Undo takes it back). */
    val lastHandled: WatchExercise? get() =
        orderedSets.filter { it.set.isHandled }.maxByOrNull { it.set.stamp ?: 0.0 }?.exercise

    companion object {
        fun units(exercises: List<WatchExercise>): List<ExerciseUnit> {
            val out = mutableListOf<ExerciseUnit>()
            var i = 0
            while (i < exercises.size) {
                val g = exercises[i].groupId
                if (g != null && i + 1 < exercises.size && exercises[i + 1].groupId == g) {
                    out += ExerciseUnit(listOf(exercises[i], exercises[i + 1])); i += 2
                } else {
                    out += ExerciseUnit(listOf(exercises[i])); i += 1
                }
            }
            return out
        }
    }
}

/** The phone's Activity card: this week's distance and the latest run, walk or ride. */
data class ActivitySummary(val weekMeters: Double, val latest: Latest?) {
    data class Latest(
        val label: String,
        /** The activity type (run, walk, ride…), for its icon. */
        val type: String,
        val distanceMeters: Double,
        val movingSeconds: Int,
        val startedAtMs: Long,
    )
}

/** The phone's Indoor card: machine sessions and their distance this week. */
data class IndoorSummary(val weekCount: Int, val weekMeters: Double)

/** The phone's Slopes card: this season's runs and vertical, and the last sport (ski / snowboard). */
data class SlopesSummary(val runs: Int, val verticalMeters: Double, val type: String)

object WatchFormat {
    /** (1, "set") → "1 set", (3, "set") → "3 sets". English only, like the rest of the app now. */
    fun count(n: Int, noun: String) = "$n $noun${if (n == 1) "" else "s"}"

    /** 5240 → "5.24" (km). */
    fun km(meters: Double): String {
        val km = meters / 1000
        return if (km >= 100) String.format(Locale.US, "%.0f", km) else String.format(Locale.US, "%.2f", km)
    }

    /** 90 → "1:30", 45 → "0:45". */
    fun clock(seconds: Int): String {
        val s = maxOf(0, seconds)
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60)
    }

    /** 754 → "12:34", 3754 → "1:02:34". */
    fun longClock(seconds: Int): String {
        val h = seconds / 3600; val m = (seconds % 3600) / 60; val s = seconds % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%d:%02d", m, s)
    }

    /** 90 → "1m 30s", 45 → "45s", 120 → "2m". */
    fun duration(seconds: Int): String {
        val m = seconds / 60; val s = seconds % 60
        if (m == 0) return "${s}s"
        return if (s == 0) "${m}m" else "${m}m ${s}s"
    }

    /** 82.5 → "82.5", 80 → "80". */
    fun weight(kg: Double): String =
        if (kg % 1.0 == 0.0) String.format(Locale.US, "%.0f", kg) else String.format(Locale.US, "%.1f", kg)

    /** 12,345 with grouping. */
    fun grouped(n: Int): String = String.format(Locale.US, "%,d", n)

    /** "Today", "Yesterday", "3 days ago". */
    fun relativeDay(epochMs: Long): String {
        val zone = java.time.ZoneId.systemDefault()
        val day = java.time.Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
        val days = java.time.temporal.ChronoUnit.DAYS.between(day, java.time.LocalDate.now(zone)).toInt()
        return when (days) { 0 -> "today"; 1 -> "yesterday"; else -> "$days days ago" }
    }
}

package com.vasilisneo.trackstar.data.tests

import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** What a test measures. Values are kg, reps, seconds or metres. Mirrors iOS's TestMeasure. */
enum class TestMeasure(val raw: String, val label: String) {
    WEIGHT("WEIGHT", "Weight"), REPS("REPS", "Reps"), TIME("TIME", "Time"), DISTANCE("DISTANCE", "Distance");

    /** Most tests of this kind want more weight / reps / distance, less time. */
    val defaultHigherIsBetter: Boolean get() = this != TIME

    /** A value as shown: 100 kg (or lb), 42 reps, 21:30, 5.2 km. */
    fun format(v: Double, metric: Boolean = TestUnits.metric): String = when (this) {
        WEIGHT -> if (metric) "${trim(v)} kg" else "${trim(v * KG_TO_LB)} lb"
        REPS -> v.roundToInt().let { if (it == 1) tr("1 rep") else trf("%d reps", it) }
        TIME -> v.roundToInt().let { s ->
            if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
        }
        DISTANCE -> if (v >= 1000) "${trim((v / 10).roundToInt() / 100.0)} km" else "${v.roundToInt()} m"
    }

    /** The gap between two results, signed so "+" always reads as better. */
    fun change(old: Double, new: Double, higherIsBetter: Boolean): Pair<String, Boolean>? {
        val diff = new - old
        if (abs(diff) < 0.0001) return null
        val better = if (higherIsBetter) diff > 0 else diff < 0
        return (if (better) "+" else "−") + format(abs(diff)) to better
    }

    companion object {
        const val KG_TO_LB = 2.20462
        fun of(raw: String?): TestMeasure = entries.firstOrNull { it.raw == raw } ?: WEIGHT
        fun trim(v: Double): String {
            val r = (v * 10).roundToInt() / 10.0
            return if (r == r.toLong().toDouble()) r.toLong().toString() else "%.1f".format(Locale.US, r)
        }
    }
}

/** The weight unit the app shows (Settings' metric switch), set at startup. */
object TestUnits {
    @Volatile var metric: Boolean = true
}

/** A ready-made test the coach can start from. */
data class TestPreset(
    val name: String,
    val measure: TestMeasure,
    val higherIsBetter: Boolean = true,
    val allowEstimate: Boolean = false,
    val notes: String = "",
) {
    companion object {
        val all = listOf(
            TestPreset("Back squat 1RM", TestMeasure.WEIGHT, allowEstimate = true),
            TestPreset("Bench press 1RM", TestMeasure.WEIGHT, allowEstimate = true),
            TestPreset("Deadlift 1RM", TestMeasure.WEIGHT, allowEstimate = true),
            TestPreset("Max push-ups in 1 min", TestMeasure.REPS),
            TestPreset("Max pull-ups", TestMeasure.REPS),
            TestPreset("Plank hold", TestMeasure.TIME),
            TestPreset("5 km run", TestMeasure.TIME, higherIsBetter = false),
            TestPreset("1 km row", TestMeasure.TIME, higherIsBetter = false),
            TestPreset("12-minute run (Cooper)", TestMeasure.DISTANCE, notes = "Run as far as you can in 12 minutes."),
        )
    }
}

val CoachTestView.measureKind: TestMeasure get() = TestMeasure.of(measure)

val CoachTestView.due: LocalDate? get() = dueDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

val CoachTestView.isOverdue: Boolean get() = due?.isBefore(LocalDate.now()) == true

/** Everyone set it has logged a result. */
val CoachTestView.isComplete: Boolean get() = assignedCount > 0 && resultsCount >= assignedCount

/** "Due Fri 12 Dec", "Due today", "Overdue". */
val CoachTestView.dueLabel: String?
    get() {
        val d = due ?: return null
        if (d == LocalDate.now()) return tr("Due today")
        if (isOverdue) return tr("Overdue")
        return trf("Due %s", d.format(DateTimeFormatter.ofPattern("EEE d MMM", com.vasilisneo.trackstar.ui.i18n.I18n.locale)))
    }

val CoachTestView.roundLabel: String? get() = if (round > 1) trf("Round %d", round) else null

val TestBoard.measureKind: TestMeasure get() = TestMeasure.of(measure)
val TestBoard.roundLabel: String? get() = if (round > 1) trf("Round %d", round) else null

object TestRanking {
    /** Places for results already sorted best first: a tie shares the place (1, 1, 3). */
    fun ranks(results: List<TestResultView>): List<Int> {
        val out = ArrayList<Int>(results.size)
        results.forEachIndexed { i, r -> out.add(if (i > 0 && results[i - 1].value == r.value) out[i - 1] else i + 1) }
        return out
    }
}

object TestMath {
    /** 1RM from a lift of up to 12 reps (Epley), to the nearest 0.5 kg; the same sum the server does. */
    fun estimateOneRepMax(liftedKg: Double, reps: Int): Double =
        if (reps <= 1) liftedKg else Math.round(liftedKg * (1 + reps / 30.0) * 2) / 2.0
}

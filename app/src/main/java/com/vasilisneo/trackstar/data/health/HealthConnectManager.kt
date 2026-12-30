package com.vasilisneo.trackstar.data.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.aggregate.AggregationResultGroupedByDuration
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Length
import androidx.health.connect.client.request.AggregateGroupByDurationRequest
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Reads step counts from Health Connect — the Android equivalent of iOS's HealthManager
 * (HealthKit). Read-only. Safe to call when Health Connect is unavailable (returns zeros).
 */
class HealthConnectManager(private val context: Context) {

    val permissions = setOf(HealthPermission.getReadPermission(StepsRecord::class))

    private val client: HealthConnectClient? by lazy {
        if (isAvailable) runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull() else null
    }

    /** True when the Health Connect provider is installed and usable on this device. */
    val isAvailable: Boolean
        get() = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    /** Write access for saving recorded activities (exercise session + distance). */
    val workoutPermissions = setOf(
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
        HealthPermission.getWritePermission(DistanceRecord::class),
    )

    suspend fun hasWorkoutPermission(): Boolean {
        val c = client ?: return false
        return runCatching { c.permissionController.getGrantedPermissions().containsAll(workoutPermissions) }
            .getOrDefault(false)
    }

    /**
     * Saves a recorded activity as an exercise session with its distance. Best effort — skipped
     * without permission or Health Connect; Trackstar keeps its own copy either way.
     */
    suspend fun saveWorkout(activity: com.vasilisneo.trackstar.data.api.RecordedActivity) {
        val c = client ?: return
        if (!hasWorkoutPermission()) return
        val zone = ZoneId.systemDefault()
        val start = java.time.Instant.ofEpochMilli(activity.startedAt)
        val end = java.time.Instant.ofEpochMilli(maxOf(activity.endedAt, activity.startedAt + 1000))
        val startOffset = zone.rules.getOffset(start)
        val endOffset = zone.rules.getOffset(end)
        val indoor = activity.indoor == true
        val exerciseType = when (activity.type) {
            // Cardio machines (indoors).
            "row" -> ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE
            "elliptical" -> ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL
            "stairs" -> ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE
            "ride" -> if (indoor) ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY else ExerciseSessionRecord.EXERCISE_TYPE_BIKING
            "run" -> if (indoor) ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL else ExerciseSessionRecord.EXERCISE_TYPE_RUNNING
            "walk" -> ExerciseSessionRecord.EXERCISE_TYPE_WALKING
            "hike" -> ExerciseSessionRecord.EXERCISE_TYPE_HIKING
            "ski" -> ExerciseSessionRecord.EXERCISE_TYPE_SKIING
            "snowboard" -> ExerciseSessionRecord.EXERCISE_TYPE_SNOWBOARDING
            else -> ExerciseSessionRecord.EXERCISE_TYPE_RUNNING
        }
        runCatching {
            val records = mutableListOf<androidx.health.connect.client.records.Record>(
                ExerciseSessionRecord(
                    startTime = start, startZoneOffset = startOffset,
                    endTime = end, endZoneOffset = endOffset,
                    exerciseType = exerciseType, title = activity.title,
                )
            )
            if (activity.distanceMeters > 0) {
                records.add(DistanceRecord(
                    startTime = start, startZoneOffset = startOffset,
                    endTime = end, endZoneOffset = endOffset,
                    distance = Length.meters(activity.distanceMeters),
                ))
            }
            c.insertRecords(records)
        }
    }

    /** A cut or split activity: Trackstar's workout for the old one is removed and the parts saved. */
    suspend fun replaceWorkout(old: com.vasilisneo.trackstar.data.api.RecordedActivity,
                               parts: List<com.vasilisneo.trackstar.data.api.RecordedActivity>) {
        val c = client ?: return
        if (!hasWorkoutPermission()) return
        val filter = androidx.health.connect.client.time.TimeRangeFilter.between(
            java.time.Instant.ofEpochMilli(old.startedAt), java.time.Instant.ofEpochMilli(maxOf(old.endedAt, old.startedAt + 1000)))
        // Only records this app wrote can be deleted, so another app's workout is never touched.
        runCatching { c.deleteRecords(ExerciseSessionRecord::class, filter) }
        runCatching { c.deleteRecords(DistanceRecord::class, filter) }
        parts.forEach { saveWorkout(it) }
    }

    suspend fun hasStepsPermission(): Boolean {
        val c = client ?: return false
        return runCatching { c.permissionController.getGrantedPermissions().containsAll(permissions) }
            .getOrDefault(false)
    }

    /**
     * Steps taken during an activity, or null when Health Connect has none (no permission, or no
     * data source writing steps). Records overlapping the window are counted in proportion.
     */
    suspend fun steps(start: Instant, end: Instant): Int? {
        val c = client ?: return null
        if (!end.isAfter(start) || !hasStepsPermission()) return null
        return runCatching {
            c.aggregate(AggregateRequest(metrics = setOf(StepsRecord.COUNT_TOTAL), timeRangeFilter = TimeRangeFilter.between(start, end)))[StepsRecord.COUNT_TOTAL]?.toInt()
        }.getOrNull()?.takeIf { it > 0 }
    }

    /** Total steps for a single calendar day. */
    suspend fun steps(day: LocalDate): Int {
        val c = client ?: return 0
        val zone = ZoneId.systemDefault()
        val start = day.atStartOfDay(zone).toInstant()
        val end = day.plusDays(1).atStartOfDay(zone).toInstant()
        return runCatching {
            val resp = c.aggregate(
                AggregateRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(start, end),
                )
            )
            resp[StepsRecord.COUNT_TOTAL]?.toInt() ?: 0
        }.getOrDefault(0)
    }

    /** Per-hour step totals for a day (index 0 = 00:00 … 23 = 23:00). */
    suspend fun hourlySteps(day: LocalDate): List<Int> {
        val c = client ?: return List(24) { 0 }
        val zone = ZoneId.systemDefault()
        val start = day.atStartOfDay(zone).toInstant()
        val end = day.plusDays(1).atStartOfDay(zone).toInstant()
        return runCatching {
            val buckets: List<AggregationResultGroupedByDuration> = c.aggregateGroupByDuration(
                AggregateGroupByDurationRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(start, end),
                    timeRangeSlicer = Duration.ofHours(1),
                )
            )
            val hours = IntArray(24)
            for (b in buckets) {
                val hr = b.startTime.atZone(zone).hour
                if (hr in 0..23) hours[hr] = b.result[StepsRecord.COUNT_TOTAL]?.toInt() ?: 0
            }
            hours.toList()
        }.getOrDefault(List(24) { 0 })
    }

    /** Per-day step totals for the 7 days starting at [weekStart] (index 0 = weekStart). */
    suspend fun weeklySteps(weekStart: LocalDate): List<Int> {
        val c = client ?: return List(7) { 0 }
        return runCatching {
            val buckets = c.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(
                        weekStart.atStartOfDay(), weekStart.plusDays(7).atStartOfDay()
                    ),
                    timeRangeSlicer = Period.ofDays(1),
                )
            )
            val days = IntArray(7)
            for (b in buckets) {
                val idx = ChronoUnit.DAYS.between(weekStart, b.startTime.toLocalDate()).toInt()
                if (idx in 0..6) days[idx] = b.result[StepsRecord.COUNT_TOTAL]?.toInt() ?: 0
            }
            days.toList()
        }.getOrDefault(List(7) { 0 })
    }

    /** Steps per day (or per month) from [start] up to, not including, [end] — the Steps sheet's
     *  week / month / year. Every bucket is listed, zero when there are no steps. */
    suspend fun stepBuckets(start: LocalDate, end: LocalDate, byMonth: Boolean): List<Pair<LocalDate, Int>> {
        val dates = generateSequence(start) { if (byMonth) it.plusMonths(1) else it.plusDays(1) }
            .takeWhile { it.isBefore(end) }.toList()
        val c = client ?: return dates.map { it to 0 }
        if (dates.isEmpty() || !hasStepsPermission()) return dates.map { it to 0 }
        return runCatching {
            val buckets = c.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(start.atStartOfDay(), end.atStartOfDay()),
                    timeRangeSlicer = if (byMonth) Period.ofMonths(1) else Period.ofDays(1),
                )
            )
            val totals = buckets.associate { it.startTime.toLocalDate() to (it.result[StepsRecord.COUNT_TOTAL]?.toInt() ?: 0) }
            dates.map { it to (totals[it] ?: 0) }
        }.getOrDefault(dates.map { it to 0 })
    }

    // MARK: Weight

    /** Read + write body weight (the Weight widget saves weigh-ins and imports a smart scale's). */
    val weightPermissions = setOf(
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getWritePermission(WeightRecord::class),
    )

    suspend fun hasWeightPermission(): Boolean {
        val c = client ?: return false
        return runCatching { c.permissionController.getGrantedPermissions().containsAll(weightPermissions) }
            .getOrDefault(false)
    }

    /** Saves a weigh-in at noon on that day. Best effort — skipped without permission. */
    suspend fun saveWeight(kg: Double, day: LocalDate) {
        val c = client ?: return
        if (!hasWeightPermission()) return
        val zone = ZoneId.systemDefault()
        val time = day.atTime(12, 0).atZone(zone).toInstant()
        runCatching {
            c.insertRecords(listOf(WeightRecord(time = time, zoneOffset = zone.rules.getOffset(time), weight = Mass.kilograms(kg))))
        }
    }

    /** The last weigh-in of each day since `since`, by day. */
    suspend fun weights(since: LocalDate): Map<LocalDate, Double> {
        val c = client ?: return emptyMap()
        if (!hasWeightPermission()) return emptyMap()
        val zone = ZoneId.systemDefault()
        return runCatching {
            val out = sortedMapOf<LocalDate, Double>()
            var token: String? = null
            do {
                val resp = c.readRecords(ReadRecordsRequest(WeightRecord::class,
                    timeRangeFilter = TimeRangeFilter.after(since.atStartOfDay(zone).toInstant()), pageToken = token))
                resp.records.sortedBy { it.time }.forEach { out[it.time.atZone(zone).toLocalDate()] = it.weight.inKilograms }
                token = resp.pageToken
            } while (token != null)
            out as Map<LocalDate, Double>
        }.getOrDefault(emptyMap())
    }

    // MARK: Sleep

    /** Read sleep (the Sleep widget). */
    val sleepPermissions = setOf(HealthPermission.getReadPermission(SleepSessionRecord::class))

    suspend fun hasSleepPermission(): Boolean {
        val c = client ?: return false
        return runCatching { c.permissionController.getGrantedPermissions().containsAll(sleepPermissions) }
            .getOrDefault(false)
    }

    /** The night that ended on [day] (woke up that day), or null when Health Connect has none. */
    suspend fun sleep(day: LocalDate): SleepNight? = sleepNights(day, day.plusDays(1))[day]

    /**
     * Each night from [start] up to, not including, [end], by the day it ended. A night belongs to
     * the day it ends on, from 6 pm the evening before to 6 pm that day (like iOS), so a late night
     * and an afternoon nap still count for the right day.
     */
    suspend fun sleepNights(start: LocalDate, end: LocalDate): Map<LocalDate, SleepNight> {
        val c = client ?: return emptyMap()
        if (!end.isAfter(start) || !hasSleepPermission()) return emptyMap()
        val zone = ZoneId.systemDefault()
        val windowStart = start.atStartOfDay(zone).minusHours(6).toInstant()
        val windowEnd = end.atStartOfDay(zone).minusHours(6).toInstant()
        return runCatching {
            val sessions = mutableListOf<SleepSessionRecord>()
            var token: String? = null
            do {
                val resp = c.readRecords(ReadRecordsRequest(SleepSessionRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(windowStart.minus(Duration.ofHours(18)), windowEnd), pageToken = token))
                sessions += resp.records
                token = resp.pageToken
            } while (token != null)
            sessions.filter { it.endTime.isAfter(windowStart) && !it.endTime.isAfter(windowEnd) }
                .groupBy { it.endTime.plus(Duration.ofHours(6)).atZone(zone).toLocalDate() }
                .mapNotNull { (day, list) -> SleepNight.of(list)?.let { day to it } }
                .toMap()
        }.getOrDefault(emptyMap())
    }
}

/** One night's sleep from Health Connect. iOS: SleepNight in HealthManager.swift. */
data class SleepNight(
    /** Fell asleep and woke up. */
    val start: Instant,
    val end: Instant,
    /** Time asleep, in seconds (the night less the time awake). */
    val asleepSeconds: Long,
    /** Stages through the night, when the watch or app recorded them. */
    val segments: List<Segment>,
) {
    /** 3h or more. Shorter ones (a nap, the watch taken off, a few phone minutes) show on the chart
     *  but stay out of the average and nights on goal, so one partial night doesn't skew them. */
    val isFullNight: Boolean get() = asleepSeconds >= 3 * 3600

    enum class Stage(val label: String) { Awake("Awake"), Rem("REM"), Light("Light"), Deep("Deep") }
    data class Segment(val stage: Stage, val start: Instant, val end: Instant)

    val hasStages: Boolean get() = segments.isNotEmpty()

    fun seconds(stage: Stage): Long = segments.filter { it.stage == stage }.sumOf { Duration.between(it.start, it.end).seconds }

    companion object {
        /** From one night's sessions. A phone and a watch (or two apps) often both record the night,
         *  so only the app with the most sleep counts — adding them up would double it. */
        fun of(sessions: List<SleepSessionRecord>): SleepNight? {
            fun stageOf(type: Int): Stage? = when (type) {
                SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
                SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> Stage.Awake
                SleepSessionRecord.STAGE_TYPE_REM -> Stage.Rem
                SleepSessionRecord.STAGE_TYPE_LIGHT -> Stage.Light
                SleepSessionRecord.STAGE_TYPE_DEEP -> Stage.Deep
                else -> null
            }
            fun asleep(list: List<SleepSessionRecord>): Long {
                val total = merged(list.map { it.startTime to it.endTime })
                val awake = list.flatMap { it.stages }.filter { stageOf(it.stage) == Stage.Awake }
                    .sumOf { Duration.between(it.startTime, it.endTime).seconds }
                return (total - awake).coerceAtLeast(0)
            }
            val best = sessions.groupBy { it.metadata.dataOrigin.packageName }.values.maxByOrNull(::asleep) ?: return null
            val seconds = asleep(best)
            if (seconds < 600) return null
            val segments = best.flatMap { s -> s.stages.mapNotNull { st -> stageOf(st.stage)?.let { Segment(it, st.startTime, st.endTime) } } }
                .sortedBy { it.start }
            // Stages only when the night has them (some apps record just "asleep").
            val staged = segments.any { it.stage != Stage.Awake }
            return SleepNight(best.minOf { it.startTime }, best.maxOf { it.endTime }, seconds, if (staged) segments else emptyList())
        }

        /** Total seconds covered by intervals that may overlap. */
        private fun merged(intervals: List<Pair<Instant, Instant>>): Long {
            var total = 0L
            var current: Pair<Instant, Instant>? = null
            for ((s, e) in intervals.sortedBy { it.first }) {
                val c = current
                current = if (c != null && !s.isAfter(c.second)) c.first to maxOf(c.second, e)
                else { if (c != null) total += Duration.between(c.first, c.second).seconds; s to e }
            }
            current?.let { total += Duration.between(it.first, it.second).seconds }
            return total
        }

        /** A made-up good night (11:20 pm – 7:05 am) — the picture in the Add widget intro. */
        fun sample(endingOn: LocalDate = LocalDate.now()): SleepNight {
            val zone = ZoneId.systemDefault()
            val wake = endingOn.atTime(7, 5).atZone(zone).toInstant()
            val bed = wake.minus(Duration.ofMinutes(7 * 60 + 45))
            // Minutes from bedtime: stage, length.
            val plan = listOf(Stage.Awake to 8L, Stage.Light to 35L, Stage.Deep to 50L, Stage.Light to 30L, Stage.Rem to 20L,
                Stage.Light to 40L, Stage.Deep to 35L, Stage.Light to 30L, Stage.Rem to 30L, Stage.Awake to 4L, Stage.Light to 45L,
                Stage.Rem to 35L, Stage.Light to 35L, Stage.Rem to 28L)
            var t = bed
            val segments = plan.map { (stage, m) -> val e = t.plus(Duration.ofMinutes(m)); Segment(stage, t, e).also { t = e } }
            val awake = segments.filter { it.stage == Stage.Awake }.sumOf { Duration.between(it.start, it.end).seconds }
            return SleepNight(bed, t, Duration.between(bed, t).seconds - awake, segments)
        }
    }
}

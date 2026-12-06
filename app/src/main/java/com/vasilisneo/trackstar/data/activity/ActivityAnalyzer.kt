package com.vasilisneo.trackstar.data.activity

// After a walk / run / hike / ride is finished, looks for two things worth fixing:
// - a drive at the end (the recording was left on in the car): offered to cut off;
// - a walk that became a run (or the other way): offered to split into two activities.
// It reads the GPS speeds and pace (iOS also has the phone's motion history; Android goes by GPS,
// as iOS does without it). Nothing changes until the user taps — the suggestion is kept on the phone
// for a week, with the recording's timeline needed to cut or split it. iOS: ActivityAnalyzer.swift.

import com.google.android.gms.maps.model.LatLng
import com.vasilisneo.trackstar.data.api.ActivitySplit
import com.vasilisneo.trackstar.data.api.ElevationSample
import com.vasilisneo.trackstar.data.api.RecordedActivity
import com.vasilisneo.trackstar.data.local.DraftStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlin.math.abs

/** Per route point: seconds since the start, moving seconds, distance and altitude — so an activity
 *  can be cut anywhere afterwards. Plus every GPS speed reading (cars included, which the route
 *  itself drops as jumps), and the full elevation profile. */
data class RecordingTrace(
    val startedAt: Long,
    val points: List<Point>,
    val speeds: List<Speed>,
    val profile: List<ElevationSample>,
) {
    data class Point(val t: Double, val m: Double, val d: Double, val alt: Double)
    /** `v` in m/s. */
    data class Speed(val t: Double, val v: Double)
}

data class ActivitySuggestion(
    val clientId: String,
    /** "drive" or "change". */
    val kind: String,
    /** The last route point kept (drive) / the first one of the second part (change). */
    val cutIndex: Int,
    /** Change: what the two parts look like (walk → run, run → walk). */
    val firstType: String,
    val secondType: String?,
    val trace: RecordingTrace,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val isDrive: Boolean get() = kind == DRIVE
    private val cut get() = trace.points[cutIndex]
    private val end get() = trace.points.last()

    val cutDistance: Double get() = cut.d
    val restDistance: Double get() = end.d - cut.d
    val cutTimeMs: Long get() = trace.startedAt + (cut.t * 1000).toLong()

    /** Seconds per km before and after the cut. */
    val paceBefore: Double? get() = if (cut.d > 50) cut.m / (cut.d / 1000) else null
    val paceAfter: Double? get() = if (restDistance > 50) (end.m - cut.m) / (restDistance / 1000) else null
    /** The fastest GPS speed after the cut, km/h (a drive). */
    val topSpeedAfter: Double get() = (trace.speeds.filter { it.t >= cut.t }.maxOfOrNull { it.v } ?: 0.0) * 3.6

    companion object {
        const val DRIVE = "drive"
        const val CHANGE = "change"
    }
}

object ActivityAnalyzer {

    fun analyze(activity: RecordedActivity, trace: RecordingTrace): ActivitySuggestion? {
        if (activity.isIndoor || activity.slopes != null || trace.points.size < 10 ||
            trace.points.size != activity.coordinates.size) return null
        val type = activity.activityType
        driveCut(type, trace)?.let { cut ->
            return ActivitySuggestion(activity.clientId, ActivitySuggestion.DRIVE, cut, type.raw, null, trace)
        }
        if (type == ActivityType.Walk || type == ActivityType.Run) {
            paceChange(trace)?.let { (index, first, second) ->
                return ActivitySuggestion(activity.clientId, ActivitySuggestion.CHANGE, index, first.raw, second.raw, trace)
            }
        }
        return null
    }

    /** The last point before a drive that lasts to the end: GPS speeds no one reaches on foot
     *  (25 km/h) or on a bike (55 km/h), several times within 3 minutes, and hardly any slow moving
     *  after. */
    private fun driveCut(type: ActivityType, trace: RecordingTrace): Int? {
        val total = trace.points.lastOrNull()?.t ?: 0.0
        val ride = type == ActivityType.Ride
        val threshold = if (ride) 15.5 else 7.0
        val fast = trace.speeds.filter { it.v > threshold }
        var driveStart: Double? = null
        for (s in fast) {
            val soon = fast.count { it.t >= s.t && it.t <= s.t + 180 }
            val after = trace.speeds.filter { it.t > s.t }
            val slowAfter = after.count { it.v > 0.8 && it.v < (if (ride) 6.0 else 3.5) }
            if (soon >= 4 && slowAfter < after.size / 3) {
                driveStart = maxOf(0.0, s.t - 30)
                break
            }
        }
        val start = driveStart ?: return null
        if (start < 60 || total - start < 120) return null
        val index = trace.points.indexOfLast { it.t <= start }
        if (index < 5 || trace.points[index].d < 200 || index >= trace.points.size - 2) return null
        return index
    }

    /** One clear change between walking and running (each part ≥ 3 min), from the pace. */
    private fun paceChange(trace: RecordingTrace): Triple<Int, ActivityType, ActivityType>? {
        val points = trace.points
        val end = points.lastOrNull() ?: return null
        if (end.m < 360) return null
        // Best single split by speed: the point that makes the two parts' speeds differ most.
        var best: Triple<Int, Double, Double>? = null
        for (i in 1 until points.size - 1) {
            val p = points[i]
            if (p.m < 180 || end.m - p.m < 180) continue
            val v1 = p.d / p.m; val v2 = (end.d - p.d) / (end.m - p.m)
            if (best == null || abs(v1 - v2) > abs(best.second - best.third)) best = Triple(i, v1, v2)
        }
        val (index, v1, v2) = best ?: return null
        val slow = minOf(v1, v2); val quick = maxOf(v1, v2)
        // Walking under ~7 km/h, running over ~8.5 km/h, and a real jump between them.
        if (slow >= 2.0 || quick <= 2.35 || quick / maxOf(slow, 0.1) < 1.3) return null
        val first = if (v1 < v2) ActivityType.Walk else ActivityType.Run
        return Triple(index, first, if (first == ActivityType.Walk) ActivityType.Run else ActivityType.Walk)
    }
}

/** Cutting and splitting a recorded activity along its timeline. */
object ActivityEditor {

    /** The activity up to `index` (the drive after it removed). */
    fun trimmed(activity: RecordedActivity, trace: RecordingTrace, through: Int): RecordedActivity =
        part(activity, trace, 0..through, activity.clientId, activity.activityType, activity.title)

    /** Two activities: up to `index`, and from it on (a new id, so it's saved as its own). */
    fun split(activity: RecordedActivity, trace: RecordingTrace, at: Int, first: ActivityType, second: ActivityType): Pair<RecordedActivity, RecordedActivity> {
        val a = part(activity, trace, 0..at, activity.clientId, first, null)
        val b = part(activity, trace, at..trace.points.lastIndex, UUID.randomUUID().toString(), second, null)
        return a to b
    }

    private fun part(activity: RecordedActivity, trace: RecordingTrace, range: IntRange, clientId: String,
                     type: ActivityType, title: String?): RecordedActivity {
        val coords: List<LatLng> = activity.coordinates.slice(range)
        // The first part counts from the start (time and distance before the first fix included).
        val first = trace.points[range.first]
        val base = if (range.first == 0) RecordingTrace.Point(0.0, 0.0, 0.0, first.alt) else first
        val pts = trace.points.slice(range).map { RecordingTrace.Point(it.t - base.t, it.m - base.m, it.d - base.d, it.alt) }
        val last = pts.lastOrNull() ?: RecordingTrace.Point(0.0, 0.0, 0.0, 0.0)
        val startMs = activity.startedAt + (base.t * 1000).toLong()
        val endMs = if (range.last == trace.points.lastIndex) activity.endedAt else startMs + (last.t * 1000).toLong()
        val profile = trace.profile.filter { it.d >= base.d && it.d <= base.d + last.d }
            .map { ElevationSample(Math.round((it.d - base.d) * 10) / 10.0, it.a) }
        var gain = 0.0; var loss = 0.0
        profile.zipWithNext { p, q -> if (q.a > p.a) gain += q.a - p.a else loss += p.a - q.a }
        return activity.copy(
            clientId = clientId, type = type.raw, title = title,
            startedAt = startMs, endedAt = endMs,
            date = Instant.ofEpochMilli(startMs).atZone(ZoneId.systemDefault()).toLocalDate().toString(),
            movingSeconds = Math.round(last.m).toInt(),
            elapsedSeconds = ((endMs - startMs) / 1000).toInt(),
            distanceMeters = last.d,
            polyline = Polyline.encode(coords),
            splits = splits(pts),
            elevationProfile = downsample(profile),
            elevationGainMeters = if (profile.size >= 2) gain else 0.0,
            elevationLossMeters = if (profile.size >= 2) loss else null,
            steps = null,   // read again from Health Connect for the new times
        )
    }

    /** Kilometre splits (moving time per km), the last part when it's at least 50 m. */
    private fun splits(pts: List<RecordingTrace.Point>): List<ActivitySplit> {
        val out = mutableListOf<ActivitySplit>()
        var nextKm = 1000.0; var lastM = 0.0
        pts.zipWithNext { p, q ->
            while (q.d >= nextKm && q.d > p.d) {
                val m = p.m + (q.m - p.m) * (nextKm - p.d) / (q.d - p.d)
                out.add(ActivitySplit(1000.0, Math.round(m - lastM).toInt()))
                lastM = m
                nextKm += 1000
            }
        }
        val last = pts.lastOrNull()
        if (last != null && last.d - (nextKm - 1000) >= 50) out.add(ActivitySplit(last.d - (nextKm - 1000), Math.round(last.m - lastM).toInt()))
        return out
    }

    private fun downsample(points: List<ElevationSample>, limit: Int = 300): List<ElevationSample>? {
        if (points.size < 2) return null
        if (points.size <= limit) return points
        val step = (points.size - 1).toDouble() / (limit - 1)
        return (0 until limit).map { points[Math.round(it * step).toInt()] }
    }
}

/** Suggestions kept on the phone, per user, for a week. */
object ActivitySuggestionStore {
    private data class SavedFile(val items: List<ActivitySuggestion>)

    private val _byClientId = MutableStateFlow<Map<String, ActivitySuggestion>>(emptyMap())
    val byClientId: StateFlow<Map<String, ActivitySuggestion>> = _byClientId
    private var loadedUser: String? = null

    private fun file(user: String) = "activity-suggestions-$user.json"

    private fun load() {
        val user = com.vasilisneo.trackstar.data.auth.AuthTokenHolder.userId ?: "anon"
        if (loadedUser == user) return
        loadedUser = user
        val weekAgo = System.currentTimeMillis() - 7 * 86_400_000L
        _byClientId.value = DraftStore.read(file(user), SavedFile::class.java)?.items.orEmpty()
            .filter { it.createdAt > weekAgo }.associateBy { it.clientId }
    }

    fun suggestion(clientId: String): ActivitySuggestion? { load(); return _byClientId.value[clientId] }

    fun add(s: ActivitySuggestion) { load(); _byClientId.value = _byClientId.value + (s.clientId to s); persist() }

    fun remove(clientId: String) { load(); _byClientId.value = _byClientId.value - clientId; persist() }

    private fun persist() {
        val user = loadedUser ?: return
        DraftStore.write(file(user), SavedFile(_byClientId.value.values.toList()))
    }
}

package com.vasilisneo.trackstar.wear.data

// Records a run, walk or ride on the watch (GPS route, distance, moving time, pace, elevation), or a
// session on an indoor machine (no GPS; on a treadmill Health Services measures the distance), or a
// day on the slopes (runs and lifts from the altitude, SlopeAnalyzer), with pause and resume. A
// Health Services exercise runs alongside (heart rate, calories, keeps the app going). When saved,
// the activity goes to the phone, which stores it like one recorded there.
// iOS: TrackstarWatch Watch App/ActivityRecorder.swift.

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.gson.Gson
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs

object ActivityRecorder {
    enum class State { Idle, Recording, Paused }

    var state by mutableStateOf(State.Idle)
        private set
    var kind by mutableStateOf<RecordKind?>(null)
        private set
    var gpsDistance by mutableStateOf(0.0)
        private set
    var currentPaceSecondsPerKm by mutableStateOf<Double?>(null)
        private set
    var hasFix by mutableStateOf(false)
        private set
    // On the slopes.
    var slopePhase by mutableStateOf(SlopeAnalyzer.Phase.Waiting)
        private set
    var slopeStats by mutableStateOf<SlopeStats?>(null)
        private set
    var currentSpeedKmh by mutableStateOf(0.0)
        private set
    /** Moving time before the current stretch, and when the stretch began (null while paused). */
    var accumulatedMovingMs by mutableStateOf(0L)
        private set
    var segmentStartMs by mutableStateOf<Long?>(null)
        private set

    private lateinit var app: Context
    private var callback: LocationCallback? = null
    /** The saved activity's id, fixed at Start (also how the phone's controls name this recording). */
    private var clientId = UUID.randomUUID().toString()
    private var startedAtMs: Long? = null
    private val route = ArrayList<Location>()
    private var previous: Location? = null
    private val recentWindow = ArrayDeque<Location>()
    private var elevationGain = 0.0
    private var elevationLoss = 0.0
    private var lastAltitude: Double? = null
    private val profile = ArrayList<Pair<Double, Double>>()
    private val splits = ArrayList<Pair<Double, Int>>()
    private var lastSplitDistance = 0.0
    private var lastSplitSeconds = 0
    private var slopeAnalyzer = SlopeAnalyzer()
    private var sensorManager: SensorManager? = null
    private var baroAltitude: Double? = null
    private var baroBase: Double? = null

    private val barometer = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            baroAltitude = SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, event.values[0]).toDouble()
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    fun init(context: Context) { app = context.applicationContext }

    val isActive: Boolean get() = state != State.Idle

    /** Moving time so far (pauses not counted). */
    fun movingSeconds(nowMs: Long = System.currentTimeMillis()): Int =
        ((accumulatedMovingMs + (segmentStartMs?.let { nowMs - it } ?: 0L)) / 1000).toInt()

    /** GPS distance, or Health Services' when the GPS hasn't measured anything (no fix yet) and indoors. */
    val distanceMeters: Double get() {
        val kind = kind ?: return 0.0
        if (!kind.measuresDistance) return 0.0
        // On the slopes the distance is downhill only; lifts are just counted.
        if (kind.isSlope) return slopeStats?.runs?.sumOf { it.distanceMeters } ?: 0.0
        return if (gpsDistance > 0) gpsDistance else WorkoutManager.distanceMeters
    }

    private fun hasLocationPermission() =
        ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Starts the GPS up front so the fix is ready by the time Start is tapped (not indoors). */
    fun prepare(kind: RecordKind) {
        if (kind.indoor || WorkoutManager.demo) return
        startLocation()
    }

    /** Stops the GPS when leaving the start screen without recording. */
    fun stopPreparing() {
        if (state != State.Idle || WorkoutManager.demo) return
        stopLocation()
        hasFix = false
    }

    @SuppressLint("MissingPermission")
    private fun startLocation() {
        if (callback != null || !hasLocationPermission()) return
        val cb = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) { result.locations.forEach { add(it) } }
        }
        callback = cb
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000).setMinUpdateIntervalMillis(1_000).build()
        runCatching { LocationServices.getFusedLocationProviderClient(app).requestLocationUpdates(request, cb, Looper.getMainLooper()) }
    }

    private fun stopLocation() {
        callback?.let { runCatching { LocationServices.getFusedLocationProviderClient(app).removeLocationUpdates(it) } }
        callback = null
    }

    fun start(kind: RecordKind) {
        if (state != State.Idle) return
        reset()
        this.kind = kind
        clientId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        startedAtMs = now
        segmentStartMs = now
        state = State.Recording
        if (kind.indoor) stopLocation() else startLocation()
        if (kind.isSlope) {
            // The barometer is steadier than GPS altitude for telling runs from lifts.
            sensorManager = app.getSystemService(SensorManager::class.java)
            sensorManager?.getDefaultSensor(Sensor.TYPE_PRESSURE)?.let {
                sensorManager?.registerListener(barometer, it, SensorManager.SENSOR_DELAY_NORMAL)
            }
        }
        WorkoutManager.start(app, now, kind.exerciseType, outdoor = !kind.indoor)
        LiveMirror.watchRecordingChanged()
    }

    fun pause() {
        if (state != State.Recording) return
        segmentStartMs?.let { accumulatedMovingMs += System.currentTimeMillis() - it }
        segmentStartMs = null
        previous = null
        recentWindow.clear()
        currentPaceSecondsPerKm = null
        state = State.Paused
        WorkoutManager.pause()
        LiveMirror.watchRecordingChanged()
    }

    fun resume() {
        if (state != State.Paused) return
        segmentStartMs = System.currentTimeMillis()
        state = State.Recording
        WorkoutManager.resume()
        LiveMirror.watchRecordingChanged()
    }

    /** Ends the recording: sends it to the phone (keep), or throws it away. */
    fun finish(keep: Boolean) {
        if (state == State.Idle) return
        if (state == State.Recording) pause()
        stopLocation()
        sensorManager?.unregisterListener(barometer)
        sensorManager = null
        val summary = if (keep) payload(System.currentTimeMillis()) else null
        WorkoutManager.end(keep)
        summary?.let { PhoneLink.sendFinishedActivity(it) }
        state = State.Idle
        kind = null
        hasFix = false
        LiveMirror.watchRecordingChanged()
    }

    private fun reset() {
        accumulatedMovingMs = 0; segmentStartMs = null
        route.clear(); previous = null; recentWindow.clear()
        gpsDistance = 0.0; currentPaceSecondsPerKm = null
        elevationGain = 0.0; elevationLoss = 0.0; lastAltitude = null
        profile.clear(); splits.clear(); lastSplitDistance = 0.0; lastSplitSeconds = 0
        slopeAnalyzer = SlopeAnalyzer(); slopeStats = null; slopePhase = SlopeAnalyzer.Phase.Waiting
        currentSpeedKmh = 0.0; baroAltitude = null; baroBase = null
    }

    /** A run in progress for simulator screenshots. */
    fun seedDemo(kind: RecordKind, paused: Boolean) {
        reset()
        this.kind = kind
        startedAtMs = System.currentTimeMillis() - 1_530_000
        accumulatedMovingMs = 1_472_000
        segmentStartMs = if (paused) null else System.currentTimeMillis()
        gpsDistance = 5_240.0
        currentPaceSecondsPerKm = if (paused) null else 296.0
        hasFix = true
        state = if (paused) State.Paused else State.Recording
        WorkoutManager.heartRate = 152.0
    }

    /** A day on the slopes in progress for simulator screenshots. */
    fun seedSlopesDemo(kind: RecordKind) {
        seedDemo(kind, paused = false)
        accumulatedMovingMs = 9_420_000
        slopeStats = SlopeStats(runCount = 7, liftCount = 7, verticalMeters = 2_340.0, topSpeedKmh = 58.4,
            liftSeconds = 3_100, runs = emptyList())
        slopePhase = SlopeAnalyzer.Phase.Skiing
        currentSpeedKmh = 41.0
    }

    // MARK: Points

    private fun add(location: Location) {
        if (!location.hasAccuracy() || location.accuracy <= 0 || location.accuracy > 25) return
        if (abs(System.currentTimeMillis() - location.time) > 10_000) return
        hasFix = true
        if (state != State.Recording) return
        // Standing still: the GPS's own speed says so (the position still wanders a few meters).
        if (location.hasSpeed() && location.hasSpeedAccuracy() && location.speedAccuracyMetersPerSecond < 2 &&
            location.speed < 0.5) return
        previous?.let { prev ->
            val step = location.distanceTo(prev).toDouble()
            val dt = (location.time - prev.time) / 1000.0
            if (dt <= 0) return
            // Reject jumps faster than a sprinter / a fast ride / a fast descent.
            val maxSpeed = if (kind?.isSlope == true) 45.0 else if (kind?.type == "ride") 30.0 else 12.0
            if (step / dt > maxSpeed) return
            // Only a move bigger than the GPS's margin counts; smaller ones (drift while sitting)
            // build up from the last counted point until they're real.
            if (step < maxOf(4.0, minOf(location.accuracy.toDouble(), 15.0))) return
            gpsDistance += step
        }
        previous = location
        route.add(location)
        if (kind?.isSlope == true) addSlopeSample(location)

        if (location.hasAltitude() && location.hasVerticalAccuracy() && location.verticalAccuracyMeters <= 20) {
            val last = lastAltitude
            if (last != null) {
                val delta = location.altitude - last
                // Only count real climbs, not altitude noise.
                if (abs(delta) >= 2) {
                    if (delta > 0) elevationGain += delta else elevationLoss -= delta
                    lastAltitude = location.altitude
                }
            } else lastAltitude = location.altitude
            profile.add(gpsDistance to location.altitude)
        }

        // Pace over the last ~30 seconds.
        recentWindow.addLast(location)
        while (recentWindow.isNotEmpty() && (location.time - recentWindow.first().time) > 30_000) recentWindow.removeFirst()
        if (recentWindow.size > 2) {
            var meters = 0.0
            recentWindow.zipWithNext { a, b -> meters += b.distanceTo(a) }
            val seconds = (location.time - recentWindow.first().time) / 1000.0
            currentPaceSecondsPerKm = if (meters >= 20) seconds / (meters / 1000) else null
        }

        val moving = movingSeconds()
        while (gpsDistance - lastSplitDistance >= 1000) {
            splits.add(1000.0 to (moving - lastSplitSeconds))
            lastSplitDistance += 1000
            lastSplitSeconds = moving
        }
    }

    private fun addSlopeSample(location: Location) {
        val altitude: Double = baroAltitude?.let { baro ->
            if (baroBase == null) baroBase = location.altitude - baro
            (baroBase ?: 0.0) + baro
        } ?: run {
            if (!location.hasVerticalAccuracy() || location.verticalAccuracyMeters > 20) return
            location.altitude
        }
        val speed = if (location.hasSpeed() && location.hasSpeedAccuracy() && location.speedAccuracyMetersPerSecond < 3)
            location.speed.toDouble() else null
        slopeAnalyzer.add(SlopeSample(location.time, altitude, gpsDistance, speed, route.size - 1))
        slopeStats = slopeAnalyzer.stats
        slopePhase = slopeAnalyzer.phase
        currentSpeedKmh = (speed ?: slopeAnalyzer.recentSpeed) * 3.6
    }

    // MARK: To the phone

    private fun payload(endMs: Long): JSONObject? {
        val startedAtMs = startedAtMs ?: return null
        val kind = kind ?: return null
        val moving = movingSeconds()
        val allSplits = ArrayList(splits)
        val remainder = distanceMeters - lastSplitDistance
        if (remainder >= 50) allSplits.add(remainder to (moving - lastSplitSeconds))
        // A point every ~5 m keeps the item small without changing the map.
        val coords = JSONArray()
        val keptIndex = ArrayList<Int>()   // route index → index in coords
        var lastKept: Location? = null
        var kept = 0
        for (p in route) {
            if (lastKept == null || p.distanceTo(lastKept) >= 5) {
                coords.put(JSONArray().put(p.latitude).put(p.longitude))
                lastKept = p
                kept++
            }
            keptIndex.add(kept - 1)
        }
        val out = JSONObject()
            .put("clientId", clientId)
            .put("type", kind.type)
            .put("indoor", kind.indoor)
            .put("startedAt", startedAtMs / 1000.0)
            .put("endedAt", endMs / 1000.0)
            .put("movingSeconds", moving)
            .put("distance", distanceMeters)
            .put("elevationGain", elevationGain)
            .put("elevationLoss", elevationLoss)
            .put("coords", coords)
            .put("splits", JSONArray(allSplits.map { JSONArray().put(it.first).put(it.second.toDouble()) }))
            .put("profile", if (kind.isSlope) JSONArray() else JSONArray(downsample(profile).map { JSONArray().put(it.first).put(it.second) }))
        if (kind.isSlope) {
            val stats = slopeAnalyzer.stats
            val runs = stats.runs.map { run ->
                run.copy(
                    startIndex = keptIndex.getOrNull(run.startIndex) ?: 0,
                    endIndex = keptIndex.getOrNull(run.endIndex) ?: maxOf(0, kept - 1),
                )
            }
            out.put("slopes", Gson().toJson(stats.copy(runs = runs)))
            out.put("splits", JSONArray())
        }
        return out
    }

    /** The recording so far for the phone's card (LiveMirror); empty when there's none. */
    fun livePayload(): JSONObject {
        val kind = kind
        if (state == State.Idle || kind == null) return JSONObject()
        val p = JSONObject()
            .put("id", clientId)
            .put("type", kind.type)
            .put("indoor", kind.indoor)
            .put("title", kind.title)
            .put("paused", state == State.Paused)
            .put("movingBase", accumulatedMovingMs / 1000.0)
            .put("distance", distanceMeters)
            .put("speed", currentSpeedKmh)
            .put("heartRate", WorkoutManager.heartRate)
            .put("calories", WorkoutManager.activeCalories)
            .put("runs", slopeStats?.runCount ?: 0)
            .put("vertical", slopeStats?.verticalMeters ?: 0.0)
            .put("topSpeed", slopeStats?.topSpeedKmh ?: 0.0)
            .put("slope", kind.isSlope)
            .put("usesPace", kind.usesPace)
            .put("measuresDistance", kind.measuresDistance)
            .put("updatedAt", System.currentTimeMillis() / 1000.0)
        segmentStartMs?.let { p.put("segmentStart", it / 1000.0) }
        // Indoors there's no GPS pace: the average so far.
        (if (kind.indoor) averagePace else currentPaceSecondsPerKm)?.let { p.put("pace", it) }
        if (!kind.usesPace && !kind.isSlope) {
            val seconds = movingSeconds()
            p.put("speed", if (seconds > 0) distanceMeters / 1000 / (seconds / 3600.0) else 0.0)
        }
        return p
    }

    val averagePace: Double? get() {
        if (distanceMeters < 50) return null
        return movingSeconds() / (distanceMeters / 1000)
    }

    /** Pause, resume, save or discard sent from the phone. False when it isn't this recording. */
    fun handleFromPhone(action: String, id: String): Boolean {
        if (state == State.Idle || id != clientId) return false
        when (action) {
            "pause" -> pause()
            "resume" -> resume()
            "save", "discard" -> finish(keep = action == "save")
            else -> return false
        }
        return true
    }

    /** At most ~200 profile points. */
    private fun downsample(points: List<Pair<Double, Double>>): List<Pair<Double, Double>> {
        if (points.size <= 200) return points
        val stride = points.size / 200.0
        return (0 until 200).map { points[(it * stride).toInt()] }
    }
}

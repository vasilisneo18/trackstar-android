package com.vasilisneo.trackstar.data.activity

// Records a run / walk / ride (or a day on the slopes) with GPS. Lives as a singleton so the screen
// can come and go; a foreground service (ActivityRecordingService) keeps location flowing with the
// screen off and shows the ongoing notification. Distance only counts while recording — pausing and
// resuming starts a new segment. Noisy fixes (poor accuracy, stale, impossible jumps) are dropped.
// Slopes: altitude from the barometer when the phone has one (much steadier than GPS altitude),
// fed to SlopeAnalyzer to split runs and lifts. Mirrors iOS's ViewModel/ActivityRecorder.swift.

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Looper
import androidx.core.content.ContextCompat
import android.Manifest
import android.os.Build
import android.content.pm.PackageManager
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.model.LatLng
import com.vasilisneo.trackstar.data.api.ActivitySplit
import com.vasilisneo.trackstar.data.api.RecordedActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlin.math.abs

object ActivityRecorder {
    enum class State { Idle, Recording, Paused, Finished }

    /** Everything the recorder screen shows, as one snapshot. */
    data class Snapshot(
        val type: ActivityType = ActivityType.Run,
        val state: State = State.Idle,
        val hasGoodSignal: Boolean = false,
        val lastLocation: LatLng? = null,
        /** The way I'm going from GPS (degrees from north) while moving; null when it isn't known. */
        val course: Float? = null,
        val route: List<LatLng> = emptyList(),
        val distanceMeters: Double = 0.0,
        val movingSeconds: Int = 0,
        val elevationGainMeters: Double = 0.0,
        val elevationLossMeters: Double = 0.0,
        /** Current altitude (barometer-steadied when available), for the hike recorder. */
        val currentAltitude: Double? = null,
        val currentPaceSecondsPerKm: Double? = null,
        val currentSpeedKmh: Double = 0.0,
        val splits: List<ActivitySplit> = emptyList(),
        // Slopes
        val slopePhase: SlopeAnalyzer.Phase = SlopeAnalyzer.Phase.Waiting,
        val slopeRuns: Int = 0,
        val slopeVerticalMeters: Double = 0.0,
        val slopeTopSpeedKmh: Double = 0.0,
        val startedAtMs: Long? = null,
        /** Brought back after the app was closed mid-recording (it comes back paused). */
        val recovered: Boolean = false,
        /** Cardio (from the Cardio card): a machine indoors, no GPS. */
        val indoor: Boolean = false,
        /** Indoors: steps counted so far, and the cadence (steps per minute) of the last few seconds. */
        val steps: Int = 0,
        val cadence: Double? = null,
    ) {
        /** A treadmill takes distance and pace from the step counter, an elliptical or stair climber
         *  just steps; a bike or rower only time (the distance is typed in after). */
        val isIndoor: Boolean get() = type.isMachine || (indoor && type in ActivityType.cardio)
        val usesStepCounter: Boolean get() = isIndoor && type.indoorCountsSteps
    }

    private val _snapshot = MutableStateFlow(Snapshot())
    val snapshot: StateFlow<Snapshot> = _snapshot

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var timerJob: Job? = null
    private var appContext: Context? = null
    private var callback: LocationCallback? = null

    private var startedAtMs: Long? = null
    private var segmentStartMs: Long? = null
    private var accumulatedMovingMs = 0L
    private var previousInSegment: Location? = null
    private val recentWindow = ArrayDeque<Pair<Long, Double>>()
    private var smoothedAltitude: Double? = null
    private val profile = ArrayList<com.vasilisneo.trackstar.data.api.ElevationSample>()
    // The timeline, per route point (seconds since the start, moving seconds, distance, altitude),
    // and every GPS speed reading — so a finished activity can be cut or split (ActivityAnalyzer).
    private val pointT = ArrayList<Double>()
    private val pointMoving = ArrayList<Double>()
    private val pointDistance = ArrayList<Double>()
    private val pointAlt = ArrayList<Double>()
    private val speedTrace = ArrayList<RecordingTrace.Speed>()
    private var lastSplitDistance = 0.0
    private var lastSplitSeconds = 0
    private var totalDistance = 0.0
    private var slopeAnalyzer = SlopeAnalyzer()
    private var baroAltitude: Double? = null
    private var baroBase: Double? = null
    private var sensorManager: SensorManager? = null
    // The step sensor counts since boot; the recording's steps are the rise from the first reading.
    private var stepBase: Float? = null
    private var stepLatest: Float? = null
    // Indoors, only steps while recording count: the stretches before a pause, plus this stretch.
    private var indoorStepsBefore = 0
    private var segmentStepBase: Float? = null
    private val cadenceWindow = ArrayDeque<Pair<Long, Int>>()
    private val stepListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val total = event.values[0]
            if (stepBase == null) stepBase = total
            stepLatest = total
            val s = _snapshot.value
            if (s.usesStepCounter && s.state == State.Recording) {
                val base = segmentStepBase ?: total.also { segmentStepBase = it }
                indoorSteps(indoorStepsBefore + (total - base).toInt())
            }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }
    private val pressureListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            baroAltitude = SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, event.values[0]).toDouble()
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    private fun update(block: Snapshot.() -> Snapshot) { _snapshot.value = _snapshot.value.block() }

    fun setType(type: ActivityType) { if (_snapshot.value.state == State.Idle) update { copy(type = type) } }

    // MARK: Lifecycle

    /** Cardio: a machine indoors — no GPS; the step counter starts with the recording. */
    fun prepareIndoor(context: Context, type: ActivityType) {
        appContext = context.applicationContext
        if (_snapshot.value.state == State.Idle || _snapshot.value.state == State.Finished) {
            reset(type)
            update { copy(indoor = true) }
            stopLocation()
        }
    }

    private fun stopLocation() {
        val ctx = appContext ?: return
        callback?.let { LocationServices.getFusedLocationProviderClient(ctx).removeLocationUpdates(it) }
        callback = null
    }

    /** Starts GPS so the user sees signal before tapping Start (permission must already be granted). */
    @SuppressLint("MissingPermission")
    fun prepare(context: Context, type: ActivityType) {
        appContext = context.applicationContext
        if (_snapshot.value.state == State.Idle || _snapshot.value.state == State.Finished) {
            reset(type)
        }
        if (_snapshot.value.isIndoor) return
        if (callback != null) return
        val client = LocationServices.getFusedLocationProviderClient(context)
        // Every fix, even standing still: a distance filter here held back the better fixes that
        // follow a rough first one, so the badge sat on "Finding GPS…" until you walked off.
        // handle() already ignores moves under 2 m.
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
            .setMinUpdateDistanceMeters(0f)
            .setWaitForAccurateLocation(false)
            .build()
        val cb = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach { handle(it) }
            }
        }
        callback = cb
        runCatching { client.requestLocationUpdates(request, cb, Looper.getMainLooper()) }
    }

    fun start() {
        val ctx = appContext ?: return
        if (_snapshot.value.state != State.Idle) return
        val now = System.currentTimeMillis()
        startedAtMs = now
        segmentStartMs = now
        update { copy(state = State.Recording, startedAtMs = now) }
        startSensors(ctx)
        saveDraft()
    }

    /** The foreground service, barometer, step sensor and timer — for a new or a recovered recording. */
    private fun startSensors(ctx: Context) {
        // No forced sign-out until it's saved or discarded (cancel), or it'd be lost.
        com.vasilisneo.trackstar.data.auth.SignOutGuard.hold(this)
        val s = _snapshot.value
        if (s.isIndoor) {
            // The same service as a health one, for the notification and to keep counting with the
            // screen off. Without it (physical activity not allowed, Android 14+) the step sensor still
            // counts in hardware and the time comes from the clock, so both catch up when the app is
            // back; the draft covers the app being closed.
            if (ActivityRecordingService.canRunIndoors(ctx))
                ContextCompat.startForegroundService(ctx, Intent(ctx, ActivityRecordingService::class.java))
            if (s.usesStepCounter) startStepCounter(ctx)
            startTimer()
            return
        }
        ContextCompat.startForegroundService(ctx, Intent(ctx, ActivityRecordingService::class.java))
        // Slopes need the barometer for runs vs lifts; hikes for a steady climb / descent.
        if (s.type.isSlope || s.type == ActivityType.Hike) startBarometer(ctx)
        if (s.type.countsSteps) startStepCounter(ctx)
        startTimer()
    }

    fun pause() {
        if (_snapshot.value.state != State.Recording) return
        segmentStartMs?.let { accumulatedMovingMs += System.currentTimeMillis() - it }
        segmentStartMs = null
        previousInSegment = null
        recentWindow.clear()
        // Indoors: this stretch's steps go into the total; steps while paused don't count.
        indoorStepsBefore = _snapshot.value.steps
        segmentStepBase = null
        cadenceWindow.clear()
        update { copy(state = State.Paused, currentPaceSecondsPerKm = null, currentSpeedKmh = 0.0, cadence = null) }
        tick()
        saveDraft()
    }

    fun resume() {
        if (_snapshot.value.state != State.Paused) return
        segmentStartMs = System.currentTimeMillis()
        // The step sensor kept counting while paused: the new stretch starts from its latest count.
        segmentStepBase = stepLatest
        update { copy(state = State.Recording) }
    }

    /** Stops recording and returns the finished activity (null if nothing was recorded). */
    fun finish(): RecordedActivity? {
        if (_snapshot.value.state == State.Recording) pause()
        stopEverything()
        val started = startedAtMs ?: return null.also { update { copy(state = State.Finished) } }
        val s = _snapshot.value
        val end = System.currentTimeMillis()
        val allSplits = s.splits.toMutableList()
        val remainder = s.distanceMeters - lastSplitDistance
        if (remainder >= 50) allSplits.add(ActivitySplit(remainder, s.movingSeconds - lastSplitSeconds))
        val slopes = if (s.type.isSlope) slopeAnalyzer.stats else null
        val steps = if (s.isIndoor) s.steps.takeIf { s.usesStepCounter && it > 0 }
            else stepBase?.let { base -> stepLatest?.let { (it - base).toInt() } }?.takeIf { it > 0 }
        update { copy(state = State.Finished) }
        return RecordedActivity(
            clientId = UUID.randomUUID().toString(),
            type = s.type.raw,
            date = Instant.ofEpochMilli(started).atZone(ZoneId.systemDefault()).toLocalDate().toString(),
            startedAt = started,
            endedAt = end,
            movingSeconds = s.movingSeconds,
            elapsedSeconds = ((end - started) / 1000).toInt(),
            distanceMeters = slopes?.runs?.sumOf { it.distanceMeters } ?: s.distanceMeters,
            elevationGainMeters = s.elevationGainMeters,
            elevationLossMeters = if (s.type.isSlope) null else s.elevationLossMeters,
            elevationProfile = if (s.type.isSlope) null else downsample(profile),
            polyline = Polyline.encode(s.route),
            splits = if (s.type.isSlope) emptyList() else allSplits,
            slopes = slopes,
            steps = steps,
            indoor = if (s.isIndoor) true else null,
        )
    }

    /** Abandons the recording (or stops GPS if never started). Also called once a finished
     *  activity is saved, to let a held-off sign-out go ahead. */
    fun cancel() {
        stopEverything()
        reset(_snapshot.value.type)
        com.vasilisneo.trackstar.data.local.DraftStore.delete(com.vasilisneo.trackstar.data.local.DraftStore.ACTIVITY)
        com.vasilisneo.trackstar.data.auth.SignOutGuard.release(this)
    }

    private fun reset(type: ActivityType) {
        startedAtMs = null; segmentStartMs = null; accumulatedMovingMs = 0
        previousInSegment = null; recentWindow.clear(); smoothedAltitude = null; profile.clear()
        pointT.clear(); pointMoving.clear(); pointDistance.clear(); pointAlt.clear(); speedTrace.clear()
        lastSplitDistance = 0.0; lastSplitSeconds = 0; totalDistance = 0.0
        slopeAnalyzer = SlopeAnalyzer(); baroAltitude = null; baroBase = null
        stepBase = null; stepLatest = null
        indoorStepsBefore = 0; segmentStepBase = null; cadenceWindow.clear()
        _snapshot.value = Snapshot(type = type, lastLocation = _snapshot.value.lastLocation,
            hasGoodSignal = _snapshot.value.hasGoodSignal)
    }

    private fun stopEverything() {
        timerJob?.cancel(); timerJob = null
        appContext?.let { ctx ->
            callback?.let { LocationServices.getFusedLocationProviderClient(ctx).removeLocationUpdates(it) }
            ctx.stopService(Intent(ctx, ActivityRecordingService::class.java))
        }
        callback = null
        sensorManager?.unregisterListener(pressureListener)
        sensorManager?.unregisterListener(stepListener)
        sensorManager = null
    }

    private fun startBarometer(ctx: Context) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val sensor = sm.getDefaultSensor(Sensor.TYPE_PRESSURE) ?: return
        sensorManager = sm
        sm.registerListener(pressureListener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    }

    /** Counts steps during the recording (needs ACTIVITY_RECOGNITION on Android 10+; no sensor or no
     *  permission just leaves steps out, and the detail falls back to Health Connect). */
    private fun startStepCounter(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 29 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACTIVITY_RECOGNITION) !=
            PackageManager.PERMISSION_GRANTED) return
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return
        sensorManager = sm
        sm.registerListener(stepListener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    }

    /** Indoors: the step count so far — and on a treadmill the distance (a rough step length; the
     *  treadmill's own reading can replace it afterwards), pace and splits. */
    private fun indoorSteps(steps: Int) {
        val now = System.currentTimeMillis()
        cadenceWindow.addLast(now to steps)
        while (cadenceWindow.isNotEmpty() && now - cadenceWindow.first().first > 15_000) cadenceWindow.removeFirst()
        val first = cadenceWindow.first()
        val dt = (now - first.first) / 1000.0
        val cadence = if (dt >= 5) (steps - first.second) / dt * 60 else _snapshot.value.cadence
        update { copy(steps = steps, cadence = cadence) }
        val type = _snapshot.value.type
        if (!type.indoorDistanceFromSteps) return
        update { copy(distanceMeters = steps * (if (type == ActivityType.Run) 1.0 else 0.75)) }
        updatePace(now)
        updateSplits()
    }

    // MARK: Timer

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive) { tick(); delay(1000) }
        }
    }

    private fun tick() {
        var moving = accumulatedMovingMs
        segmentStartMs?.let { moving += System.currentTimeMillis() - it }
        update { copy(movingSeconds = (moving / 1000).toInt()) }
        if (_snapshot.value.state == State.Recording && System.currentTimeMillis() - lastDraftSaveMs >= 10_000) saveDraft()
    }

    // MARK: Location processing

    private fun handle(location: Location) {
        val accurate = location.hasAccuracy() && location.accuracy <= 25f
        val point = LatLng(location.latitude, location.longitude)
        // The GPS course when moving (right even with the phone in a pocket); the map falls back to the compass.
        val course = location.bearing.takeIf {
            location.hasBearing() && location.hasSpeed() && location.speed > 1.5f &&
                (!location.hasBearingAccuracy() || location.bearingAccuracyDegrees < 30f)
        }
        update { copy(lastLocation = point, hasGoodSignal = accurate, course = course) }
        val s = _snapshot.value
        if (s.state != State.Recording || !accurate) return
        if (abs(System.currentTimeMillis() - location.time) > 10_000) return
        recordSpeed(location)

        val prev = previousInSegment
        if (prev != null) {
            val delta = location.distanceTo(prev).toDouble()
            val dt = (location.time - prev.time) / 1000.0
            if (dt <= 0) return
            // Reject teleports: faster than a sprinter on foot / a fast descent on a bike / a racer.
            val maxSpeed = if (s.type.isSlope) 45.0 else if (s.type == ActivityType.Ride) 30.0 else 12.0
            if (delta / dt > maxSpeed) return
            if (delta < 2) return
            if (s.type.isSlope) {
                totalDistance += delta
            } else {
                update { copy(distanceMeters = distanceMeters + delta) }
                updatePace(location.time)
                updateSplits()
            }
        }
        updateElevation(location)
        previousInSegment = location
        update { copy(route = route + point) }
        startedAtMs?.let { started ->
            pointT.add((location.time - started) / 1000.0)
            pointMoving.add(movingMsAt(location.time) / 1000.0)
            pointDistance.add(_snapshot.value.distanceMeters)
            pointAlt.add(smoothedAltitude ?: if (location.hasAltitude()) location.altitude else 0.0)
        }
        if (s.type.isSlope) addSlopeSample(location)
    }

    private fun movingMsAt(timeMs: Long): Long = accumulatedMovingMs + (segmentStartMs?.let { maxOf(0L, timeMs - it) } ?: 0L)

    /** A GPS speed reading, every 3 s or so, when the phone trusts it. */
    private fun recordSpeed(location: Location) {
        val started = startedAtMs ?: return
        if (!location.hasSpeed() || (location.hasSpeedAccuracy() && location.speedAccuracyMetersPerSecond >= 5f)) return
        val t = (location.time - started) / 1000.0
        speedTrace.lastOrNull()?.let { if (t - it.t < 3) return }
        speedTrace.add(RecordingTrace.Speed(t, location.speed.toDouble()))
    }

    /** The recording's timeline, for cutting off a drive or splitting a walk from a run afterwards
     *  (null when it can't be lined up with the route, e.g. a treadmill or a day on the slopes).
     *  Call after finish(), before cancel(). */
    fun makeTrace(): RecordingTrace? {
        val s = _snapshot.value
        val started = startedAtMs ?: return null
        if (s.isIndoor || s.type.isSlope || s.route.size < 10) return null
        val n = s.route.size
        if (pointT.size != n || pointMoving.size != n || pointDistance.size != n || pointAlt.size != n) return null
        return RecordingTrace(started, (0 until n).map { RecordingTrace.Point(pointT[it], pointMoving[it], pointDistance[it], pointAlt[it]) },
            speedTrace.toList(), profile.toList())
    }

    private fun updatePace(timeMs: Long) {
        val d = _snapshot.value.distanceMeters
        recentWindow.addLast(timeMs to d)
        while (recentWindow.isNotEmpty() && timeMs - recentWindow.first().first > 30_000) recentWindow.removeFirst()
        val first = recentWindow.firstOrNull() ?: return
        val dd = d - first.second
        val t = (timeMs - first.first) / 1000.0
        val pace = if (dd > 10 && t > 5) t / (dd / 1000) else null
        update { copy(currentPaceSecondsPerKm = pace, currentSpeedKmh = pace?.let { 3600 / it } ?: 0.0) }
    }

    private fun updateSplits() {
        tick()
        val s = _snapshot.value
        val splits = s.splits.toMutableList()
        while (s.distanceMeters - lastSplitDistance >= 1000) {
            splits.add(ActivitySplit(1000.0, s.movingSeconds - lastSplitSeconds))
            lastSplitDistance += 1000
            lastSplitSeconds = s.movingSeconds
        }
        if (splits.size != s.splits.size) update { copy(splits = splits) }
    }

    /** Sums climbs and descents from a smoothed altitude so noise doesn't inflate the totals. Uses the
     *  barometer (anchored to GPS altitude) when it runs — far steadier than GPS altitude. */
    private fun updateElevation(location: Location) {
        val gpsOk = location.hasAltitude() && (!location.hasVerticalAccuracy() || location.verticalAccuracyMeters <= 15f)
        val baro = baroAltitude
        val raw = if (baro != null) {
            if (baroBase == null) { if (!gpsOk) return; baroBase = location.altitude - baro }
            (baroBase ?: 0.0) + baro
        } else {
            if (!gpsOk) return
            location.altitude
        }
        val smoothed = smoothedAltitude ?: run {
            smoothedAltitude = raw
            update { copy(currentAltitude = raw) }
            addProfilePoint(raw)
            return
        }
        val next = smoothed * 0.8 + raw * 0.2
        update {
            if (next > smoothed) copy(elevationGainMeters = elevationGainMeters + (next - smoothed), currentAltitude = next)
            else copy(elevationLossMeters = elevationLossMeters + (smoothed - next), currentAltitude = next)
        }
        smoothedAltitude = next
        addProfilePoint(next)
    }

    /** A profile point every ~10 m of distance (slopes keep their own analysis). */
    private fun addProfilePoint(altitude: Double) {
        val s = _snapshot.value
        if (s.type.isSlope) return
        val last = profile.lastOrNull()
        if (last != null && s.distanceMeters - last.d < 10) return
        profile.add(com.vasilisneo.trackstar.data.api.ElevationSample(Math.round(s.distanceMeters * 10) / 10.0, Math.round(altitude * 10) / 10.0))
    }

    /** At most `limit` evenly spread points (keeps the first and last). */
    private fun downsample(points: List<com.vasilisneo.trackstar.data.api.ElevationSample>, limit: Int = 300): List<com.vasilisneo.trackstar.data.api.ElevationSample>? {
        if (points.size < 2) return null
        if (points.size <= limit) return points.toList()
        val step = (points.size - 1).toDouble() / (limit - 1)
        return (0 until limit).map { points[Math.round(it * step).toInt()] }
    }

    private fun addSlopeSample(location: Location) {
        val altitude = baroAltitude?.let { baro ->
            if (baroBase == null && location.hasAltitude()) baroBase = location.altitude - baro
            (baroBase ?: 0.0) + baro
        } ?: smoothedAltitude ?: (if (location.hasAltitude()) location.altitude else return)
        val speed = if (location.hasSpeed() && (!location.hasSpeedAccuracy() || location.speedAccuracyMetersPerSecond < 3f))
            location.speed.toDouble() else null
        val routeIndex = _snapshot.value.route.size - 1
        slopeAnalyzer.add(SlopeSample(location.time, altitude, totalDistance, speed, routeIndex))
        val stats = slopeAnalyzer.stats
        update {
            copy(
                slopePhase = slopeAnalyzer.phase,
                slopeRuns = stats.runCount,
                slopeVerticalMeters = stats.verticalMeters,
                slopeTopSpeedKmh = stats.topSpeedKmh,
                distanceMeters = stats.runs.sumOf { it.distanceMeters },
                currentSpeedKmh = (speed ?: slopeAnalyzer.recentSpeed) * 3.6,
            )
        }
    }

    // MARK: Saved to the phone while recording

    /** The recording so far, saved every ~10 s (and on pause) so it survives the app being closed:
     *  it comes back paused, to resume or finish. Per user; removed on save / discard. iOS: Draft. */
    data class Draft(
        val userId: String,
        val type: String,
        val startedAtMs: Long,
        val movingMs: Long,
        val route: List<DoubleArray>,          // [lat, lon]
        val distanceMeters: Double,
        val elevationGainMeters: Double,
        val elevationLossMeters: Double,
        val smoothedAltitude: Double?,
        val profile: List<com.vasilisneo.trackstar.data.api.ElevationSample>,
        val splits: List<ActivitySplit>,
        val lastSplitDistance: Double,
        val lastSplitSeconds: Int,
        val totalDistance: Double,
        val stepBase: Float?,
        val stepLatest: Float?,
        val slopeSamples: List<SlopeSample>,   // replayed to rebuild the runs / lifts
        val indoor: Boolean? = null,           // Cardio (null in older drafts)
        val indoorSteps: Int? = null,
        val trace: List<DoubleArray>? = null,  // [t, moving, distance, altitude] per route point (null in older drafts)
        val speeds: List<RecordingTrace.Speed>? = null,
    )

    private var lastDraftSaveMs = 0L

    /** A recording the app was closed in the middle of, for the signed-in user. */
    fun savedDraft(): Draft? {
        val userId = com.vasilisneo.trackstar.data.auth.AuthTokenHolder.userId ?: return null
        return com.vasilisneo.trackstar.data.local.DraftStore
            .read(com.vasilisneo.trackstar.data.local.DraftStore.ACTIVITY, Draft::class.java)
            ?.takeIf { it.userId == userId }
    }

    private fun saveDraft() {
        val s = _snapshot.value
        if (s.state != State.Recording && s.state != State.Paused) return
        val started = startedAtMs ?: return
        val userId = com.vasilisneo.trackstar.data.auth.AuthTokenHolder.userId ?: return
        lastDraftSaveMs = System.currentTimeMillis()
        var moving = accumulatedMovingMs
        segmentStartMs?.let { moving += System.currentTimeMillis() - it }
        com.vasilisneo.trackstar.data.local.DraftStore.write(
            com.vasilisneo.trackstar.data.local.DraftStore.ACTIVITY,
            Draft(
                userId = userId, type = s.type.raw, startedAtMs = started, movingMs = moving,
                route = s.route.map { doubleArrayOf(it.latitude, it.longitude) },
                distanceMeters = s.distanceMeters, elevationGainMeters = s.elevationGainMeters,
                elevationLossMeters = s.elevationLossMeters, smoothedAltitude = smoothedAltitude,
                profile = profile.toList(), splits = s.splits, lastSplitDistance = lastSplitDistance,
                lastSplitSeconds = lastSplitSeconds, totalDistance = totalDistance,
                stepBase = stepBase, stepLatest = stepLatest, slopeSamples = slopeAnalyzer.samples.toList(),
                indoor = if (s.isIndoor) true else null, indoorSteps = if (s.isIndoor) s.steps else null,
                trace = pointT.indices.map { doubleArrayOf(pointT[it], pointMoving[it], pointDistance[it], pointAlt[it]) },
                speeds = speedTrace.toList(),
            ),
        )
    }

    /** Brings back a recording the app was closed in the middle of — paused at the last save, so the
     *  time the app was closed isn't counted. GPS restarts, ready to resume (permission must already
     *  be granted). */
    fun restore(context: Context, draft: Draft) {
        if (_snapshot.value.state != State.Idle) return
        val type = ActivityType.of(draft.type)
        if (draft.indoor == true || type.isMachine) prepareIndoor(context, type) else prepare(context, type)
        indoorStepsBefore = draft.indoorSteps ?: 0
        startedAtMs = draft.startedAtMs
        accumulatedMovingMs = draft.movingMs
        segmentStartMs = null
        smoothedAltitude = draft.smoothedAltitude
        profile.clear(); profile.addAll(draft.profile)
        pointT.clear(); pointMoving.clear(); pointDistance.clear(); pointAlt.clear(); speedTrace.clear()
        draft.trace?.takeIf { it.size == draft.route.size }?.forEach {
            pointT.add(it[0]); pointMoving.add(it[1]); pointDistance.add(it[2]); pointAlt.add(it[3])
        }
        draft.speeds?.let { speedTrace.addAll(it) }
        lastSplitDistance = draft.lastSplitDistance
        lastSplitSeconds = draft.lastSplitSeconds
        totalDistance = draft.totalDistance
        // The step sensor counts since boot, so the base still holds (unless the phone restarted).
        stepBase = draft.stepBase
        stepLatest = draft.stepLatest
        slopeAnalyzer = SlopeAnalyzer()
        draft.slopeSamples.forEach { slopeAnalyzer.add(it) }
        val stats = slopeAnalyzer.stats
        update {
            copy(
                state = State.Paused, recovered = true, startedAtMs = draft.startedAtMs,
                route = draft.route.map { LatLng(it[0], it[1]) },
                distanceMeters = if (type.isSlope) stats.runs.sumOf { it.distanceMeters } else draft.distanceMeters,
                elevationGainMeters = draft.elevationGainMeters, elevationLossMeters = draft.elevationLossMeters,
                currentAltitude = draft.smoothedAltitude, splits = draft.splits,
                slopePhase = slopeAnalyzer.phase, slopeRuns = stats.runCount,
                slopeVerticalMeters = stats.verticalMeters, slopeTopSpeedKmh = stats.topSpeedKmh,
                steps = draft.indoorSteps ?: 0,
            )
        }
        tick()
        startSensors(context.applicationContext)
    }
}

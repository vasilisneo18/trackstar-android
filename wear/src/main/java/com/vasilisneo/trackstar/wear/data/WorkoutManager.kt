package com.vasilisneo.trackstar.wear.data

// The Health Services exercise behind a session or recording on the watch: live heart rate,
// calories and (on a treadmill, or before the GPS has a fix) distance, with ExerciseService keeping
// the app running with the screen off for the whole workout. Without the permissions the session
// still runs on the watch — just without heart rate or calories.
// iOS: TrackstarWatch Watch App/WorkoutManager.swift.

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.health.services.client.ExerciseUpdateCallback
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.ExerciseConfig
import androidx.health.services.client.data.ExerciseLapSummary
import androidx.health.services.client.data.ExerciseTrackedStatus
import androidx.health.services.client.data.ExerciseType
import androidx.health.services.client.data.ExerciseUpdate
import androidx.health.services.client.endExercise
import androidx.health.services.client.getCapabilities
import androidx.health.services.client.getCurrentExerciseInfo
import androidx.health.services.client.pauseExercise
import androidx.health.services.client.resumeExercise
import androidx.health.services.client.startExercise
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object WorkoutManager {
    var heartRate by mutableStateOf(0.0)
    var activeCalories by mutableStateOf(0.0)
    /** Distance Health Services measured (a treadmill, or outdoors before the GPS has a fix). */
    var distanceMeters by mutableStateOf(0.0)
        private set

    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var running = false
    /** Demo screenshots: no exercise, no permission prompts. */
    var demo = false

    fun init(context: Context) { app = context.applicationContext }

    private val client get() = HealthServices.getClient(app).exerciseClient

    private val callback = object : ExerciseUpdateCallback {
        override fun onRegistered() {}
        override fun onRegistrationFailed(throwable: Throwable) {}
        override fun onLapSummaryReceived(lapSummary: ExerciseLapSummary) {}
        override fun onAvailabilityChanged(dataType: DataType<*, *>, availability: Availability) {}
        override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
            val m = update.latestMetrics
            m.getData(DataType.HEART_RATE_BPM).lastOrNull()?.value?.let { heartRate = it }
            m.getData(DataType.CALORIES_TOTAL)?.total?.let { activeCalories = it }
            m.getData(DataType.DISTANCE_TOTAL)?.total?.let { distanceMeters = it }
        }
    }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(app, permission) == PackageManager.PERMISSION_GRANTED

    private val heartRatePermission: String get() =
        if (Build.VERSION.SDK_INT >= 36) "android.permission.health.READ_HEART_RATE" else Manifest.permission.BODY_SENSORS

    /** Starts the exercise (strength training indoors, or a run, walk, ride, machine or day on the
     *  slopes) and the service that keeps it going. */
    fun start(context: Context, atMs: Long = System.currentTimeMillis(), type: ExerciseType = ExerciseType.STRENGTH_TRAINING,
              outdoor: Boolean = false) {
        if (!::app.isInitialized) init(context)
        ExerciseService.start(app, outdoor)
        if (running || demo) return
        running = true
        scope.launch {
            runCatching {
                val caps = client.getCapabilities().getExerciseTypeCapabilities(type)
                val wanted = buildSet<DataType<*, *>> {
                    if (granted(heartRatePermission)) add(DataType.HEART_RATE_BPM)
                    add(DataType.CALORIES_TOTAL)
                    if (granted(Manifest.permission.ACTIVITY_RECOGNITION)) add(DataType.DISTANCE_TOTAL)
                }.filter { it in caps.supportedDataTypes }.toSet()
                client.setUpdateCallback(callback)
                client.startExercise(
                    ExerciseConfig.builder(type)
                        .setDataTypes(wanted)
                        .setIsAutoPauseAndResumeEnabled(false)
                        // The route is the recorder's own GPS (FusedLocation), as on the phone.
                        .setIsGpsEnabled(false)
                        .build()
                )
            }
        }
    }

    /** A workout left running when the app was closed: pick its exercise back up. */
    fun recover(context: Context) {
        if (!::app.isInitialized) init(context)
        if (demo) return
        scope.launch {
            val info = runCatching { client.getCurrentExerciseInfo() }.getOrNull() ?: return@launch
            if (info.exerciseTrackedStatus == ExerciseTrackedStatus.OWNED_EXERCISE_IN_PROGRESS) {
                running = true
                client.setUpdateCallback(callback)
                ExerciseService.start(app, ActivityRecorder.isActive && ActivityRecorder.kind?.indoor == false)
            }
        }
    }

    fun pause() { if (running) scope.launch { runCatching { client.pauseExercise() } } }
    fun resume() { if (running) scope.launch { runCatching { client.resumeExercise() } } }

    /** Ends the exercise. Health Services keeps no copy of its own here: the phone stores the
     *  workout or activity (keep) like one recorded there. */
    @Suppress("UNUSED_PARAMETER")
    fun end(keep: Boolean) {
        if (::app.isInitialized) ExerciseService.stop(app)
        heartRate = 0.0; activeCalories = 0.0; distanceMeters = 0.0
        if (!running) return
        running = false
        scope.launch {
            runCatching { client.endExercise() }
            runCatching { client.clearUpdateCallbackAsync(callback) }
        }
    }
}

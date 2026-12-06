package com.vasilisneo.trackstar.data.activity

// Live sharing with my groups while recording: my position + stats every 10 s, and the groups' live
// members every other round. Lives outside the recorder screen so a recording minimised to Home
// keeps sharing; clears my live position when sharing is switched off or the recording ends.
// (iOS keeps this in RecordingSession.)

import com.vasilisneo.trackstar.data.api.LiveUpdate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object LiveShare {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    /** My position is on the server (to clear when sharing stops). */
    private var shared = false

    private val isLive: Boolean
        get() = ActivityRecorder.snapshot.value.state.let { it == ActivityRecorder.State.Recording || it == ActivityRecorder.State.Paused }

    /** Sharing switched on or off, or the recording's state changed. */
    fun set(enabled: Boolean) {
        if (enabled && isLive) {
            if (job?.isActive != true) job = scope.launch { loop() }
        } else {
            job?.cancel(); job = null
            clear()
        }
    }

    private suspend fun loop() {
        var round = 0
        var topSpeedSeen = 0.0
        while (isLive) {
            val s = ActivityRecorder.snapshot.value
            val loc = s.lastLocation; val started = s.startedAtMs
            if (s.state == ActivityRecorder.State.Recording && loc != null && started != null) {
                topSpeedSeen = maxOf(topSpeedSeen, s.currentSpeedKmh)
                GroupStore.sendLive(LiveUpdate(
                    latitude = loc.latitude, longitude = loc.longitude, speedKmh = s.currentSpeedKmh,
                    activityType = s.type.raw,
                    phase = if (s.type.isSlope) when (s.slopePhase) {
                        SlopeAnalyzer.Phase.Skiing -> "skiing"; SlopeAnalyzer.Phase.OnLift -> "onLift"; else -> "waiting"
                    } else null,
                    startedAt = started, distanceMeters = s.distanceMeters, movingSeconds = s.movingSeconds,
                    topSpeedKmh = if (s.type.isSlope) s.slopeTopSpeedKmh else topSpeedSeen,
                    verticalMeters = s.slopeVerticalMeters, runs = s.slopeRuns, elevationGainMeters = s.elevationGainMeters,
                ))
                shared = true
            }
            if (round % 2 == 0) GroupStore.refreshLiveMembers()
            round++
            delay(10_000)
        }
        // Finished or discarded (perhaps while minimised).
        clear()
    }

    private fun clear() {
        if (!shared) return
        shared = false
        scope.launch { GroupStore.stopLive() }
    }
}

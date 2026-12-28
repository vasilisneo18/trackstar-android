package com.vasilisneo.trackstar.data.wear

// A recording on one device shows on the other with its controls: start on the watch and pause,
// resume or finish it from the card on Home; start on the phone and do the same from the watch.
// The device that started it records; the other only shows it and sends commands. State goes in
// the data item every few seconds (the latest wins, it waits for the watch app) and as a message on
// every change; commands are requests with a reply. Watch side: wear/…/data/LiveMirror.kt.
// iOS: Trackstar/Store/LiveMirror.swift.

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vasilisneo.trackstar.data.activity.ActivityRecorder
import com.vasilisneo.trackstar.data.activity.ActivityStore
import com.vasilisneo.trackstar.data.activity.ActivityType
import com.vasilisneo.trackstar.data.api.RecordedActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONObject

/** A recording going on the watch, as it last reported. */
data class WatchRecording(
    val id: String,
    val type: ActivityType,
    val indoor: Boolean,
    val paused: Boolean,
    /** Moving time before the current stretch, and when the stretch began (null while paused). */
    val movingBase: Double,
    val segmentStartMs: Long?,
    val distanceMeters: Double,
    val paceSecondsPerKm: Double?,
    val speedKmh: Double,
    val heartRate: Double,
    val calories: Double,
    val runs: Int,
    val verticalMeters: Double,
    val topSpeedKmh: Double,
    val measuresDistance: Boolean,
    val updatedAtMs: Long,
) {
    fun movingSeconds(nowMs: Long = System.currentTimeMillis()): Int =
        (movingBase + (segmentStartMs?.let { maxOf(0L, nowMs - it) / 1000.0 } ?: 0.0)).toInt()

    val title: String get() = if (indoor) type.cardioTitle else type.label

    companion object {
        fun from(d: JSONObject): WatchRecording? {
            val id = d.optString("id").ifEmpty { return null }
            val type = ActivityType.entries.firstOrNull { it.raw == d.optString("type") } ?: return null
            if (!d.has("updatedAt")) return null
            return WatchRecording(
                id = id, type = type, indoor = d.optBoolean("indoor"), paused = d.optBoolean("paused"),
                movingBase = d.optDouble("movingBase", 0.0),
                segmentStartMs = if (d.has("segmentStart")) (d.optDouble("segmentStart") * 1000).toLong() else null,
                distanceMeters = d.optDouble("distance", 0.0),
                paceSecondsPerKm = if (d.has("pace")) d.optDouble("pace") else null,
                speedKmh = d.optDouble("speed", 0.0), heartRate = d.optDouble("heartRate", 0.0),
                calories = d.optDouble("calories", 0.0), runs = d.optInt("runs"),
                verticalMeters = d.optDouble("vertical", 0.0), topSpeedKmh = d.optDouble("topSpeed", 0.0),
                measuresDistance = d.optBoolean("measuresDistance", true),
                updatedAtMs = (d.optDouble("updatedAt") * 1000).toLong(),
            )
        }
    }
}

object LiveMirror {
    /** A recording going on the watch (a card on Home). */
    var watchRecording by mutableStateOf<WatchRecording?>(null)
        private set
    /** The watch finished or discarded the phone's recording: its id, and the saved activity (null
     *  when it was discarded). The recorder shows the summary; Home drops a minimised one. */
    var endedFromWatch by mutableStateOf<Pair<String, RecordedActivity?>?>(null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /** Recordings already finished or discarded — a late update can't bring their card back. */
    private val ended = mutableSetOf<String>()
    /** A recording that stops reporting (the watch app was closed) is dropped after this long. */
    private const val STALE_AFTER_MS = 10 * 60 * 1000L

    fun init() {
        // The phone's recording: sent on every start / pause / resume / finish, and every few
        // seconds while it records.
        scope.launch {
            ActivityRecorder.snapshot.map { it.state to it.startedAtMs }.distinctUntilChanged().drop(1)
                .collect { publishPhone(urgent = true) }
        }
        scope.launch {
            while (true) {
                delay(5_000)
                if (isLive) publishPhone(urgent = false)
                watchRecording?.let { if (System.currentTimeMillis() - it.updatedAtMs > STALE_AFTER_MS) watchRecording = null }
            }
        }
    }

    private val isLive: Boolean get() = ActivityRecorder.snapshot.value.state.let {
        it == ActivityRecorder.State.Recording || it == ActivityRecorder.State.Paused
    }

    /** The phone's recording's name on the link: its start time. */
    private fun recordingId(): String? = ActivityRecorder.snapshot.value.startedAtMs?.let { "phone-$it" }

    private fun publishPhone(urgent: Boolean) = WearBridge.sendPhoneLive(phonePayload(), urgent)

    private fun phonePayload(): JSONObject {
        val s = ActivityRecorder.snapshot.value
        val id = recordingId()
        if (!isLive || id == null) return JSONObject()
        val paused = s.state == ActivityRecorder.State.Paused
        val p = JSONObject()
            .put("id", id).put("type", s.type.raw).put("indoor", s.isIndoor)
            .put("title", if (s.isIndoor) s.type.cardioTitle else s.type.label)
            .put("paused", paused)
            .put("movingBase", s.movingSeconds.toDouble())
            .put("distance", s.distanceMeters).put("speed", s.currentSpeedKmh)
            .put("runs", s.slopeRuns).put("vertical", s.slopeVerticalMeters).put("topSpeed", s.slopeTopSpeedKmh)
            .put("slope", s.type.isSlope).put("usesPace", s.type.usesPace)
            .put("measuresDistance", !s.isIndoor || s.type.indoorDistanceFromSteps)
            .put("updatedAt", System.currentTimeMillis() / 1000.0)
        // The moving time counts on from now on the watch until the next update.
        if (!paused) p.put("segmentStart", System.currentTimeMillis() / 1000.0)
        s.currentPaceSecondsPerKm?.let { p.put("pace", it) }
        return p
    }

    /** Pause, resume, save or discard sent from the watch. False when it isn't this recording. */
    fun handleFromWatch(action: String, id: String): Boolean {
        if (!isLive || recordingId() != id) return false
        when (action) {
            "pause" -> ActivityRecorder.pause()
            "resume" -> ActivityRecorder.resume()
            "save" -> {
                val done = ActivityRecorder.finish()
                if (done != null) {
                    ActivityStore.save(done)
                    WearBridge.saveToHealth(done)
                }
                ActivityRecorder.cancel()
                endedFromWatch = id to done
            }
            "discard" -> {
                ActivityRecorder.cancel()
                endedFromWatch = id to null
            }
            else -> return false
        }
        return true
    }

    // MARK: The watch's recording → here

    fun receiveWatch(d: JSONObject) {
        val recording = WatchRecording.from(d)
        if (recording == null) {
            // Empty: it ended on the watch.
            if (d.length() == 0) watchRecording = null
            return
        }
        // Messages and the data item can arrive out of order: keep the newest.
        if (recording.id in ended) return
        val current = watchRecording
        if (current != null && current.id == recording.id && current.updatedAtMs > recording.updatedAtMs) return
        watchRecording = if (System.currentTimeMillis() - recording.updatedAtMs < STALE_AFTER_MS) recording else null
    }

    /** Sends pause / resume / save / discard to the watch. False when the watch can't be reached. */
    suspend fun sendToWatch(action: String): Boolean {
        val recording = watchRecording ?: return false
        val ok = WearBridge.sendLiveCommand(action, recording.id)
        val updated = watchRecording
        if (!ok || updated == null || updated.id != recording.id) return ok
        // Shown straight away; the watch's own update follows.
        watchRecording = when (action) {
            "pause" -> updated.copy(movingBase = updated.movingSeconds().toDouble(), segmentStartMs = null, paused = true)
            "resume" -> updated.copy(segmentStartMs = System.currentTimeMillis(), paused = false)
            else -> { ended += recording.id; null }
        }
        return ok
    }
}

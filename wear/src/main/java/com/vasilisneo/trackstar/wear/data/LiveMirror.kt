package com.vasilisneo.trackstar.wear.data

// A recording on one device shows on the other with its controls: start on the phone and pause,
// resume or finish it from here; start here and do the same from the phone's Home. The device that
// started it records; the other only shows it and sends commands. State goes in the data item every
// few seconds (the latest wins) and as a message on every change; commands are requests with a
// reply. iOS: TrackstarWatch Watch App/LiveMirror.swift. Phone side: app/…/data/wear/LiveMirror.kt.

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/** A recording going on the phone, as it last reported. */
data class MirroredRecording(
    val id: String,
    val title: String,
    /** The activity type (run, ski…), for its icon. */
    val type: String,
    val paused: Boolean,
    /** Moving time before the current stretch, and when the stretch began (null while paused). */
    val movingBase: Double,
    val segmentStartMs: Long?,
    val distanceMeters: Double,
    val paceSecondsPerKm: Double?,
    val speedKmh: Double,
    val runs: Int,
    val verticalMeters: Double,
    val topSpeedKmh: Double,
    val isSlope: Boolean,
    val usesPace: Boolean,
    val measuresDistance: Boolean,
    val updatedAtMs: Long,
) {
    fun movingSeconds(nowMs: Long = System.currentTimeMillis()): Int =
        (movingBase + (segmentStartMs?.let { maxOf(0L, nowMs - it) / 1000.0 } ?: 0.0)).toInt()

    companion object {
        fun from(d: JSONObject): MirroredRecording? {
            val id = d.optString("id").ifEmpty { return null }
            if (!d.has("updatedAt")) return null
            return MirroredRecording(
                id = id,
                title = d.optString("title"),
                type = d.optString("type", "run"),
                paused = d.optBoolean("paused"),
                movingBase = d.optDouble("movingBase", 0.0),
                segmentStartMs = if (d.has("segmentStart")) (d.optDouble("segmentStart") * 1000).toLong() else null,
                distanceMeters = d.optDouble("distance", 0.0),
                paceSecondsPerKm = if (d.has("pace")) d.optDouble("pace") else null,
                speedKmh = d.optDouble("speed", 0.0),
                runs = d.optInt("runs"),
                verticalMeters = d.optDouble("vertical", 0.0),
                topSpeedKmh = d.optDouble("topSpeed", 0.0),
                isSlope = d.optBoolean("slope"),
                usesPace = d.optBoolean("usesPace"),
                measuresDistance = d.optBoolean("measuresDistance", true),
                updatedAtMs = (d.optDouble("updatedAt") * 1000).toLong(),
            )
        }
    }
}

object LiveMirror {
    /** A recording going on the phone (a card on Today; no new one can start here meanwhile). */
    var phoneRecording by mutableStateOf<MirroredRecording?>(null)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ticker: Job? = null
    /** Recordings already finished or discarded — a late update can't bring their card back. */
    private val ended = mutableSetOf<String>()
    /** A recording that stops reporting (the phone app was closed) is dropped after this long. */
    private const val STALE_AFTER_MS = 10 * 60 * 1000L

    // MARK: The watch's recording → the phone

    /** On start, pause, resume and finish: sent now, then every few seconds while it records. */
    fun watchRecordingChanged() {
        publishWatch(urgent = true)
        if (ActivityRecorder.isActive) {
            if (ticker != null) return
            ticker = scope.launch {
                while (true) { delay(5_000); publishWatch(urgent = false) }
            }
        } else {
            ticker?.cancel()
            ticker = null
        }
    }

    private fun publishWatch(urgent: Boolean) =
        PhoneLink.pushContext("watchLive", ActivityRecorder.livePayload(), urgent)

    // MARK: The phone's recording → here

    fun receivePhone(d: JSONObject) {
        val recording = MirroredRecording.from(d)
        if (recording == null) {
            // Empty: it ended on the phone.
            if (d.length() == 0) phoneRecording = null
            return
        }
        // Messages and the data item can arrive out of order: keep the newest.
        if (recording.id in ended) return
        val current = phoneRecording
        if (current != null && current.id == recording.id && current.updatedAtMs > recording.updatedAtMs) return
        phoneRecording = if (System.currentTimeMillis() - recording.updatedAtMs < STALE_AFTER_MS) recording else null
    }

    /** Sends pause / resume / save / discard to the phone. False when it can't be reached. */
    suspend fun sendToPhone(action: String): Boolean {
        val recording = phoneRecording ?: return false
        val ok = PhoneLink.sendCommand(action, recording.id)
        val updated = phoneRecording
        if (!ok || updated == null || updated.id != recording.id) return ok
        // Shown straight away; the phone's own update follows.
        phoneRecording = when (action) {
            "pause" -> updated.copy(movingBase = updated.movingSeconds().toDouble(), segmentStartMs = null, paused = true)
            "resume" -> updated.copy(segmentStartMs = System.currentTimeMillis(), paused = false)
            else -> { ended += recording.id; null }
        }
        return ok
    }

    /** A run recording on the phone, for simulator screenshots. */
    fun seedPhoneDemo() {
        phoneRecording = MirroredRecording.from(JSONObject()
            .put("id", "demo").put("title", "Run").put("type", "run").put("paused", false)
            .put("movingBase", 1_472.0).put("segmentStart", System.currentTimeMillis() / 1000.0)
            .put("distance", 5_240.0).put("pace", 296.0).put("usesPace", true)
            .put("updatedAt", System.currentTimeMillis() / 1000.0))
    }
}

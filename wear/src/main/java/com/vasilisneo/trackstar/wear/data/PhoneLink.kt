package com.vasilisneo.trackstar.wear.data

// Receives today's sessions and the Home cards from the phone (its data item — the latest one waits
// for the watch even when it's asleep) and sends a finished workout or activity back. A recording
// or gym workout on either one shows on the other with its controls (LiveMirror, SessionLink). The
// phone owns sign-in and the backend; the watch never talks to the server.
// iOS: TrackstarWatch Watch App/WatchConnectivity.swift. Phone side: app/…/data/wear/WearBridge.kt.

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object PhoneLink {
    /** False when the phone doesn't have Trackstar (Home says so). */
    var companionInstalled by mutableStateOf(true)
        private set

    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** What the watch sends the phone, under its own keys (watchLive, watchSession) — kept
     *  together, since a new data item replaces the whole previous one. */
    private val ownContext = JSONObject()

    fun init(context: Context) {
        app = context.applicationContext
        scope.launch {
            // The phone's last day, in case it changed while the app was closed.
            runCatching {
                val items = Wearable.getDataClient(app).dataItems.await()
                items.forEach { item ->
                    if (item.uri.path == Protocol.PHONE_CONTEXT) {
                        com.google.android.gms.wearable.DataMapItem.fromDataItem(item).dataMap
                            .getString(Protocol.KEY_JSON)?.let { applyContext(JSONObject(it)) }
                    }
                }
                items.release()
            }
            refreshCompanion()
        }
    }

    fun refreshCompanionSoon() { if (::app.isInitialized) scope.launch { refreshCompanion() } }

    /** Whether the phone has the app (its capability is on the connected phone). */
    suspend fun refreshCompanion() {
        val nodes = runCatching {
            Wearable.getCapabilityClient(app)
                .getCapability(Protocol.PHONE_CAPABILITY, CapabilityClient.FILTER_ALL).await().nodes
        }.getOrNull() ?: return
        // No phone paired at all (the emulator on its own): don't claim it's missing the app.
        val anyPhone = runCatching { Wearable.getNodeClient(app).connectedNodes.await() }.getOrNull().orEmpty()
        companionInstalled = nodes.isNotEmpty() || anyPhone.isEmpty()
    }

    /** Sends one part of the watch's state: in its data item (waits for the phone app), and as a
     *  message when the phone is connected. */
    fun pushContext(key: String, value: JSONObject, urgent: Boolean = true) {
        if (!::app.isInitialized) return
        ownContext.put(key, value)
        val json = ownContext.toString()
        scope.launch {
            runCatching {
                val request = PutDataMapRequest.create(Protocol.WATCH_CONTEXT).apply {
                    dataMap.putString(Protocol.KEY_JSON, json)
                    // A new stamp every time, so an unchanged copy still arrives as new.
                    dataMap.putLong("t", System.currentTimeMillis())
                }.asPutDataRequest()
                if (urgent) request.setUrgent()
                Wearable.getDataClient(app).putDataItem(request).await()
            }
            if (urgent) sendMessage(JSONObject().put(key, value))
        }
    }

    private suspend fun sendMessage(json: JSONObject) {
        val bytes = json.toString().toByteArray()
        val nodes = runCatching { Wearable.getNodeClient(app).connectedNodes.await() }.getOrNull().orEmpty()
        nodes.forEach { node ->
            runCatching { Wearable.getMessageClient(app).sendMessage(node.id, Protocol.MESSAGE, bytes).await() }
        }
    }

    /** Queued and delivered even when the phone is away or the app closed on it: a data item of its
     *  own, which the phone deletes once it has saved what's in it. */
    private fun transfer(json: JSONObject) {
        if (!::app.isInitialized) return
        scope.launch {
            runCatching {
                val request = PutDataMapRequest.create(Protocol.FINISHED_PREFIX + UUID.randomUUID()).apply {
                    dataMap.putString(Protocol.KEY_JSON, json.toString())
                }.asPutDataRequest().setUrgent()
                Wearable.getDataClient(app).putDataItem(request).await()
            }
        }
    }

    fun sendFinished(workout: WatchWorkout, startedAtMs: Long, durationSec: Int) {
        // Going on the phone too: the phone saves it from its own copy (with its notes).
        val link = if (workout.linkId == null) JSONObject() else SessionLink.snapshot(workout, startedAtMs, ended = "saved")
        val payload = JSONObject()
            .put("link", link)
            .put("title", workout.title)
            .put("planSessionId", workout.planSessionId ?: "")
            .put("startedAt", startedAtMs / 1000.0)
            .put("durationSec", durationSec)
            .put("exercises", JSONArray(workout.exercises.map { ex ->
                JSONObject()
                    .put("name", ex.name)
                    .put("groupId", ex.groupId ?: "")
                    .put("sets", JSONArray(ex.sets.map { s ->
                        JSONObject()
                            .put("kind", s.kind.name).put("reps", s.reps).put("weight", s.weight).put("band", s.band)
                            .put("durationSec", s.actualDurationSec ?: s.durationSec).put("distance", s.distance)
                            .put("restSeconds", s.restSeconds).put("done", s.isDone)
                    }))
            }))
        transfer(JSONObject().put("finishedSession", payload))
    }

    fun sendFinishedActivity(payload: JSONObject) = transfer(JSONObject().put("finishedActivity", payload))

    /** Pause / resume / save / discard for the phone's recording. False when the phone can't be
     *  reached or isn't recording that one any more. */
    suspend fun sendCommand(action: String, id: String): Boolean {
        if (!::app.isInitialized) return false
        val bytes = JSONObject().put("liveCommand", JSONObject().put("action", action).put("id", id)).toString().toByteArray()
        val nodes = runCatching { Wearable.getNodeClient(app).connectedNodes.await() }.getOrNull().orEmpty()
        for (node in nodes) {
            val reply = withTimeoutOrNull(5_000) {
                runCatching { Wearable.getMessageClient(app).sendRequest(node.id, Protocol.COMMAND, bytes).await() }.getOrNull()
            } ?: continue
            if (runCatching { JSONObject(String(reply)).optBoolean("ok") }.getOrDefault(false)) return true
        }
        return false
    }

    // MARK: From the phone (PhoneListenerService, on the main thread)

    fun applyContext(ctx: JSONObject) {
        if (ctx.length() == 0) return
        receivePhoneLive(ctx)
        val store = WatchStore
        store.hasHeardFromPhone = true
        ctx.optJSONObject("activity")?.let { store.activity = decodeActivity(it) }
        ctx.optJSONObject("indoor")?.let {
            store.indoor = IndoorSummary(it.optInt("weekCount"), it.optDouble("weekMeters", 0.0))
        }
        ctx.optJSONObject("slopes")?.let {
            store.slopes = SlopesSummary(it.optInt("runs"), it.optDouble("verticalMeters", 0.0), it.optString("type", "ski"))
        }
        val day = ctx.optString("day").ifEmpty { null }
        if (day != null && ctx.has("steps")) store.setPhoneSteps(ctx.optInt("steps"), day)
        ctx.optInt("stepGoal").takeIf { it > 0 }?.let { store.stepGoal = it }
        ctx.optString("theme").ifEmpty { null }?.let { store.themeRaw = it }
        ctx.optString("plan").ifEmpty { null }?.let { store.plan = it }
        val sessions = ctx.optJSONArray("sessions")
        if (sessions != null && day != null) {
            // Keep what was finished here before the phone caught up.
            val doneHere = store.todaySessions.filter { it.doneToday }.mapNotNull { it.planSessionId }.toSet()
            store.setSessions((0 until sessions.length()).map { i ->
                val w = decode(sessions.getJSONObject(i))
                if (w.planSessionId != null && w.planSessionId in doneHere) w.copy(doneToday = true) else w
            }, day)
        }
    }

    fun receiveMessage(json: JSONObject) = receivePhoneLive(json)

    /** Pause / resume / save / discard of the watch's recording, from the phone. */
    fun handleRequest(json: JSONObject): JSONObject {
        val command = json.optJSONObject("liveCommand") ?: return JSONObject().put("ok", false)
        val ok = ActivityRecorder.handleFromPhone(command.optString("action"), command.optString("id"))
        return JSONObject().put("ok", ok)
    }

    /** A recording going on the phone (LiveMirror), and the phone's gym workout (SessionLink). */
    private fun receivePhoneLive(json: JSONObject) {
        json.optJSONObject("phoneLive")?.let { LiveMirror.receivePhone(it) }
        json.optJSONObject("phoneSession")?.takeIf { it.length() > 0 }?.let { SessionLink.receivePhone(it) }
    }

    private fun decodeActivity(d: JSONObject): ActivitySummary {
        val latest = d.optJSONObject("latest")?.takeIf { it.has("startedAt") }?.let { l ->
            ActivitySummary.Latest(
                label = l.optString("label"),
                type = l.optString("type", "run"),
                distanceMeters = l.optDouble("distance", 0.0),
                movingSeconds = l.optInt("movingSeconds"),
                startedAtMs = (l.optDouble("startedAt", 0.0) * 1000).toLong(),
            )
        }
        return ActivitySummary(d.optDouble("weekMeters", 0.0), latest)
    }

    fun decode(d: JSONObject): WatchWorkout {
        val exercises = d.optJSONArray("exercises") ?: JSONArray()
        return WatchWorkout(
            title = d.optString("title", "Workout"),
            exercises = (0 until exercises.length()).map { i ->
                val ex = exercises.getJSONObject(i)
                val sets = ex.optJSONArray("sets") ?: JSONArray()
                WatchExercise(
                    name = ex.optString("name"),
                    sets = (0 until sets.length()).map { j ->
                        val s = sets.getJSONObject(j)
                        WatchSet(
                            kind = runCatching { SetKind.valueOf(s.optString("kind")) }.getOrDefault(SetKind.reps),
                            reps = s.optInt("reps"),
                            weight = s.optString("weight"),
                            band = s.optString("band"),
                            durationSec = s.optInt("durationSec"),
                            distance = s.optString("distance"),
                            label = s.optString("label"),
                            restSeconds = s.optInt("restSeconds"),
                        )
                    },
                    groupId = ex.optString("groupId").ifEmpty { null },
                )
            },
            planSessionId = d.optString("planSessionId").ifEmpty { null },
            doneToday = d.optBoolean("done"),
        )
    }
}

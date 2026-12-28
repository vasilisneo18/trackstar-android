package com.vasilisneo.trackstar.data.wear

// Bridges the phone and the Wear OS watch. The phone sends the day's planned sessions and the Home
// cards (activity, indoor, slopes, steps, theme, plan) to the watch, and receives a finished
// workout back — saved like one logged here — and runs, walks, rides, machine sessions and days on
// the slopes recorded on the watch, saved via ActivityStore (the watch never touches sign-in or the
// backend). A recording or gym workout on either one shows on the other with its controls
// (LiveMirror, SessionLink). Watch side: wear/…/data/PhoneLink.kt.
// iOS: Trackstar/Store/WatchConnectivityProvider.swift.

import android.content.Context
import android.content.SharedPreferences
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.gson.Gson
import com.vasilisneo.trackstar.data.activity.ActivityStore
import com.vasilisneo.trackstar.data.activity.ActivityType
import com.vasilisneo.trackstar.data.activity.Polyline
import com.vasilisneo.trackstar.data.activity.activityType
import com.vasilisneo.trackstar.data.activity.isIndoor
import com.vasilisneo.trackstar.data.api.ActivitySplit
import com.vasilisneo.trackstar.data.api.ActualPerformance
import com.vasilisneo.trackstar.data.api.ElevationSample
import com.vasilisneo.trackstar.data.api.ExerciseData
import com.vasilisneo.trackstar.data.api.ExerciseSet
import com.vasilisneo.trackstar.data.api.ExerciseSummary
import com.vasilisneo.trackstar.data.api.FrequencyValue
import com.vasilisneo.trackstar.data.api.RecordedActivity
import com.vasilisneo.trackstar.data.api.ResistanceValue
import com.vasilisneo.trackstar.data.api.SetResult
import com.vasilisneo.trackstar.data.api.SlopeStats
import com.vasilisneo.trackstar.data.api.WorkoutSessionData
import com.vasilisneo.trackstar.data.api.WorkoutSessionRequest
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.auth.AuthTokenHolder
import com.vasilisneo.trackstar.data.billing.BillingManager
import com.vasilisneo.trackstar.data.health.HealthConnectManager
import com.vasilisneo.trackstar.data.workout.PlanRepository
import com.vasilisneo.trackstar.data.workout.SessionRepository
import com.vasilisneo.trackstar.ui.screens.main.StepGoal
import com.vasilisneo.trackstar.ui.screens.main.workout.formatDurationSecs
import com.vasilisneo.trackstar.ui.screens.main.workout.weekIdentifierFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID

object WearBridge {
    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val planRepository = PlanRepository()
    private val sessionRepository = SessionRepository()

    /** The last day built by sendToday, and the phone's recording and workout (LiveMirror,
     *  SessionLink) — sent together, since a new data item replaces the whole previous one. */
    private var baseContext = JSONObject()
    private var phoneLive = JSONObject()
    private var phoneSession = JSONObject()
    private var pendingSend: Job? = null

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        // A new step goal (Steps sheet) or theme goes to the watch's Home.
        if (key == StepGoal.KEY || key == "appTheme") sendToday()
    }

    @OptIn(FlowPreview::class)
    fun init(context: Context) {
        app = context.applicationContext
        app.getSharedPreferences("trackstar_prefs", Context.MODE_PRIVATE).registerOnSharedPreferenceChangeListener(prefsListener)
        // …and when an activity is recorded, synced or deleted (the Activity card), or the plan tier changes.
        scope.launch { ActivityStore.activities.drop(1).debounce(2_000).collect { sendToday() } }
        scope.launch { BillingManager.currentPlan.drop(1).collect { sendToday() } }
        LiveMirror.init()
        SessionLink.init(app)
        // Anything the watch finished while the app was closed and that isn't saved yet.
        scope.launch {
            runCatching {
                val items = Wearable.getDataClient(app).dataItems.await()
                val finished = items.filter { it.uri.path?.startsWith(WearProtocol.FINISHED_PREFIX) == true }
                    .mapNotNull { item -> DataMapItem.fromDataItem(item).dataMap.getString(WearProtocol.KEY_JSON)?.let { item.uri to it } }
                items.release()
                finished.forEach { (uri, json) -> receiveFinished(uri, json) }
            }
        }
    }

    private val ready get() = ::app.isInitialized

    /** Is there a watch with the app? Nothing is sent otherwise. */
    private suspend fun watchNodes(): List<String> = runCatching {
        Wearable.getCapabilityClient(app).getCapability(WearProtocol.WATCH_CAPABILITY, CapabilityClient.FILTER_REACHABLE)
            .await().nodes.map { it.id }
    }.getOrDefault(emptyList())

    private suspend fun hasWatchApp(): Boolean = runCatching {
        Wearable.getCapabilityClient(app).getCapability(WearProtocol.WATCH_CAPABILITY, CapabilityClient.FILTER_ALL)
            .await().nodes.isNotEmpty()
    }.getOrDefault(false)

    /** The plan or a session changed (saved here, or fetched with a coach's edit): the watch's Home
     *  follows. Called often; sent once things settle. */
    fun sendToday() {
        if (!ready || AuthTokenHolder.userId == null) return
        pendingSend?.cancel()
        pendingSend = scope.launch {
            delay(500)
            if (!hasWatchApp()) return@launch
            val today = LocalDate.now()
            val health = HealthConnectManager(app)
            val steps = runCatching { if (health.isAvailable && health.hasStepsPermission()) health.steps(today) else null }.getOrNull()
            val prefs = app.getSharedPreferences("trackstar_prefs", Context.MODE_PRIVATE)
            baseContext = JSONObject()
                .put("day", today.toString())
                .put("sessions", todaySessionsPayload(today))
                .put("stepGoal", prefs.getInt(StepGoal.KEY, StepGoal.DEFAULT))
                .put("theme", prefs.getString("appTheme", "midnight"))
                .put("plan", BillingManager.currentPlan.value.entitlementId ?: "free")
                .put("activity", activityPayload(today))
                .put("indoor", indoorPayload(today))
                .put("slopes", slopesPayload(today, prefs))
            if (steps != null) baseContext.put("steps", steps)
            pushContext()
        }
    }

    private fun pushContext() {
        if (!ready) return
        val context = JSONObject(baseContext.toString()).put("phoneLive", phoneLive).put("phoneSession", phoneSession)
        scope.launch {
            runCatching {
                val request = PutDataMapRequest.create(WearProtocol.PHONE_CONTEXT).apply {
                    dataMap.putString(WearProtocol.KEY_JSON, context.toString())
                    dataMap.putLong("t", System.currentTimeMillis())
                }.asPutDataRequest().setUrgent()
                Wearable.getDataClient(app).putDataItem(request).await()
            }
        }
    }

    private fun sendMessage(json: JSONObject) {
        if (!ready) return
        scope.launch {
            val bytes = json.toString().toByteArray()
            watchNodes().forEach { node ->
                runCatching { Wearable.getMessageClient(app).sendMessage(node, WearProtocol.MESSAGE, bytes).await() }
            }
        }
    }

    /** The phone's recording for the watch (empty once it ended). Urgent ones (start, pause,
     *  resume, finish) also go as a message when the watch is connected. */
    fun sendPhoneLive(payload: JSONObject, urgent: Boolean) {
        phoneLive = payload
        pushContext()
        if (urgent) sendMessage(JSONObject().put("phoneLive", payload))
    }

    /** The gym workout going here, for the watch's copy of it (SessionLink). */
    fun sendPhoneSession(payload: JSONObject, urgent: Boolean) {
        phoneSession = payload
        pushContext()
        if (urgent) sendMessage(JSONObject().put("phoneSession", payload))
    }

    /** Pause / resume / save / discard for the recording on the watch. False when the watch can't
     *  be reached or it isn't recording that one any more. */
    suspend fun sendLiveCommand(action: String, id: String): Boolean {
        if (!ready) return false
        val bytes = JSONObject().put("liveCommand", JSONObject().put("action", action).put("id", id)).toString().toByteArray()
        for (node in watchNodes()) {
            val reply = withTimeoutOrNull(5_000) {
                runCatching { Wearable.getMessageClient(app).sendRequest(node, WearProtocol.COMMAND, bytes).await() }.getOrNull()
            } ?: continue
            if (runCatching { JSONObject(String(reply)).optBoolean("ok") }.getOrDefault(false)) return true
        }
        return false
    }

    /** Opens the watch app (the workout just started here shows there). */
    fun openOnWatch() {
        if (!ready) return
        scope.launch {
            val nodes = watchNodes()
            val helper = androidx.wear.remote.interactions.RemoteActivityHelper(app)
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("trackstar-wear://workout"))
                .addCategory(android.content.Intent.CATEGORY_BROWSABLE)
            nodes.forEach { node -> runCatching { helper.startRemoteActivity(intent, node) } }
        }
    }

    // MARK: The day for the watch

    private suspend fun todaySessionsPayload(today: LocalDate): JSONArray {
        val dayName = today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        val plan = planRepository.cachedPlan(weekIdentifierFor(today)).orEmpty()
        val done = sessionRepository.cachedSessions().orEmpty()
            .filter { it.date == today.toString() }.mapNotNull { it.sessionData?.planSessionId }.toSet()
        return JSONArray(plan.filter { it.day == dayName }.sortedBy { it.orderIndex ?: 0 }.map { session ->
            JSONObject().put("title", session.title ?: "").put("planSessionId", session.id ?: "")
                .put("exercises", exercisesPayload(session.exercises.orEmpty()))
                .put("done", session.id != null && session.id in done)
        })
    }

    /** A session's exercises in the watch's shape. */
    fun exercisesPayload(exercises: List<ExerciseData>): JSONArray = JSONArray(exercises.map { ex ->
        JSONObject().put("name", ex.name ?: "").put("groupId", ex.compoundGroupId ?: "")
            .put("sets", JSONArray(ex.sets.orEmpty().map(::setPayload)))
    })

    private fun setPayload(set: ExerciseSet): JSONObject {
        val out = JSONObject().put("label", setLabel(set)).put("restSeconds", set.restSeconds ?: 0)
        val f = set.frequencyValue
        when {
            f?.duration != null -> out.put("kind", "duration").put("durationSec", com.vasilisneo.trackstar.ui.screens.main.workout.parseDurationSeconds(f.duration))
            f?.distance != null -> out.put("kind", "distance").put("distance", f.distance)
            else -> out.put("kind", "reps").put("reps", f?.reps ?: 0)
        }
        set.resistanceValue?.weight?.let { out.put("weight", it) }
        set.resistanceValue?.bandLevel?.let { out.put("band", it) }
        return out
    }

    /** Human-readable target for one set, e.g. "8 × 90 kg", "8–10 reps", "1m 30s", "10 · Blue". */
    private fun setLabel(set: ExerciseSet): String {
        val f = set.frequencyValue
        val freq = when {
            f?.reps != null -> set.repsMax?.takeIf { it != f.reps }?.let { "${minOf(f.reps, it)}–${maxOf(f.reps, it)}" } ?: "${f.reps}"
            f?.duration != null -> compactDuration(com.vasilisneo.trackstar.ui.screens.main.workout.parseDurationSeconds(f.duration))
            f?.distance != null -> f.distance
            else -> ""
        }
        val weight = set.resistanceValue?.weight
        val band = set.resistanceValue?.bandLevel
        return when {
            !weight.isNullOrBlank() && weight != "0" -> "$freq × $weight kg"
            !band.isNullOrBlank() -> "$freq · $band"
            f?.reps != null -> "$freq reps"
            else -> freq
        }
    }

    private fun compactDuration(seconds: Int): String {
        val m = seconds / 60; val s = seconds % 60
        return if (m == 0) "${s}s" else if (s == 0) "${m}m" else "${m}m ${s}s"
    }

    /** The Activity card: this week's distance and the latest outdoor run, walk or ride. */
    private fun activityPayload(today: LocalDate): JSONObject {
        val all = ActivityStore.activities.value
        val p = JSONObject().put("weekMeters", ActivityStore.weekDistance(today, all))
        all.filter { !it.isIndoor && !it.activityType.isSlope }.maxByOrNull { it.startedAt }?.let { a ->
            p.put("latest", JSONObject().put("label", a.activityType.label).put("type", a.type).put("distance", a.distanceMeters)
                .put("movingSeconds", a.movingSeconds).put("startedAt", a.startedAt / 1000.0))
        }
        return p
    }

    /** The Indoor card: machine sessions and their distance this week. */
    private fun indoorPayload(today: LocalDate): JSONObject {
        val start = today.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        val done = ActivityStore.activities.value.filter {
            val d = Instant.ofEpochMilli(it.startedAt).atZone(ZoneId.systemDefault()).toLocalDate()
            it.isIndoor && !d.isBefore(start) && d.isBefore(start.plusDays(7))
        }
        return JSONObject().put("weekCount", done.size).put("weekMeters", done.sumOf { it.distanceMeters })
    }

    /** The Slopes card: this season's runs and vertical, and the last sport (ski or snowboard). */
    private fun slopesPayload(today: LocalDate, prefs: SharedPreferences): JSONObject {
        val (_, runs, vertical) = ActivityStore.slopeSeason(today)
        return JSONObject().put("runs", runs).put("verticalMeters", vertical)
            .put("type", prefs.getString("slopesLastType", "ski") ?: "ski")
    }

    // MARK: From the watch (WatchListenerService, on the main thread)

    fun receiveWatchContext(json: JSONObject) = receiveWatchLive(json)
    fun receiveMessage(json: JSONObject) = receiveWatchLive(json)

    /** A recording going on the watch (LiveMirror), and the watch's gym workout (SessionLink). */
    private fun receiveWatchLive(json: JSONObject) {
        json.optJSONObject("watchLive")?.let { LiveMirror.receiveWatch(it) }
        json.optJSONObject("watchSession")?.takeIf { it.length() > 0 }?.let { SessionLink.receiveWatch(it) }
    }

    /** Pause / resume / save / discard of the phone's recording, from the watch. */
    fun handleRequest(json: JSONObject): JSONObject {
        val command = json.optJSONObject("liveCommand") ?: return JSONObject().put("ok", false)
        return JSONObject().put("ok", LiveMirror.handleFromWatch(command.optString("action"), command.optString("id")))
    }

    /** A finished workout or activity from the watch; its data item is deleted once saved here
     *  (or once it turns out there's nothing to save), so it's kept while signed out. */
    fun receiveFinished(uri: android.net.Uri, text: String) {
        if (!ready || AuthTokenHolder.userId == null) return
        val json = runCatching { JSONObject(text) }.getOrNull()
        scope.launch {
            val handled = when {
                json == null -> true
                json.has("finishedSession") -> saveFinishedSession(json.getJSONObject("finishedSession"))
                json.has("finishedActivity") -> saveFinishedActivity(json.getJSONObject("finishedActivity"))
                else -> true
            }
            if (handled) runCatching { Wearable.getDataClient(app).deleteDataItems(uri).await() }
        }
    }

    private suspend fun saveFinishedSession(d: JSONObject): Boolean {
        // Going on the phone too (SessionLink): saved from that copy, with its notes.
        d.optJSONObject("link")?.takeIf { it.length() > 0 }?.let { link ->
            if (SessionLink.endFromWatch(link)) return true
        }
        return saveWatchRecord(d)
    }

    /** A workout only the watch had: saved from the watch's record of it. */
    private suspend fun saveWatchRecord(d: JSONObject): Boolean {
        val title = d.optString("title")
        val planSessionId = d.optString("planSessionId").ifEmpty { null }
        val durationSec = d.optInt("durationSec")
        val startedAtMs = (d.optDouble("startedAt", System.currentTimeMillis() / 1000.0) * 1000).toLong()
        val day = Instant.ofEpochMilli(startedAtMs).atZone(ZoneId.systemDefault()).toLocalDate()

        // The planned session's exercises, so the workout keeps their ids (Continue, progress) —
        // matched by place and name.
        val planned = planSessionId?.let { id ->
            planRepository.cachedPlan(weekIdentifierFor(day)).orEmpty().firstOrNull { it.id == id }?.exercises
        }.orEmpty()
        val exercises = d.optJSONArray("exercises") ?: JSONArray()
        val summaries = (0 until exercises.length()).map { ei ->
            val ex = exercises.getJSONObject(ei)
            val name = ex.optString("name")
            val plan = planned.getOrNull(ei)?.takeIf { it.name == name }
            val sets = ex.optJSONArray("sets") ?: JSONArray()
            ExerciseSummary(
                id = plan?.id ?: UUID.randomUUID().toString(),
                name = name,
                sets = (0 until sets.length()).map { i ->
                    val s = sets.getJSONObject(i)
                    val frequency = when (s.optString("kind")) {
                        "duration" -> FrequencyValue(duration = formatDurationSecs(s.optInt("durationSec")))
                        "distance" -> FrequencyValue(distance = s.optString("distance"))
                        else -> FrequencyValue(reps = s.optInt("reps"))
                    }
                    val band = s.optString("band")
                    val resistance = if (band.isEmpty()) ResistanceValue(weight = s.optString("weight").ifEmpty { null })
                        else ResistanceValue(bandLevel = band)
                    val planSet = plan?.sets?.getOrNull(i)
                    SetResult(
                        id = planSet?.id ?: UUID.randomUUID().toString(),
                        index = i + 1,
                        label = planSet?.let { sessionLabel(it) } ?: "",
                        actualPerformance = if (s.optBoolean("done")) ActualPerformance(frequency, resistance) else null,
                        configuredRestSeconds = s.optInt("restSeconds"),
                        durationSeconds = if (s.optString("kind") == "duration") s.optInt("durationSec") else null,
                        setType = planSet?.setType ?: "Normal",
                    )
                },
                // Skipped exercises too, so the report shows them skipped; a superset stays one.
                compoundGroupId = ex.optString("groupId").ifEmpty { null } ?: plan?.compoundGroupId,
            )
        }
        if (summaries.none { e -> e.sets.any { it.actualPerformance != null } }) return true
        val request = WorkoutSessionRequest(
            clientId = UUID.randomUUID().toString(),
            date = day.toString(),
            durationSeconds = durationSec,
            sessionData = WorkoutSessionData(
                id = UUID.randomUUID().toString(),
                date = day.atStartOfDay(ZoneId.systemDefault()).toEpochSecond().toDouble(),
                completedAt = startedAtMs / 1000.0 + durationSec,
                durationSeconds = durationSec,
                exercises = summaries,
                planSessionId = planSessionId,
                title = title,
            ),
        )
        val ok = sessionRepository.saveSession(request) is ApiResult.Success
        // The watch's Home now shows it done.
        if (ok) { sessionSaved?.invoke(); sendToday() }
        return ok
    }

    /** Home refreshes its sessions when one comes in from the watch. */
    var sessionSaved: (() -> Unit)? = null

    private fun sessionLabel(set: ExerciseSet): String {
        val f = set.frequencyValue
        return when {
            f?.reps != null -> set.repsMax?.takeIf { it != f.reps }?.let { "${minOf(f.reps, it)}-${maxOf(f.reps, it)} reps" } ?: "${f.reps} reps"
            f?.duration != null -> f.duration
            f?.distance != null -> f.distance
            else -> ""
        }
    }

    /** A run, walk, ride, machine session or day on the slopes recorded on the watch: stored like
     *  one recorded here, and saved to Health Connect when it's allowed. */
    private suspend fun saveFinishedActivity(d: JSONObject): Boolean {
        val type = ActivityType.entries.firstOrNull { it.raw == d.optString("type") } ?: return true
        if (!d.has("startedAt") || !d.has("endedAt")) return true
        val start = d.optDouble("startedAt"); val end = d.optDouble("endedAt")
        val coords = d.optJSONArray("coords") ?: JSONArray()
        val route = (0 until coords.length()).mapNotNull { i ->
            coords.optJSONArray(i)?.takeIf { it.length() == 2 }?.let { LatLng(it.getDouble(0), it.getDouble(1)) }
        }
        val splitsJson = d.optJSONArray("splits") ?: JSONArray()
        val splits = (0 until splitsJson.length()).mapNotNull { i ->
            splitsJson.optJSONArray(i)?.takeIf { it.length() == 2 }?.let { ActivitySplit(it.getDouble(0), it.getDouble(1).toInt()) }
        }
        val profileJson = d.optJSONArray("profile") ?: JSONArray()
        val profile = (0 until profileJson.length()).mapNotNull { i ->
            profileJson.optJSONArray(i)?.takeIf { it.length() == 2 }?.let { ElevationSample(it.getDouble(0), it.getDouble(1)) }
        }
        val distance = d.optDouble("distance", 0.0)
        val moving = d.optInt("movingSeconds")
        // A day on the slopes: runs and lifts worked out on the watch (the same SlopeAnalyzer).
        val slopes = d.optString("slopes").ifEmpty { null }?.let { runCatching { Gson().fromJson(it, SlopeStats::class.java) }.getOrNull() }
        // Kept — unless nothing was recorded at all.
        if (distance <= 0 && moving <= 0) return true
        val startDay = Instant.ofEpochMilli((start * 1000).toLong()).atZone(ZoneId.systemDefault()).toLocalDate()
        val activity = RecordedActivity(
            clientId = d.optString("clientId").ifEmpty { UUID.randomUUID().toString() },
            type = type.raw,
            date = startDay.toString(),
            startedAt = (start * 1000).toLong(),
            endedAt = (end * 1000).toLong(),
            movingSeconds = moving,
            elapsedSeconds = (end - start).toInt(),
            distanceMeters = distance,
            elevationGainMeters = d.optDouble("elevationGain", 0.0),
            elevationLossMeters = d.optDouble("elevationLoss", 0.0),
            elevationProfile = profile.ifEmpty { null },
            polyline = Polyline.encode(route),
            splits = splits,
            slopes = if (type.isSlope) slopes else null,
            indoor = if (d.optBoolean("indoor")) true else null,
        )
        ActivityStore.save(activity)
        // The Slopes card shows the last sport.
        if (type.isSlope) app.getSharedPreferences("trackstar_prefs", Context.MODE_PRIVATE).edit()
            .putString("slopesLastType", type.raw).apply()
        saveToHealth(activity)
        return true
    }

    /** Saves an activity to Health Connect when it's allowed (no prompt: this runs without the
     *  recorder open). */
    fun saveToHealth(activity: RecordedActivity) {
        if (!ready) return
        scope.launch {
            val health = HealthConnectManager(app)
            if (health.isAvailable) runCatching { if (health.hasWorkoutPermission()) health.saveWorkout(activity) }
        }
    }
}

package com.vasilisneo.trackstar.data.wear

// A gym workout going on both the phone and the watch: started on either, it starts on the other
// too, and a set logged, skipped or taken back on one shows on the other — so a set done on the
// watch can be opened here for its note. Each side keeps its own copy and sends a snapshot of every
// set it touched, stamped with when; the newer stamp wins per set. Finishing or discarding on one
// ends it on both, and the phone saves it (with the notes typed here). Watch side:
// wear/…/data/SessionLink.kt. iOS: Trackstar/Store/SessionLink.swift.

import android.content.Context
import androidx.compose.runtime.snapshotFlow
import com.vasilisneo.trackstar.data.api.ExerciseSet
import com.vasilisneo.trackstar.data.api.FrequencyValue
import com.vasilisneo.trackstar.data.api.ResistanceValue
import com.vasilisneo.trackstar.data.workout.ActiveWorkout
import com.vasilisneo.trackstar.ui.screens.main.workout.ActiveSessionViewModel
import com.vasilisneo.trackstar.ui.screens.main.workout.LoggedSet
import com.vasilisneo.trackstar.ui.screens.main.workout.formatDurationSecs
import com.vasilisneo.trackstar.ui.screens.main.workout.parseDurationSeconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

object SessionLink {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: ActiveSessionViewModel? = null
    private var changes: Job? = null
    /** Per set id: when it last changed, and what it looked like then (to spot a change made here). */
    private val stamps = mutableMapOf<String, Double>()
    private var signatures = mapOf<String, String>()
    private var applying = false
    private const val STALE_AFTER_S = 12 * 3600
    private const val FINISHED_KEY = "sessionLink.finished"

    private lateinit var prefs: android.content.SharedPreferences

    /** Workouts already over — a late snapshot can't bring them back. */
    private var finished: List<String>
        get() = prefs.getString(FINISHED_KEY, "")!!.split(",").filter { it.isNotEmpty() }
        set(v) { prefs.edit().putString(FINISHED_KEY, v.takeLast(50).joinToString(",")).apply() }
    private fun markFinished(id: String) { if (id !in finished) finished = finished + id }

    /** Links whichever workout is going here: started here, brought back, or started from the watch. */
    fun init(context: Context) {
        prefs = context.getSharedPreferences("trackstar_prefs", Context.MODE_PRIVATE)
        scope.launch {
            snapshotFlow { ActiveWorkout.session }.collect { vm ->
                if (vm != null && vm !== session) attach(vm)
                else if (vm == null && session != null) detach()
            }
        }
    }

    // MARK: The phone's workout → the watch

    /** A new one (no link yet) also opens on the watch. */
    @OptIn(FlowPreview::class)
    private fun attach(vm: ActiveSessionViewModel) {
        val isNew = vm.watchLinkId == null
        if (isNew) vm.watchLinkId = UUID.randomUUID().toString()
        session = vm
        stamps.clear()
        signatures = currentSignatures(vm)
        changes?.cancel()
        changes = scope.launch {
            snapshotFlow { currentSignatures(vm) }.debounce(250).collect { localChange() }
        }
        scope.launch {
            // The plan's exercises first (a new workout loads them).
            snapshotFlow { vm.isLoading }.first { !it }
            if (session !== vm) return@launch
            if (isNew) WearBridge.openOnWatch()
            publish(urgent = true)
        }
    }

    private fun detach() {
        session = null
        changes?.cancel(); changes = null
        stamps.clear()
        signatures = emptyMap()
    }

    /** The workout was finished (saved) or discarded here: the watch ends it too. */
    fun phoneEnded(vm: ActiveSessionViewModel, saved: Boolean) {
        val id = vm.watchLinkId ?: return
        if (id in finished) return
        if (session === vm) localChange(send = false)
        markFinished(id)
        WearBridge.sendPhoneSession(snapshot(vm, if (saved) "saved" else "discarded"), urgent = true)
        if (session === vm) detach()
    }

    private fun localChange(send: Boolean = true) {
        val vm = session ?: return
        if (applying) return
        val now = System.currentTimeMillis() / 1000.0
        val current = currentSignatures(vm)
        var changed = false
        for ((id, sig) in current) if (signatures[id] != sig) { stamps[id] = now; changed = true }
        signatures = current
        if (changed && send) publish(urgent = true)
    }

    private fun publish(urgent: Boolean) {
        val vm = session ?: return
        WearBridge.sendPhoneSession(snapshot(vm, null), urgent)
    }

    private fun currentSignatures(vm: ActiveSessionViewModel): Map<String, String> =
        vm.exercises.flatMap { it.sets.orEmpty() }.mapNotNull { set ->
            val id = set.id ?: return@mapNotNull null
            val status = if (id in vm.skippedSetIds) "skipped" else if (vm.loggedSets.containsKey(id)) "done" else "none"
            id to "$status|${vm.loggedSets[id] ?: ""}"
        }.toMap()

    private fun snapshot(vm: ActiveSessionViewModel, ended: String?): JSONObject {
        val sets = JSONArray()
        vm.exercises.forEachIndexed { ei, exercise ->
            exercise.sets.orEmpty().forEachIndexed { si, set ->
                val id = set.id ?: return@forEachIndexed
                val stamp = stamps[id] ?: return@forEachIndexed
                val e = JSONObject().put("e", ei).put("s", si).put("t", stamp)
                val logged = vm.loggedSets[id]
                when {
                    id in vm.skippedSetIds -> e.put("st", "skipped")
                    logged != null -> {
                        e.put("st", "done")
                        logged.frequencyValue.reps?.let { e.put("reps", it) }
                        logged.frequencyValue.duration?.let { e.put("dur", parseDurationSeconds(it)) }
                        logged.frequencyValue.distance?.let { e.put("distance", it) }
                        logged.resistanceValue.weight?.takeIf { it.isNotBlank() }?.let { e.put("weight", it) }
                        logged.resistanceValue.bandLevel?.takeIf { it.isNotBlank() }?.let { e.put("band", it) }
                    }
                    else -> e.put("st", "none")
                }
                sets.put(e)
            }
        }
        val p = JSONObject()
            .put("id", vm.watchLinkId ?: "")
            .put("planSessionId", vm.planSessionId)
            .put("title", vm.title)
            .put("startedAt", vm.startedAt / 1000.0)
            .put("updatedAt", System.currentTimeMillis() / 1000.0)
            .put("sets", sets)
            // So the watch can build the workout even when it isn't one of today's.
            .put("exercises", WearBridge.exercisesPayload(vm.exercises))
        if (ended != null) p.put("ended", ended)
        return p
    }

    // MARK: The watch's workout → here

    fun receiveWatch(d: JSONObject) {
        val id = d.optString("id").ifEmpty { return }
        if (id in finished || !d.has("startedAt")) return
        if (d.has("ended")) { scope.launch { endFromWatch(d) }; return }
        val vm = session
        if (vm != null && vm.watchLinkId == id) {
            apply(d, vm)
        } else if (vm == null && System.currentTimeMillis() / 1000.0 - d.optDouble("updatedAt", d.optDouble("startedAt")) < STALE_AFTER_S) {
            startFromWatch(d)
        }
    }

    /** Started on the watch: the planned session starts here too, with the watch's start time —
     *  minimised to its card on Home. */
    private fun startFromWatch(d: JSONObject) {
        val planId = d.optString("planSessionId").ifEmpty { return }
        val startedAtMs = (d.optDouble("startedAt") * 1000).toLong()
        val date = Instant.ofEpochMilli(startedAtMs).atZone(ZoneId.systemDefault()).toLocalDate()
        val vm = ActiveSessionViewModel(date, planId, startedAtOverrideMs = startedAtMs)
        vm.watchLinkId = d.optString("id")
        ActiveWorkout.session = vm
        ActiveWorkout.showFull = false
        // Its sets once the plan has loaded.
        scope.launch {
            snapshotFlow { vm.isLoading }.first { !it }
            if (session === vm) apply(d, vm)
        }
    }

    private fun apply(d: JSONObject, vm: ActiveSessionViewModel) {
        applying = true
        try {
            val entries = d.optJSONArray("sets") ?: JSONArray()
            val now = System.currentTimeMillis() / 1000.0
            for (i in 0 until entries.length()) {
                val e = entries.getJSONObject(i)
                val set = vm.exercises.getOrNull(e.optInt("e", -1))?.sets?.getOrNull(e.optInt("s", -1)) ?: continue
                val setId = set.id ?: continue
                val stamp = e.optDouble("t", 0.0)
                if (stamp <= (stamps[setId] ?: 0.0)) continue
                stamps[setId] = stamp
                val fresh = now - stamp < maxOf(set.restSeconds ?: 0, 5)
                when (e.optString("st")) {
                    "done" -> vm.applyFromWatch(set, logged(e, set), skipped = false, fresh = fresh)
                    "skipped" -> vm.applyFromWatch(set, null, skipped = true, fresh = fresh)
                    else -> vm.applyFromWatch(set, null, skipped = false, fresh = fresh)
                }
            }
        } finally {
            applying = false
            signatures = currentSignatures(vm)
        }
    }

    private fun logged(e: JSONObject, set: ExerciseSet): LoggedSet {
        val planned = set.frequencyValue
        val frequency = when {
            planned?.duration != null -> e.optInt("dur").takeIf { it > 0 }?.let { FrequencyValue(duration = formatDurationSecs(it)) }
                ?: FrequencyValue(duration = planned.duration)
            planned?.distance != null -> FrequencyValue(distance = e.optString("distance").ifEmpty { planned.distance })
            else -> FrequencyValue(reps = if (e.has("reps")) e.optInt("reps") else planned?.reps ?: 0)
        }
        val band = set.resistanceValue?.bandLevel
        val resistance = if (!band.isNullOrBlank()) ResistanceValue(bandLevel = e.optString("band").ifEmpty { band })
            else ResistanceValue(weight = e.optString("weight").ifEmpty { set.resistanceValue?.weight })
        return LoggedSet(frequency, resistance)
    }

    /** The watch finished or discarded the linked workout. Saved here from the copy on the phone
     *  (with its notes), whether Home is open or the app was woken in the background. False when
     *  the phone never had it — the caller then saves the watch's own record. */
    suspend fun endFromWatch(d: JSONObject): Boolean {
        val id = d.optString("id")
        if (id in finished) return true
        val live = session?.takeIf { it.watchLinkId == id }
        val vm = live ?: ActiveSessionViewModel.savedDraft()?.takeIf { it.watchLinkId == id }?.let { draft ->
            ActiveSessionViewModel(java.time.LocalDate.parse(draft.date), draft.sessionId, draft = draft)
        } ?: return false
        markFinished(id)
        apply(d, vm)
        val keep = d.optString("ended") == "saved" && vm.loggedCount > 0
        if (keep) {
            var saved = false
            vm.finish(onSaved = { saved = true })
            while (vm.isSaving) kotlinx.coroutines.delay(100)
            if (!saved) {
                // Not saved (no connection that the outbox could catch): it stays here to Finish again.
                return true
            }
            WearBridge.sessionSaved?.invoke()
        }
        if (live != null) ActiveWorkout.end() else { vm.end(); vm.dispose() }
        if (session === vm) detach()
        // The watch's Home shows it done.
        WearBridge.sendToday()
        return true
    }
}

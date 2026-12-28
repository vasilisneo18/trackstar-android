package com.vasilisneo.trackstar.wear.data

// A gym workout going on both the watch and the phone: started on either, it starts on the other
// too, and a set logged, skipped or taken back on one shows on the other (so it can be opened on the
// phone for a note). Each side keeps its own copy and sends a snapshot of every set it touched,
// stamped with when; the newer stamp wins per set. Finishing or discarding on one ends it on both;
// the phone saves it. iOS: TrackstarWatch Watch App/SessionLink.swift. Phone side:
// app/…/data/wear/SessionLink.kt.

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

object SessionLink {
    private lateinit var prefs: SharedPreferences
    private lateinit var app: Context
    private const val FINISHED_KEY = "sessionLink.finished"
    private const val STALE_AFTER_S = 12 * 3600

    fun init(context: Context) {
        app = context.applicationContext
        prefs = context.getSharedPreferences("watch", Context.MODE_PRIVATE)
    }

    /** Workouts already over — a late snapshot can't bring them back. */
    private var finished: List<String>
        get() = prefs.getString(FINISHED_KEY, "")!!.split(",").filter { it.isNotEmpty() }
        set(v) { prefs.edit().putString(FINISHED_KEY, v.takeLast(50).joinToString(",")).apply() }

    private fun markFinished(id: String) { if (id !in finished) finished = finished + id }

    // MARK: Here → the phone

    /** Sends the workout going here (after every set, on start). */
    fun publish() {
        val workout = WatchStore.active ?: return
        if (workout.linkId == null) return
        PhoneLink.pushContext("watchSession", snapshot(workout, WatchStore.startedAtMs ?: System.currentTimeMillis(), null))
    }

    /** The workout ended here ("saved" or "discarded"): the phone ends it too. */
    fun ended(workout: WatchWorkout, startedAtMs: Long, how: String) {
        val id = workout.linkId ?: return
        markFinished(id)
        PhoneLink.pushContext("watchSession", snapshot(workout, startedAtMs, how))
    }

    fun snapshot(workout: WatchWorkout, startedAtMs: Long, ended: String?): JSONObject {
        val sets = JSONArray()
        workout.exercises.forEachIndexed { ei, ex ->
            ex.sets.forEachIndexed { si, set ->
                val stamp = set.stamp ?: return@forEachIndexed
                val e = JSONObject().put("e", ei).put("s", si).put("t", stamp)
                    .put("st", if (set.isDone) "done" else if (set.skipped) "skipped" else "none")
                if (set.isDone) when (set.kind) {
                    SetKind.reps -> {
                        e.put("reps", set.reps)
                        if (set.band.isNotEmpty()) e.put("band", set.band) else if (set.weight.isNotEmpty()) e.put("weight", set.weight)
                    }
                    SetKind.duration -> e.put("dur", set.actualDurationSec ?: set.durationSec)
                    SetKind.distance -> e.put("distance", set.distance)
                }
                sets.put(e)
            }
        }
        // The workout itself too, so the phone can start the same one if it hasn't got it.
        val exercises = JSONArray(workout.exercises.map { ex ->
            JSONObject().put("name", ex.name).put("groupId", ex.groupId ?: "").put("sets", JSONArray(ex.sets.map { s ->
                JSONObject().put("kind", s.kind.name).put("reps", s.reps).put("weight", s.weight).put("band", s.band)
                    .put("durationSec", s.durationSec).put("distance", s.distance).put("label", s.label)
                    .put("restSeconds", s.restSeconds)
            }))
        })
        val p = JSONObject().put("id", workout.linkId ?: "").put("planSessionId", workout.planSessionId ?: "")
            .put("title", workout.title).put("startedAt", startedAtMs / 1000.0)
            .put("updatedAt", System.currentTimeMillis() / 1000.0).put("sets", sets).put("exercises", exercises)
        if (ended != null) p.put("ended", ended)
        return p
    }

    // MARK: The phone → here

    fun receivePhone(d: JSONObject) {
        val id = d.optString("id").ifEmpty { return }
        if (id in finished || !d.has("startedAt")) return
        val started = d.optDouble("startedAt")
        val store = WatchStore
        d.optString("ended").ifEmpty { null }?.let { how ->
            markFinished(id)
            if (store.active?.linkId == id) store.endFromPhone(saved = how == "saved")
            return
        }
        val entries = d.optJSONArray("sets") ?: JSONArray()
        val active = store.active
        if (active != null && active.linkId == id) {
            apply(entries, active)?.let { store.applyFromPhone(it) }
        } else if (active == null && !ActivityRecorder.isActive &&
            System.currentTimeMillis() / 1000.0 - d.optDouble("updatedAt", started) < STALE_AFTER_S) {
            // Started on the phone: the same workout starts here.
            val workout = PhoneLink.decode(d).copy(linkId = id)
            store.adoptFromPhone(apply(entries, workout) ?: workout, (started * 1000).toLong(), app)
        }
    }

    /** The phone's newer sets applied, or null when nothing changed. */
    private fun apply(entries: JSONArray, workout: WatchWorkout): WatchWorkout? {
        var changed = false
        val now = System.currentTimeMillis() / 1000.0
        val exercises = workout.exercises.map { it.copy(sets = it.sets.toMutableList()) }
        for (i in 0 until entries.length()) {
            val e = entries.getJSONObject(i)
            val ei = e.optInt("e", -1); val si = e.optInt("s", -1); val stamp = e.optDouble("t", 0.0)
            val sets = exercises.getOrNull(ei)?.sets as? MutableList<WatchSet> ?: continue
            val set = sets.getOrNull(si) ?: continue
            if (stamp <= (set.stamp ?: 0.0)) continue
            sets[si] = when (e.optString("st")) {
                "done" -> {
                    // Just logged on the phone: the rest runs here too.
                    if (set.restSeconds > 0 && now - stamp < set.restSeconds) {
                        WatchStore.restRequest = WatchStore.RestRequest(((stamp + set.restSeconds) * 1000).toLong(), set.restSeconds)
                    }
                    set.copy(
                        stamp = stamp,
                        reps = if (e.has("reps")) e.optInt("reps") else set.reps,
                        weight = e.optString("weight").ifEmpty { set.weight },
                        band = e.optString("band").ifEmpty { set.band },
                        actualDurationSec = if (e.has("dur")) e.optInt("dur") else set.actualDurationSec,
                        label = "", isDone = true, skipped = false,
                    )
                }
                "skipped" -> set.copy(stamp = stamp, isDone = false, skipped = true)
                else -> set.copy(stamp = stamp, isDone = false, skipped = false, actualDurationSec = null)
            }
            changed = true
        }
        return if (changed) workout.copy(exercises = exercises) else null
    }
}

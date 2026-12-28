package com.vasilisneo.trackstar.wear.data

// The watch's state: today's planned sessions (from the phone) and the workout in progress. Both
// are saved on the watch, so the plan shows without the phone nearby and a workout carries on if
// the app is restarted mid-session. iOS: TrackstarWatch Watch App/WatchStore.swift.

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.vasilisneo.trackstar.wear.ui.WatchTheme
import java.time.LocalDate
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

object WatchStore {
    private lateinit var prefs: SharedPreferences
    private val gson = Gson()

    /** Today's planned sessions, in the plan's order. Empty = rest day (or no plan from the phone yet). */
    var sessions by mutableStateOf<List<WatchWorkout>>(emptyList())
        private set
    /** The day the sessions are for (yyyy-MM-dd); yesterday's are dropped. */
    var sessionsDay by mutableStateOf("")
        private set
    /** Set once the phone has sent anything, so "Open Trackstar on your phone" shows until then. */
    var hasHeardFromPhone by saved(false) { v -> if (ready) prefs.edit().putBoolean(HEARD, v).apply() }

    var active by mutableStateOf<WatchWorkout?>(null)
        private set
    var startedAtMs by mutableStateOf<Long?>(null)
        private set
    /** Exercises put off with "Do it later" (the bench was busy): the workout comes back to them
     *  once the rest are done. Logging one of their sets makes it a normal exercise again. */
    var laterIds by mutableStateOf<Set<String>>(emptySet())
        private set

    var watchSteps by mutableStateOf(0)
        private set
    /** The day the watch's count is for, so a count read late last night doesn't show this morning. */
    var watchStepsDay by mutableStateOf("")
        private set
    var phoneSteps by mutableStateOf(0)
        private set
    var phoneStepsDay by mutableStateOf("")
        private set
    var stepGoal by mutableStateOf(10_000)
    /** From the phone's Activity, Indoor and Slopes cards; null until the phone has sent them. */
    var activity by saved<ActivitySummary?>(null) { v -> save(ACTIVITY, v) }
    var indoor by saved<IndoorSummary?>(null) { v -> save(INDOOR, v) }
    var slopes by saved<SlopesSummary?>(null) { v -> save(SLOPES, v) }

    var themeRaw by saved(WatchTheme.Midnight.raw) { v -> if (ready) prefs.edit().putString(THEME, v).apply() }
    val theme: WatchTheme get() = WatchTheme.of(themeRaw)

    /** The account's plan from the phone (free, bronze, silver, gold): the colour of the logo. */
    var plan by saved("free") { v -> if (ready) prefs.edit().putString(PLAN, v).apply() }

    /** A set just logged on the phone: the workout screen runs its rest here too. */
    data class RestRequest(val endsAtMs: Long, val totalSec: Int)
    var restRequest by mutableStateOf<RestRequest?>(null)

    val isRunning: Boolean get() = active != null

    /** Today's steps: the higher of the watch's own count and the phone's last count (the phone's
     *  Health Connect also has the steps walked without the watch on). */
    val todaySteps: Int get() {
        val today = todayKey
        return maxOf(if (watchStepsDay == today) watchSteps else 0, if (phoneStepsDay == today) phoneSteps else 0)
    }

    /** Today's sessions, or none when they're from another day. */
    val todaySessions: List<WatchWorkout> get() = if (sessionsDay == todayKey) sessions else emptyList()

    val todayKey: String get() = LocalDate.now().toString()

    private var ready = false

    /** Compose state that runs `onSet` (saving it) whenever it's set. */
    private class Saved<T>(initial: T, private val onSet: (T) -> Unit) : ReadWriteProperty<Any?, T> {
        private val state = mutableStateOf(initial)
        override fun getValue(thisRef: Any?, property: KProperty<*>): T = state.value
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) { state.value = value; onSet(value) }
    }
    private fun <T> saved(initial: T, onSet: (T) -> Unit) = Saved(initial, onSet)
    private const val SESSIONS = "sessions"; private const val DAY = "sessionsDay"; private const val HEARD = "heard"
    private const val ACTIVE = "active"; private const val STARTED = "startedAt"; private const val THEME = "theme"
    private const val PLAN = "plan"; private const val LATER = "later"; private const val ACTIVITY = "activity"
    private const val INDOOR = "indoor"; private const val SLOPES = "slopes"
    private const val PHONE_STEPS = "phoneSteps"; private const val PHONE_STEPS_DAY = "phoneStepsDay"

    fun init(context: Context) {
        prefs = context.getSharedPreferences("watch", Context.MODE_PRIVATE)
        sessions = load(SESSIONS, object : TypeToken<List<WatchWorkout>>() {}) ?: emptyList()
        sessionsDay = prefs.getString(DAY, "") ?: ""
        hasHeardFromPhone = prefs.getBoolean(HEARD, false)
        active = load(ACTIVE, object : TypeToken<WatchWorkout>() {})
        startedAtMs = prefs.getLong(STARTED, 0L).takeIf { it > 0 }
        laterIds = load(LATER, object : TypeToken<Set<String>>() {}) ?: emptySet()
        themeRaw = prefs.getString(THEME, WatchTheme.Midnight.raw) ?: WatchTheme.Midnight.raw
        plan = prefs.getString(PLAN, "free") ?: "free"
        activity = load(ACTIVITY, object : TypeToken<ActivitySummary>() {})
        indoor = load(INDOOR, object : TypeToken<IndoorSummary>() {})
        slopes = load(SLOPES, object : TypeToken<SlopesSummary>() {})
        phoneSteps = prefs.getInt(PHONE_STEPS, 0)
        phoneStepsDay = prefs.getString(PHONE_STEPS_DAY, "") ?: ""
        ready = true
        if (active == null) { setStarted(null); setLater(emptySet()) }
    }

    fun setSessions(list: List<WatchWorkout>, day: String) {
        sessions = list; sessionsDay = day
        save(SESSIONS, list); prefs.edit().putString(DAY, day).apply()
    }

    fun setPhoneSteps(steps: Int, day: String) {
        phoneSteps = steps; phoneStepsDay = day
        prefs.edit().putInt(PHONE_STEPS, steps).putString(PHONE_STEPS_DAY, day).apply()
    }

    fun updateWatchSteps(steps: Int) {
        watchSteps = steps; watchStepsDay = todayKey
    }

    private fun storeActive(w: WatchWorkout?) { active = w; save(ACTIVE, w) }
    private fun setStarted(ms: Long?) {
        startedAtMs = ms
        if (ready) prefs.edit().putLong(STARTED, ms ?: 0L).apply()
    }
    private fun setLater(ids: Set<String>) { laterIds = ids; save(LATER, ids) }

    private fun markDone(planSessionId: String?) {
        val id = planSessionId ?: return
        if (sessions.none { it.planSessionId == id }) return
        setSessions(sessions.map { if (it.planSessionId == id) it.copy(doneToday = true) else it }, sessionsDay)
    }

    /** Starts a workout here — and on the phone too (SessionLink). */
    fun start(workout: WatchWorkout, context: Context) {
        val now = System.currentTimeMillis()
        storeActive(workout.copy(linkId = java.util.UUID.randomUUID().toString()))
        setStarted(now)
        setLater(emptySet())
        SessionLink.publish()
        WorkoutManager.start(context, now)
    }

    /** The phone started a workout: the same one goes here, with the Health Services exercise behind it. */
    fun adoptFromPhone(workout: WatchWorkout, startedAtMs: Long, context: Context) {
        storeActive(workout)
        setStarted(startedAtMs)
        setLater(emptySet())
        WorkoutManager.start(context, startedAtMs)
    }

    /** Sets logged, skipped or taken back on the phone. */
    fun applyFromPhone(workout: WatchWorkout) {
        if (active?.linkId != workout.linkId) return
        storeActive(workout)
    }

    /** The phone finished (saved) or discarded the workout. */
    fun endFromPhone(saved: Boolean) {
        if (saved) markDone(active?.planSessionId)
        storeActive(null); setStarted(null); setLater(emptySet())
        restRequest = null
        WorkoutManager.end(keep = saved)
    }

    /** Logs the exercise's next set with what was actually done. */
    fun log(exerciseId: String, setId: String, reps: Int? = null, weightKg: Double? = null, heldSec: Int? = null) {
        val workout = active ?: return
        storeActive(workout.updatingSet(exerciseId, setId) { s ->
            s.copy(
                reps = reps ?: s.reps,
                weight = if (weightKg != null && s.band.isEmpty() && weightKg > 0) WatchFormat.weight(weightKg) else s.weight,
                actualDurationSec = heldSec ?: s.actualDurationSec,
                label = "",          // the target line now shows what was done
                isDone = true,
                skipped = false,
                stamp = nowStamp(),
            )
        })
        setLater(laterIds - exerciseId)
        SessionLink.publish()
    }

    /** Puts exercises off ("Do it later"): nothing is skipped, the workout just comes back to them. */
    fun doLater(exerciseIds: List<String>) = setLater(laterIds + exerciseIds)

    /** Skips a set: it counts as handled, with nothing logged. */
    fun skip(exerciseId: String, setId: String) {
        val workout = active ?: return
        storeActive(workout.updatingSet(exerciseId, setId) { it.copy(skipped = true, stamp = nowStamp()) })
        SessionLink.publish()
    }

    /** Takes back the exercise's last logged or skipped set. */
    fun undoLast(exerciseId: String) {
        val workout = active ?: return
        val ex = workout.exercises.firstOrNull { it.id == exerciseId } ?: return
        val last = ex.sets.lastOrNull { it.isHandled } ?: return
        storeActive(workout.updatingSet(exerciseId, last.id) {
            it.copy(isDone = false, skipped = false, actualDurationSec = null, stamp = nowStamp())
        })
        SessionLink.publish()
    }

    /** Ends the workout: sends it to the phone (which saves it to the history), or drops it.
     *  The phone (if it has the workout too) ends it as well. */
    fun finish(keep: Boolean) {
        val start = startedAtMs ?: System.currentTimeMillis()
        active?.let { workout ->
            val saved = keep && workout.completedSets > 0
            if (saved) {
                val duration = ((System.currentTimeMillis() - start) / 1000).toInt()
                PhoneLink.sendFinished(workout, start, duration)
                markDone(workout.planSessionId)
            }
            SessionLink.ended(workout, start, if (saved) "saved" else "discarded")
        }
        storeActive(null); setStarted(null); setLater(emptySet())
        restRequest = null
        WorkoutManager.end(keep)
    }

    private fun nowStamp() = System.currentTimeMillis() / 1000.0

    // MARK: Demo (simulator screenshots without a phone)

    /** `--es watchDemo home | homeDone | active | rest | finish | timed | timedRunning` (and the
     *  activity screens, see TrackstarApp). Debug builds only. */
    fun seedDemo(mode: String) {
        val demo = WatchWorkout(title = "Upper Body", exercises = listOf(
            WatchExercise(name = "Bench Press", sets = List(3) { WatchSet(reps = 8, weight = "60", label = "8 × 60 kg", restSeconds = 90) }),
            WatchExercise(name = "Plank", sets = List(2) { WatchSet(kind = SetKind.duration, durationSec = 45, label = "45s", restSeconds = 30) }),
            WatchExercise(name = "Pull-ups", sets = List(3) { WatchSet(reps = 10, label = "10 reps", restSeconds = 60) }),
        ), planSessionId = "demo-1")
        sessions = listOf(demo, WatchWorkout(title = "Evening Mobility", exercises = listOf(
            WatchExercise(name = "Hip Flexor Stretch", sets = listOf(WatchSet(kind = SetKind.duration, durationSec = 60, label = "1m"))),
        ), planSessionId = "demo-2"))
        sessionsDay = todayKey
        hasHeardFromPhone = true
        watchSteps = 6_420; watchStepsDay = todayKey
        activity = ActivitySummary(18_340.0, ActivitySummary.Latest("Run", "run", 5_240.0, 1_602,
            System.currentTimeMillis() - 86_400_000))
        indoor = IndoorSummary(2, 7_800.0)
        slopes = SlopesSummary(34, 8_250.0, "ski")
        active = null
        if (mode == "homeDone") {
            val sets = { n: Int -> List(n) { WatchSet(reps = 10, label = "10 reps") } }
            sessions = listOf(WatchWorkout(title = "Upper Body", exercises = listOf(
                WatchExercise(name = "Bench Press", sets = sets(4)),
                WatchExercise(name = "Overhead Press", sets = sets(3)),
                WatchExercise(name = "Incline Dumbbell Press", sets = sets(3)),
                WatchExercise(name = "Lateral Raise", sets = sets(3)),
                WatchExercise(name = "Triceps Pushdown", sets = sets(3)),
            ), planSessionId = "demo-1", doneToday = true))
            activity = activity?.copy(weekMeters = 57_800.0)
        }
        if (mode !in setOf("active", "rest", "finish", "timed", "timedRunning")) return
        var running = demo.copy(linkId = null)
        fun doneAll(e: Int) { running = running.copy(exercises = running.exercises.mapIndexed { i, ex ->
            if (i == e) ex.copy(sets = ex.sets.map { it.copy(isDone = true, stamp = 1.0) }) else ex }) }
        val first = running.exercises[0]
        running = running.updatingSet(first.id, first.sets[0].id) { it.copy(isDone = true, stamp = 1.0) }
        if (mode.startsWith("timed")) doneAll(0)
        if (mode == "finish") running.exercises.indices.forEach { doneAll(it) }
        active = running
        startedAtMs = System.currentTimeMillis() - 754_000
    }

    // MARK: Saving

    private fun save(key: String, value: Any?) {
        if (!ready) return
        prefs.edit().apply { if (value == null) remove(key) else putString(key, gson.toJson(value)) }.apply()
    }

    private fun <T> load(key: String, type: TypeToken<T>): T? =
        prefs.getString(key, null)?.let { runCatching { gson.fromJson<T>(it, type.type) }.getOrNull() }
}

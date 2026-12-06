package com.vasilisneo.trackstar.data.weight

// Weigh-ins for the Weight widget (GET/POST /api/weight, DELETE /api/weight/{date}, PUT /api/weight/goal).
// Kept on the phone per user, so the widget shows straight away and offline; changes made offline
// are sent on the next refresh. Mirrors iOS's Store/WeightStore.swift.

import android.content.Context
import com.vasilisneo.trackstar.data.api.NetworkClient
import com.vasilisneo.trackstar.data.api.WeightEntry
import com.vasilisneo.trackstar.data.api.WeightGoal
import com.vasilisneo.trackstar.data.api.WeightLog
import com.vasilisneo.trackstar.data.auth.AuthTokenHolder
import com.vasilisneo.trackstar.data.health.HealthConnectManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlin.math.roundToLong

/** Everything the Weight screens show. */
data class WeightState(
    val entries: List<WeightEntry> = emptyList(),
    val heightCm: Double? = null,
    val targetWeightKg: Double? = null,
    val targetDate: String? = null,
    val age: Int? = null,
    val gender: String? = null,
    val activityLevel: String? = null,
    val bodyFatPercent: Double? = null,
    val muscularBuild: Boolean = false,
    val profileWeightKg: Double? = null,
    val hasLoaded: Boolean = false,
) {
    val latest: WeightEntry? get() = entries.lastOrNull()
    val profile: WeightProfile get() = WeightProfile(heightCm, age, gender)
    /** Before any weigh-in, the profile's weight stands in (for BMI too). */
    val currentWeightKg: Double? get() = latest?.weightKg ?: profileWeightKg?.takeIf { it > 0 }
    val currentBmi: Double? get() = currentWeightKg?.let { WeightMath.bmi(it, heightCm) }
    val bodyFatCategory: BodyFatCategory? get() = bodyFatPercent?.let { BodyFatCategory.of(it, profile.isFemale) }
    val goal: WeightGoal get() = WeightGoal(targetWeightKg, targetDate, activityLevel, bodyFatPercent, muscularBuild)
    fun caloriePlan(goal: WeightGoal = this.goal): CaloriePlan? = WeightMath.caloriePlan(latest?.weightKg, goal, profile)
    fun change(days: Int): Double? = WeightMath.change(entries, days)
}

object WeightStore {
    private val api get() = NetworkClient.weightApi
    private lateinit var appContext: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val flushLock = Mutex()

    private val _state = MutableStateFlow(WeightState())
    val state: StateFlow<WeightState> = _state

    private var loadedUser: String? = null
    /** Weigh-ins (and deletions, null) not on the server yet, by date. */
    private val pending = LinkedHashMap<String, Double?>()
    /** A goal change not on the server yet. */
    private var pendingGoal: WeightGoal? = null

    // Deletions kept apart: Gson leaves null map values out.
    private data class Saved(val log: WeightLog, val pending: Map<String, Double>?, val pendingDeletes: List<String>?, val pendingGoal: WeightGoal?)

    fun init(context: Context) {
        appContext = context.applicationContext
        WeightFormat.metric = appContext.getSharedPreferences("trackstar_prefs", Context.MODE_PRIVATE).getBoolean("useMetricUnits", true)
    }

    // MARK: Loading

    /** The saved copy for this user (once), then the server's. */
    suspend fun refresh() {
        WeightFormat.metric = appContext.getSharedPreferences("trackstar_prefs", Context.MODE_PRIVATE).getBoolean("useMetricUnits", true)
        ensureLoaded() ?: return
        flushPending()
        flushGoal()
        runCatching { api.log() }.getOrNull()?.takeIf { it.isSuccessful }?.body()?.let { apply(it); save() }
        _state.value = _state.value.copy(hasLoaded = true)
    }

    fun reset() {
        _state.value = WeightState()
        loadedUser = null; pending.clear(); pendingGoal = null
    }

    // MARK: Changes

    /** Adds or replaces the weigh-in for `day`; saved on the phone straight away, then sent. */
    fun log(kg: Double, day: LocalDate) {
        ensureLoaded() ?: return
        val date = day.toString()
        val rounded = (kg * 10).roundToLong() / 10.0
        val list = _state.value.entries.filter { it.date != date } + WeightEntry(date, rounded)
        _state.value = _state.value.copy(entries = list.sortedBy { it.date })
        pending[date] = rounded
        save()
        scope.launch {
            flushPending()
            HealthConnectManager(appContext).saveWeight(rounded, day)
        }
    }

    fun delete(entry: WeightEntry) {
        _state.value = _state.value.copy(entries = _state.value.entries.filter { it.date != entry.date })
        pending[entry.date] = null
        save()
        scope.launch { flushPending() }
    }

    /** Saves the goal on the phone straight away, then sends it. */
    fun setGoal(goal: WeightGoal) {
        ensureLoaded() ?: return
        val g = if (goal.targetWeightKg == null) goal.copy(targetDate = null) else goal
        applyGoal(g)
        pendingGoal = g
        save()
        scope.launch { flushGoal() }
    }

    /** Weigh-ins from Health Connect (e.g. a smart scale) on days not logged here yet. Returns how
     *  many were added. */
    suspend fun importFromHealth(): Int {
        ensureLoaded() ?: return 0
        val samples = HealthConnectManager(appContext).weights(LocalDate.now().minusYears(2))
        val known = _state.value.entries.map { it.date }.toSet()
        val added = samples.filterKeys { it.toString() !in known }
            .map { (day, kg) -> WeightEntry(day.toString(), (kg * 10).roundToLong() / 10.0) }
        if (added.isEmpty()) return 0
        added.forEach { pending[it.date] = it.weightKg }
        _state.value = _state.value.copy(entries = (_state.value.entries + added).sortedBy { it.date })
        save()
        flushPending()
        return added.size
    }

    private fun applyGoal(goal: WeightGoal) {
        _state.value = _state.value.copy(
            targetWeightKg = goal.targetWeightKg?.let { (it * 10).roundToLong() / 10.0 },
            targetDate = goal.targetDate,
            activityLevel = goal.activityLevel ?: _state.value.activityLevel,
            bodyFatPercent = goal.bodyFatPercent,
            muscularBuild = goal.muscularBuild ?: _state.value.muscularBuild,
        )
    }

    private suspend fun flushGoal() = flushLock.withLock {
        val goal = pendingGoal ?: return@withLock
        try {
            val r = api.setGoal(goal)
            pendingGoal = null
            r.body()?.takeIf { r.isSuccessful }?.let { apply(it) }
        } catch (e: IOException) {
            return@withLock   // offline: try again on the next refresh
        } catch (e: Exception) {
            pendingGoal = null
        }
        save()
    }

    private suspend fun flushPending() = flushLock.withLock {
        for ((date, kg) in pending.toMap()) {
            try {
                val r = if (kg != null) api.save(WeightEntry(date, kg)) else api.delete(date)
                pending.remove(date)   // sent, or refused (a bad value) — don't retry forever
                r.body()?.takeIf { r.isSuccessful }?.let { apply(it) }
            } catch (e: IOException) {
                break   // offline: try again on the next refresh
            } catch (e: Exception) {
                pending.remove(date)
            }
        }
        save()
    }

    /** The server's log, with my weigh-ins it hasn't got yet kept on top. */
    private fun apply(log: WeightLog) {
        val byDate = (log.entries ?: emptyList()).associateBy { it.date }.toMutableMap()
        for ((date, kg) in pending) if (kg != null) byDate[date] = WeightEntry(date, kg) else byDate.remove(date)
        _state.value = _state.value.copy(
            entries = byDate.values.sortedBy { it.date },
            heightCm = log.heightCm, targetWeightKg = log.targetWeightKg, targetDate = log.targetDate,
            age = log.age, gender = log.gender, activityLevel = log.activityLevel,
            bodyFatPercent = log.bodyFatPercent, muscularBuild = log.muscularBuild ?: false,
            profileWeightKg = log.profileWeightKg,
        )
        pendingGoal?.let { applyGoal(it) }
    }

    // MARK: On the phone

    /** The signed-in user, restoring their saved copy the first time. Null when signed out. */
    private fun ensureLoaded(): String? {
        val userId = AuthTokenHolder.userId ?: return null
        if (loadedUser != userId) restore(userId)
        return userId
    }

    private fun file(userId: String) = File(File(appContext.filesDir, "Weight"), "weight-$userId.json")

    private fun restore(userId: String) {
        loadedUser = userId
        pending.clear(); pendingGoal = null
        _state.value = WeightState()
        val saved = runCatching { NetworkClient.gson.fromJson(file(userId).readText(), Saved::class.java) }.getOrNull() ?: return
        saved.pending?.let { pending.putAll(it) }
        saved.pendingDeletes?.forEach { pending[it] = null }
        pendingGoal = saved.pendingGoal
        apply(saved.log)
    }

    private fun save() {
        val userId = loadedUser ?: return
        val s = _state.value
        val log = WeightLog(s.heightCm, s.targetWeightKg, s.targetDate, s.age, s.gender, s.activityLevel,
            s.bodyFatPercent, s.muscularBuild, s.entries, s.profileWeightKg)
        val saves = pending.filterValues { it != null }.mapValues { it.value!! }
        val deletes = pending.filterValues { it == null }.keys.toList()
        val json = NetworkClient.gson.toJson(Saved(log, saves, deletes, pendingGoal))
        scope.launch(Dispatchers.IO) {
            runCatching {
                val f = file(userId)
                f.parentFile?.mkdirs()
                val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.writeText(json)
                tmp.renameTo(f)
            }
        }
    }
}

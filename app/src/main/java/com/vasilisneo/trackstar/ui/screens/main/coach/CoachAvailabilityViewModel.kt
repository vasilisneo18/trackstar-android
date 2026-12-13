package com.vasilisneo.trackstar.ui.screens.main.coach

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vasilisneo.trackstar.data.api.CreateSlotRequest
import com.vasilisneo.trackstar.data.api.SlotResponse
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.workout.BookingRepository
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

// Coach side of booking: manage the slots you offer, laid out like the weekly plan — a week bar at
// the bottom and per-day tabs up top. repo is constructor-injected (secondary Application
// constructor for the viewModel() factory) so it's testable.
class CoachAvailabilityViewModel(
    app: Application,
    private val repo: BookingRepository,
) : AndroidViewModel(app) {

    constructor(app: Application) : this(app, BookingRepository())

    var slots by mutableStateOf<List<SlotResponse>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set

    // Week + day selection, mirroring WeeklyPlanViewModel so the UI can reuse DayTabPill/WeekNavigationBar.
    var weekStart by mutableStateOf(LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
        private set
    var selectedDay by mutableStateOf(LocalDate.now().dayOfWeek)
        private set

    val weekDays: List<LocalDate>
        get() = (0..6).map { weekStart.plusDays(it.toLong()) }

    // The concrete date of the selected weekday within the current week.
    val selectedDate: LocalDate
        get() = weekStart.plusDays((selectedDay.value - DayOfWeek.MONDAY.value).toLong())

    // Slots on the selected day, earliest start first.
    val slotsForSelectedDay: List<SlotResponse>
        get() = slots.filter { it.date == selectedDate.toString() }.sortedBy { it.startTime }

    // Does the given weekday (in the current week) have any slots? Drives the day-tab dot.
    fun hasSlots(day: DayOfWeek): Boolean {
        val date = weekStart.plusDays((day.value - DayOfWeek.MONDAY.value).toLong()).toString()
        return slots.any { it.date == date && !it.isCancelled }
    }

    fun goToDay(date: LocalDate) { selectedDay = date.dayOfWeek }
    fun goToPreviousWeek() = showWeek(weekStart.minusWeeks(1))
    fun goToNextWeek() = showWeek(weekStart.plusWeeks(1))

    // A new week opens on its Monday — or on today when it's the current week.
    private fun showWeek(start: LocalDate) {
        weekStart = start
        val today = LocalDate.now()
        selectedDay = if (today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) == start) today.dayOfWeek else DayOfWeek.MONDAY
    }
    fun clearError() { errorMessage = null }

    // Select an arbitrary date (from the calendar view); keeps week + day in sync so the week view
    // reflects the same choice when toggled back.
    fun selectDate(date: LocalDate) {
        weekStart = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        selectedDay = date.dayOfWeek
    }

    fun sessionCountOn(date: LocalDate): Int = slots.count { it.date == date.toString() && !it.isCancelled }

    init { fetch() }

    fun fetch() {
        viewModelScope.launch {
            // Paint cached slots first so the schedule renders instantly, then refresh from the network.
            if (slots.isEmpty()) repo.cachedMySlots()?.let { slots = it }
            isLoading = slots.isEmpty()
            // Cancelled ones too: they stay on the schedule, marked, with the reason.
            when (val r = repo.mySlots(includeCancelled = true)) {
                is ApiResult.Success -> slots = r.data
                is ApiResult.Error -> errorMessage = r.message
            }
            isLoading = false
        }
    }

    // date defaults to the selected day; repeatWeeks > 1 repeats the slot weekly for that many weeks.
    // days (ISO, 1 = Monday): one on each of them in each week from date; just date's own day sends none.
    fun addSlot(
        startTime: String,
        endTime: String,
        capacity: Int,
        title: String?,
        notes: String?,
        repeatWeeks: Int = 1,
        days: List<Int> = emptyList(),
        date: LocalDate = selectedDate,
        onDone: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            errorMessage = null
            val req = CreateSlotRequest(
                date.toString(), startTime, endTime, capacity.coerceAtLeast(1),
                title?.ifBlank { null }, notes?.ifBlank { null }, repeatWeeks.coerceAtLeast(1),
                daysOfWeek = days.takeUnless { it.isEmpty() || it == listOf(date.dayOfWeek.value) },
            )
            when (val r = repo.createSlot(req)) {
                is ApiResult.Success -> { fetch(); onDone(true) }
                is ApiResult.Error -> { errorMessage = r.message; onDone(false) }
            }
        }
    }

    // "Cancel this session" — remove just this dated occurrence (booked athletes are told, with the
    // reason when given, and can rebook).
    fun deleteSlot(id: String, reason: String? = null) {
        // It stays on the schedule, marked cancelled; then confirm on the server.
        slots = slots.map { if (it.id == id) it.copy(cancelled = true, cancelReason = reason?.trim()?.ifEmpty { null }) else it }
        viewModelScope.launch { repo.deleteSlot(id, reason); fetch() }
    }

    /** Undo a cancellation; the server says if it can't (it has already started). */
    fun restoreSlot(id: String) {
        viewModelScope.launch {
            when (val r = repo.restoreSlot(id)) {
                is ApiResult.Success -> fetch()
                is ApiResult.Error -> errorMessage = r.message
            }
        }
    }

    /** Takes a cancelled session off the schedule for good. */
    fun removeCancelled(id: String) {
        slots = slots.filterNot { it.id == id }
        viewModelScope.launch { repo.deleteSlot(id) }
    }

    // "Delete permanently" — remove this occurrence and all future weeks of its recurring series.
    fun deleteSlotSeries(id: String, reason: String? = null) {
        viewModelScope.launch {
            when (val r = repo.deleteSlotSeries(id, reason)) {
                is ApiResult.Success -> fetch() // count of removed slots is server-side; refetch to reflect
                is ApiResult.Error -> errorMessage = r.message
            }
        }
    }

    // "Edit session" — change time/capacity/title of one slot (booked athletes are notified server-side).
    fun editSlot(id: String, date: String, startTime: String, endTime: String, capacity: Int, title: String?, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            errorMessage = null
            val req = CreateSlotRequest(date, startTime, endTime, capacity.coerceAtLeast(1), title?.ifBlank { null }, null, 1)
            when (val r = repo.updateSlot(id, req)) {
                is ApiResult.Success -> { fetch(); onDone(true) }
                is ApiResult.Error -> { errorMessage = r.message; onDone(false) }
            }
        }
    }
}

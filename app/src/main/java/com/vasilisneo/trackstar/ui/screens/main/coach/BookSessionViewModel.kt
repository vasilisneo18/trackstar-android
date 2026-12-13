package com.vasilisneo.trackstar.ui.screens.main.coach

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vasilisneo.trackstar.data.api.SlotResponse
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.workout.BookingRepository
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

// Athlete side of booking: browse the linked coach's upcoming slots and book/cancel, laid out like
// the weekly plan — a week bar at the bottom and per-day tabs up top. repo is constructor-injected
// (secondary Application constructor for the viewModel() factory).
class BookSessionViewModel(
    app: Application,
    private val repo: BookingRepository,
) : AndroidViewModel(app) {

    constructor(app: Application) : this(app, BookingRepository())

    var available by mutableStateOf<List<SlotResponse>>(emptyList())
        private set
    /** Sessions the coach cancelled while the athlete was booked (with the reason), until dismissed. */
    var cancelled by mutableStateOf<List<SlotResponse>>(emptyList())
        private set
    /** Who the client is booking with (business, gym, logo) and their cancellation rule. */
    var coach by mutableStateOf<com.vasilisneo.trackstar.data.api.BookingProfile?>(null)
        private set
    var isLoading by mutableStateOf(false)
        private set
    var busySlotId by mutableStateOf<String?>(null) // slot currently being booked/cancelled
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set

    // Week + day selection, mirroring WeeklyPlanViewModel so the UI reuses DayTabPill/WeekNavigationBar.
    var weekStart by mutableStateOf(LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
        private set
    var selectedDay by mutableStateOf(LocalDate.now().dayOfWeek)
        private set

    val weekDays: List<LocalDate>
        get() = (0..6).map { weekStart.plusDays(it.toLong()) }

    val selectedDate: LocalDate
        get() = weekStart.plusDays((selectedDay.value - DayOfWeek.MONDAY.value).toLong())

    // A slot is in the past once its start time has passed — still shown, but faded and not bookable.
    fun isPast(slot: SlotResponse): Boolean {
        val now = java.time.LocalDateTime.now()
        val today = now.toLocalDate().toString()
        val nowHHmm = "%02d:%02d".format(now.hour, now.minute)
        return slot.date < today || (slot.date == today && slot.startTime <= nowHHmm)
    }

    // Slots on the selected day, earliest start first (past ones sink to the top as they're earliest).
    // A cancelled one the athlete was booked on shows as their own card instead.
    val slotsForSelectedDay: List<SlotResponse>
        get() {
            val mine = cancelled.map { it.id }.toSet()
            return available.filter { it.date == selectedDate.toString() && it.id !in mine }.sortedBy { it.startTime }
        }

    // Does the given weekday (in the current week) have any slots? Drives the day-tab dot.
    fun hasSlots(day: DayOfWeek): Boolean {
        val date = weekStart.plusDays((day.value - DayOfWeek.MONDAY.value).toLong()).toString()
        return available.any { it.date == date && !it.isCancelled }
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

    // Select an arbitrary date (from the calendar view); keeps week + day in sync.
    fun selectDate(date: LocalDate) {
        weekStart = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        selectedDay = date.dayOfWeek
    }

    fun sessionCountOn(date: LocalDate): Int = available.count { it.date == date.toString() && !it.isCancelled }

    val myBookings: List<SlotResponse>
        get() = available.filter { it.bookedByMe }

    init { fetch() }

    fun fetch() {
        viewModelScope.launch {
            // Paint cached slots first so the week renders instantly, then refresh from the network.
            if (available.isEmpty()) repo.cachedAvailableSlots()?.let { available = it }
            isLoading = available.isEmpty()
            // Cancelled ones too, so their day says so.
            when (val r = repo.availableSlots(includeCancelled = true)) {
                is ApiResult.Success -> available = r.data + pastBookings(r.data)
                is ApiResult.Error -> errorMessage = r.message
            }
            isLoading = false
            (repo.coachBookingProfile() as? ApiResult.Success)?.data?.let { if (it.offered == true) coach = it }
            (repo.cancelledBookings() as? ApiResult.Success)?.let { cancelled = it.data }
        }
    }

    // The open list starts today, so a past day would say "No sessions": add the athlete's own
    // earlier bookings (shown as Completed).
    private suspend fun pastBookings(open: List<SlotResponse>): List<SlotResponse> {
        val today = LocalDate.now().toString()
        val ids = open.map { it.id }.toSet()
        return (repo.myBookings() as? ApiResult.Success)?.data.orEmpty()
            .filter { it.date < today && it.id !in ids && !it.isCancelled }
            .map { it.copy(bookedByMe = true) }
    }

    /** The coach is closed on the selected day (holidays…), if so. */
    val closureForSelectedDay: com.vasilisneo.trackstar.data.api.BookingClosure?
        get() = coach?.closureOn(selectedDate.toString())

    /** The athlete has seen a cancelled session (dismissed it, or is rebooking). */
    fun dismissCancelled(slot: SlotResponse) {
        cancelled = cancelled.filterNot { it.id == slot.id }
        viewModelScope.launch { repo.dismissCancelled(slot.id) }
    }

    fun book(slotId: String) {
        if (busySlotId != null) return
        viewModelScope.launch {
            busySlotId = slotId
            errorMessage = null
            when (val r = repo.book(slotId)) {
                is ApiResult.Success -> replaceSlot(r.data)
                is ApiResult.Error -> errorMessage = r.message
            }
            busySlotId = null
        }
    }

    fun cancel(slotId: String) {
        if (busySlotId != null) return
        viewModelScope.launch {
            busySlotId = slotId
            errorMessage = null
            when (val r = repo.cancel(slotId)) {
                is ApiResult.Success -> replaceSlot(r.data)
                is ApiResult.Error -> errorMessage = r.message
            }
            busySlotId = null
        }
    }

    // Swap the updated slot back into the list so remaining/bookedByMe reflect immediately.
    private fun replaceSlot(updated: SlotResponse) {
        available = available.map { if (it.id == updated.id) updated else it }
    }
}

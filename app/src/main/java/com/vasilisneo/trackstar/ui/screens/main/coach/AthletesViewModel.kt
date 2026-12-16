package com.vasilisneo.trackstar.ui.screens.main.coach

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vasilisneo.trackstar.data.api.ProfileResponse
import com.vasilisneo.trackstar.data.api.SlotResponse
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.auth.TokenStore
import com.vasilisneo.trackstar.data.workout.AthleteRepository
import com.vasilisneo.trackstar.data.workout.BookingRepository
import com.vasilisneo.trackstar.ui.components.initialsFrom
import com.vasilisneo.trackstar.ui.screens.main.stats.localDate
import com.vasilisneo.trackstar.ui.screens.main.workout.weekIdentifierFor
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

// This week's plan-vs-done snapshot for one athlete, shown as pills on the roster card.
// hasSessionToday: does this athlete have a session planned for today's weekday?
data class AthleteWeeklySummary(
    val plannedCount: Int,
    val completedCount: Int,
    val hasSessionToday: Boolean = false,
    /** Per day of the week, Monday first (the Team this week bars). */
    val plannedByDay: List<Int> = List(7) { 0 },
    val completedByDay: List<Int> = List(7) { 0 },
) {
    /** Sessions planned before today that weren't done (one done on another day makes up for one). */
    fun missed(beforeDay: Int): Int =
        (plannedByDay.take(beforeDay).sum() - completedByDay.take(beforeDay).sum()).coerceAtLeast(0)
}

/** A client the coach should look at, for the Needs attention widget. missed == 0: no plan this week. */
data class AthleteAttention(val athlete: ProfileResponse, val missed: Int)

// Ports iOS's AthletesViewModel: loads the coach's roster and, per athlete, counts this week's
// planned sessions and completed sessions (API-first — no local cache yet).
// repo is constructor-injected so tests can supply a fake and exercise the roster + weekly-summary
// logic without the network. The secondary (Application) constructor is the one Compose's
// viewModel() factory resolves at runtime.
class AthletesViewModel(
    app: Application,
    private val repo: AthleteRepository,
) : AndroidViewModel(app) {

    constructor(app: Application) : this(app, AthleteRepository())

    private val tokenStore = TokenStore(app)
    private val bookingRepo = BookingRepository()

    var athletes by mutableStateOf<List<ProfileResponse>>(emptyList())
        private set
    var weeklySummaries by mutableStateOf<Map<String, AthleteWeeklySummary>>(emptyMap())
        private set
    // True until the cache or the network has answered, so a coach with athletes never sees the
    // new-coach intro flash in on the first frame.
    var isLoading by mutableStateOf(true)
        private set

    // The coach's next booked session (has attendees) at/after now — the "coming up" quick-info.
    var nextUpcomingSession by mutableStateOf<SlotResponse?>(null)
        private set
    /** The coach's own slots, for the Session booking widget's numbers. */
    var coachSlots by mutableStateOf<List<SlotResponse>>(emptyList())
        private set

    /** The sessions the coach runs today, in order. */
    val todaySlots: List<SlotResponse> get() {
        val today = LocalDate.now().toString()
        return coachSlots.filter { it.date == today }.sortedBy { it.startTime }
    }

    /** Booked places on today's sessions. */
    val bookedToday: Int get() {
        val today = LocalDate.now().toString()
        return coachSlots.filter { it.date == today }.sumOf { (it.capacity - it.remaining).coerceAtLeast(0) }
    }

    /** Free places on sessions in the next seven days. */
    val openSpotsThisWeek: Int get() {
        val today = LocalDate.now().toString()
        val end = LocalDate.now().plusDays(7).toString()
        return coachSlots.filter { it.date >= today && it.date < end }.sumOf { it.remaining }
    }

    /** Sessions this client is booked on this week (Monday to Sunday), for the Team rows. */
    fun bookedThisWeek(athleteId: String): Int {
        val start = LocalDate.now().with(java.time.DayOfWeek.MONDAY)
        val from = start.toString()
        val to = start.plusDays(7).toString()
        return coachSlots.count { s -> s.date >= from && s.date < to && s.attendees.orEmpty().any { it.athleteId == athleteId } }
    }

    /** The client's next booked session, now or later — for their page in the carousel. */
    fun nextBooking(athleteId: String): SlotResponse? {
        val now = java.time.LocalDateTime.now()
        val today = now.toLocalDate().toString()
        val nowHHmm = "%02d:%02d".format(now.hour, now.minute)
        return coachSlots
            .filter { s -> s.attendees.orEmpty().any { it.athleteId == athleteId } }
            .filter { it.date > today || (it.date == today && it.endTime > nowHHmm) }
            .minByOrNull { it.date + it.startTime }
    }

    // This week's team totals — completed and planned across the roster.
    val finishedSessionsCount: Int
        get() = weeklySummaries.values.sumOf { it.completedCount }
    val plannedSessionsCount: Int
        get() = weeklySummaries.values.sumOf { it.plannedCount }
    /** Today's place in the week, Monday = 0. */
    val todayIndex: Int get() = LocalDate.now().dayOfWeek.value - 1
    /** The roster's planned and done sessions per day, Monday first. */
    val teamPlannedByDay: List<Int> get() = (0 until 7).map { d -> weeklySummaries.values.sumOf { it.plannedByDay[d] } }
    val teamCompletedByDay: List<Int> get() = (0 until 7).map { d -> weeklySummaries.values.sumOf { it.completedByDay[d] } }

    /** Clients falling behind this week, the most missed sessions first, then those with no plan. */
    val needsAttention: List<AthleteAttention> get() {
        val today = todayIndex
        return athletes.mapNotNull { a ->
            val s = a.id?.let { weeklySummaries[it] } ?: return@mapNotNull null
            // Only from what the client shares: missed needs their plan and their history.
            val missed = if (a.sharesPlan && a.sharesHistory) s.missed(today) else 0
            when {
                missed > 0 -> AthleteAttention(a, missed)
                a.sharesPlan && s.plannedCount == 0 -> AthleteAttention(a, 0)
                else -> null
            }
        }.sortedWith(compareByDescending<AthleteAttention> { it.missed > 0 }.thenByDescending { it.missed })
    }

    // How many athletes have at least one session planned for today.
    val athletesWithSessionTodayCount: Int
        get() = weeklySummaries.values.count { it.hasSessionToday }

    val userInitials: String = initialsFrom(
        listOfNotNull(tokenStore.firstName?.ifBlank { null }, tokenStore.lastName?.ifBlank { null })
            .joinToString(" ").ifBlank { null }
    )

    /** For the booking setup's business name. */
    val coachName: String = listOfNotNull(tokenStore.firstName?.ifBlank { null }, tokenStore.lastName?.ifBlank { null })
        .joinToString(" ")

    init {
        fetch()
        // A booking push while the app is open: reload the Session booking widget and Team rows.
        viewModelScope.launch {
            com.vasilisneo.trackstar.data.push.PushEvents.bookingsChanged.collect { fetchUpcomingSession() }
        }
    }

    fun fetch() {
        viewModelScope.launch {
            // Paint from cache first (stale-while-revalidate) so the roster + pills are on screen
            // from the first frame — no empty state, no spinner, no reflow when the network lands.
            if (athletes.isEmpty()) {
                repo.cachedRoster()?.let { cached ->
                    athletes = cached
                    seedSummariesFromCache()
                }
            }
            isLoading = athletes.isEmpty()
            when (val r = repo.getAthletes()) {
                is ApiResult.Success -> {
                    athletes = r.data
                    fetchSummaries()
                }
                is ApiResult.Error -> Unit // keep stale roster on failure
            }
            isLoading = false
        }
        fetchUpcomingSession()
    }

    private fun fetchUpcomingSession() {
        // Its own request, so the booking widget isn't waiting on the slots.
        viewModelScope.launch { BookingProfileStore.load() }
        viewModelScope.launch {
            // Cached slots first, then network — same instant-paint reasoning as the roster.
            if (nextUpcomingSession == null) {
                bookingRepo.cachedMySlots()?.filterNot { it.isCancelled }?.let { nextUpcomingSession = pickUpcoming(it); coachSlots = it }
            }
            // Cancelled sessions stay on the schedule but don't run — none of the counts use them.
            val slots = (bookingRepo.mySlots() as? ApiResult.Success)?.data.orEmpty().filterNot { it.isCancelled }
            nextUpcomingSession = pickUpcoming(slots)
            coachSlots = slots
        }
    }

    // The soonest slot at/after now that has at least one booking — the coach's "coming up".
    private fun pickUpcoming(slots: List<SlotResponse>): SlotResponse? {
        val now = java.time.LocalDateTime.now()
        val today = now.toLocalDate().toString()
        val nowHHmm = "%02d:%02d".format(now.hour, now.minute)
        return slots
            // "Has a booking" = an athlete attends. Use attendees OR a decremented remaining, since
            // the backend doesn't always keep both in sync.
            .filter { (it.capacity - it.remaining) > 0 || !it.attendees.isNullOrEmpty() }
            .filter { it.date > today || (it.date == today && it.startTime >= nowHHmm) }
            .minByOrNull { it.date + it.startTime }
    }

    // Paints this week's planned/completed pills from the cached batch summary (no network).
    private suspend fun seedSummariesFromCache() {
        val weekId = weekIdentifierFor(LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
        repo.cachedAthleteSummaries(weekId)?.let { cached ->
            if (cached.isNotEmpty()) weeklySummaries = cached.toSummaryMap()
        }
    }

    // Removes the athlete (optimistically off the roster, then DELETE on the backend). Called after
    // the swipe-revealed Remove button + confirmation dialog (iOS-style).
    fun removeAthlete(id: String) {
        athletes = athletes.filterNot { it.id == id }
        viewModelScope.launch { repo.removeAthlete(id) }
    }

    // One call for the whole roster's week totals (was two calls per athlete).
    private fun fetchSummaries() {
        val weekStart = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekId = weekIdentifierFor(weekStart)
        viewModelScope.launch {
            (repo.getAthleteSummaries(weekId, weekStart.toString()) as? ApiResult.Success)?.let {
                weeklySummaries = it.data.toSummaryMap()
            }
        }
    }
}

private fun List<com.vasilisneo.trackstar.data.api.AthleteSummaryResponse>.toSummaryMap(): Map<String, AthleteWeeklySummary> =
    mapNotNull { s ->
        s.athleteId?.let {
            it to AthleteWeeklySummary(
                s.plannedCount, s.completedCount, s.hasSessionToday,
                plannedByDay = s.plannedByDay?.takeIf { d -> d.size == 7 } ?: List(7) { 0 },
                completedByDay = s.completedByDay?.takeIf { d -> d.size == 7 } ?: List(7) { 0 },
            )
        }
    }.toMap()

// iOS UserProfile.fullName / initials, computed from the profile DTO.
val ProfileResponse.fullName: String
    get() = listOfNotNull(firstName?.ifBlank { null }, lastName?.ifBlank { null }).joinToString(" ").ifBlank { email ?: "Athlete" }

val ProfileResponse.athleteInitials: String
    get() = initialsFrom(listOfNotNull(firstName?.ifBlank { null }, lastName?.ifBlank { null }).joinToString(" ").ifBlank { null })

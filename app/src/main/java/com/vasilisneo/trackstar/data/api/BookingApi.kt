package com.vasilisneo.trackstar.data.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

// Session booking (/api/coach/slots for coaches, /api/bookings for athletes). See the backend
// BookingController for the endpoint shapes.
interface BookingApi {

    // Coach — booking setup (business, gym, logo, rules, client alerts).
    @GET("coach/booking-profile")
    suspend fun bookingProfile(): Response<BookingProfile>

    @PUT("coach/booking-profile")
    suspend fun saveBookingProfile(@Body body: BookingProfileUpdate): Response<BookingProfile>

    // Athlete — who they book with; offered = false when there's nothing to book.
    @GET("bookings/coach-profile")
    suspend fun coachBookingProfile(): Response<BookingProfile>

    // Coach — manage availability.
    @POST("coach/slots")
    suspend fun createSlot(@Body body: CreateSlotRequest): Response<SlotResponse>

    @GET("coach/slots")
    // includeCancelled also returns the ones the coach cancelled (marked, with the reason).
    suspend fun mySlots(@Query("includeCancelled") includeCancelled: Boolean? = null): Response<List<SlotResponse>>

    // Cancel a session; booked athletes are told (with the reason, when given) and can rebook.
    @DELETE("coach/slots/{slotId}")
    suspend fun deleteSlot(@Path("slotId") slotId: String, @Query("reason") reason: String? = null): Response<MessageResponse>

    // Edit time/capacity/title of one slot (reuses the create request shape; repeatWeeks ignored).
    @PUT("coach/slots/{slotId}")
    suspend fun updateSlot(@Path("slotId") slotId: String, @Body body: CreateSlotRequest): Response<SlotResponse>

    // Delete this occurrence and all future ones in the same recurring series.
    @DELETE("coach/slots/{slotId}/future")
    suspend fun deleteSlotSeries(@Path("slotId") slotId: String, @Query("reason") reason: String? = null): Response<MessageResponse>

    // Undo a cancellation: athletes still waiting on it get their place back and are told.
    @POST("coach/slots/{slotId}/restore")
    suspend fun restoreSlot(@Path("slotId") slotId: String): Response<SlotResponse>

    // Coach — closed days (holidays…): nobody can book on them; cancelBooked cancels what's booked.
    @POST("coach/booking-profile/closures")
    suspend fun addClosure(@Body body: BookingClosureRequest): Response<BookingProfile>

    @DELETE("coach/booking-profile/closures/{closureId}")
    suspend fun removeClosure(@Path("closureId") closureId: String): Response<BookingProfile>

    // Athlete — browse + book the linked coach's slots.
    @GET("bookings/available")
    suspend fun availableSlots(@Query("includeCancelled") includeCancelled: Boolean? = null): Response<List<SlotResponse>>

    @GET("bookings")
    suspend fun myBookings(): Response<List<SlotResponse>>

    @POST("bookings/{slotId}")
    suspend fun book(@Path("slotId") slotId: String): Response<SlotResponse>

    @DELETE("bookings/{slotId}")
    suspend fun cancel(@Path("slotId") slotId: String): Response<SlotResponse>

    // Sessions the coach cancelled while the athlete was booked, until they rebook or dismiss them.
    @GET("bookings/cancelled")
    suspend fun cancelledBookings(): Response<List<SlotResponse>>

    @DELETE("bookings/cancelled/{slotId}")
    suspend fun dismissCancelled(@Path("slotId") slotId: String): Response<MessageResponse>
}

data class CreateSlotRequest(
    val date: String,        // "yyyy-MM-dd"
    val startTime: String,   // "HH:mm"
    val endTime: String,     // "HH:mm"
    val capacity: Int,
    val title: String?,
    val notes: String?,
    val repeatWeeks: Int = 1, // 1 = just this date; N = repeat weekly for N weeks
    // ISO weekdays (1 = Monday): one session on each, in each week from `date` (null = `date` only).
    val daysOfWeek: List<Int>? = null,
)

data class SlotResponse(
    val id: String,
    val coachId: String?,
    val coachName: String?,
    val date: String,
    val startTime: String,
    val endTime: String,
    val capacity: Int,
    val remaining: Int,
    val full: Boolean,
    val bookedByMe: Boolean,
    val title: String?,
    val notes: String?,
    val attendees: List<Attendee>?,
    /** Cancelled by the coach (only when cancelled ones were asked for). */
    val cancelled: Boolean? = null,
    /** The coach's reason, when they gave one (or the closed days' label). */
    val cancelReason: String? = null,
) {
    val isCancelled: Boolean get() = cancelled == true
}

data class Attendee(val athleteId: String?, val name: String?)

/** A coach's session-booking setup. The coach gets all of it; a client gets what Book a session
 *  shows (offered = false when their coach doesn't take bookings). iOS: CoachBookingProfile. */
data class BookingProfile(
    val offered: Boolean? = null,
    val coachId: String? = null,
    val coachName: String? = null,
    val businessName: String? = null,
    val gymName: String? = null,
    val address: String? = null,
    val logoUrl: String? = null,
    val bookAheadDays: Int? = null,
    val cancelCutoffHours: Int? = null,
    // Coach only
    val setUp: Boolean? = null,
    val enabled: Boolean? = null,
    val notifyNewSlots: Boolean? = null,
    val notifySpotOpen: Boolean? = null,
    val timeZone: String? = null,
    /** Days the coach is closed (holidays…) that aren't over yet; nobody can book on them. */
    val closures: List<BookingClosure>? = null,
    /** After adding closed days: how many booked sessions were cancelled. */
    val cancelledCount: Int? = null,
) {
    /** The closure covering this day ("yyyy-MM-dd"), if the coach is closed then. */
    fun closureOn(date: String): BookingClosure? = closures?.firstOrNull { it.covers(date) }

    /** Set up and switched on: clients can book. */
    val isLive: Boolean get() = setUp == true && enabled != false

    /** The name clients know the business by. */
    val displayName: String get() = listOfNotNull(businessName, coachName).map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: ""
}

/** Days a coach is closed, e.g. "Christmas holidays" 24 Dec – 2 Jan (both inclusive). iOS: BookingClosure. */
data class BookingClosure(
    val id: String,
    val startDate: String,   // "yyyy-MM-dd"
    val endDate: String,     // "yyyy-MM-dd"
    val label: String,
) {
    fun covers(date: String): Boolean = startDate <= date && date <= endDate

    /** "Thu 25 Dec" or "Wed 24 Dec – Fri 2 Jan". */
    val rangeText: String get() {
        val f = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.ENGLISH)
        fun fmt(d: String) = runCatching { java.time.LocalDate.parse(d).format(f) }.getOrDefault(d)
        return if (endDate == startDate) fmt(startDate) else "${fmt(startDate)} – ${fmt(endDate)}"
    }

    /** The day after it ends, "Monday, 29 December" — when sessions are back. */
    val reopenText: String get() = runCatching {
        java.time.LocalDate.parse(endDate).plusDays(1).format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM", java.util.Locale.ENGLISH))
    }.getOrDefault(endDate)
}

/** Closed days to add; cancelBooked also cancels the sessions already booked on them (label = reason). */
data class BookingClosureRequest(val startDate: String, val endDate: String, val label: String, val cancelBooked: Boolean)

/** A change to the booking setup; only the fields set are sent (Gson omits nulls). setUp = true
 *  finishes the setup and switches booking on; enabled switches it on or off. */
data class BookingProfileUpdate(
    val businessName: String? = null,
    val gymName: String? = null,
    val address: String? = null,
    val logoId: String? = null,
    val removeLogo: Boolean? = null,
    val bookAheadDays: Int? = null,
    val cancelCutoffHours: Int? = null,
    val notifyNewSlots: Boolean? = null,
    val notifySpotOpen: Boolean? = null,
    val timeZone: String? = null,
    val enabled: Boolean? = null,
    val setUp: Boolean? = null,
)

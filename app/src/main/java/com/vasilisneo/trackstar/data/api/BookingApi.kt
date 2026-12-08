package com.vasilisneo.trackstar.data.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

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
    suspend fun mySlots(): Response<List<SlotResponse>>

    @DELETE("coach/slots/{slotId}")
    suspend fun deleteSlot(@Path("slotId") slotId: String): Response<MessageResponse>

    // Edit time/capacity/title of one slot (reuses the create request shape; repeatWeeks ignored).
    @PUT("coach/slots/{slotId}")
    suspend fun updateSlot(@Path("slotId") slotId: String, @Body body: CreateSlotRequest): Response<SlotResponse>

    // Delete this occurrence and all future ones in the same recurring series.
    @DELETE("coach/slots/{slotId}/future")
    suspend fun deleteSlotSeries(@Path("slotId") slotId: String): Response<MessageResponse>

    // Athlete — browse + book the linked coach's slots.
    @GET("bookings/available")
    suspend fun availableSlots(): Response<List<SlotResponse>>

    @GET("bookings")
    suspend fun myBookings(): Response<List<SlotResponse>>

    @POST("bookings/{slotId}")
    suspend fun book(@Path("slotId") slotId: String): Response<SlotResponse>

    @DELETE("bookings/{slotId}")
    suspend fun cancel(@Path("slotId") slotId: String): Response<SlotResponse>
}

data class CreateSlotRequest(
    val date: String,        // "yyyy-MM-dd"
    val startTime: String,   // "HH:mm"
    val endTime: String,     // "HH:mm"
    val capacity: Int,
    val title: String?,
    val notes: String?,
    val repeatWeeks: Int = 1, // 1 = just this date; N = repeat weekly for N weeks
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
)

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
) {
    /** Set up and switched on: clients can book. */
    val isLive: Boolean get() = setUp == true && enabled != false

    /** The name clients know the business by. */
    val displayName: String get() = listOfNotNull(businessName, coachName).map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: ""
}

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

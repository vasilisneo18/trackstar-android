package com.vasilisneo.trackstar.data.workout

import com.vasilisneo.trackstar.data.api.CreateSlotRequest
import com.vasilisneo.trackstar.data.api.MessageResponse
import com.vasilisneo.trackstar.data.api.NetworkClient
import com.vasilisneo.trackstar.data.api.SlotResponse
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.auth.apiCall
import com.vasilisneo.trackstar.data.local.cachePeek
import com.vasilisneo.trackstar.data.local.cachedRead

// Session booking: coach availability (create/list/delete slots) and athlete bookings (browse the
// linked coach's slots, book, cancel, list my bookings). API-first, like the other repos. `open`
// so view-model tests can substitute a fake.
open class BookingRepository {
    private val api = NetworkClient.bookingApi

    // Coach — booking setup
    // Cached (and refreshed by every save) so the coach tab paints the booking widget as it is —
    // cover photo and all — instead of the plain one first.
    open suspend fun bookingProfile(): ApiResult<com.vasilisneo.trackstar.data.api.BookingProfile> =
        cachedRead("bookingProfile") { apiCall { api.bookingProfile() } }

    open suspend fun cachedBookingProfile(): com.vasilisneo.trackstar.data.api.BookingProfile? = cachePeek("bookingProfile")

    // A saved change refreshes the cache too. Not cachedRead: offline, a save must fail, not return
    // the cached profile as if it had worked.
    private suspend fun rememberProfile(r: ApiResult<com.vasilisneo.trackstar.data.api.BookingProfile>) {
        val data = (r as? ApiResult.Success)?.data ?: return
        cachedRead("bookingProfile") { ApiResult.Success(data) }
    }

    open suspend fun saveBookingProfile(update: com.vasilisneo.trackstar.data.api.BookingProfileUpdate): ApiResult<com.vasilisneo.trackstar.data.api.BookingProfile> =
        apiCall { api.saveBookingProfile(update.copy(timeZone = java.util.TimeZone.getDefault().id)) }.also { rememberProfile(it) }

    // Cached so Home's Book card paints the coach's own card (cover photo) at once, not the plain one.
    open suspend fun coachBookingProfile(): ApiResult<com.vasilisneo.trackstar.data.api.BookingProfile> =
        cachedRead("coachBookingProfile") { apiCall { api.coachBookingProfile() } }

    open suspend fun cachedCoachBookingProfile(): com.vasilisneo.trackstar.data.api.BookingProfile? = cachePeek("coachBookingProfile")

    // Coach
    open suspend fun createSlot(request: CreateSlotRequest): ApiResult<SlotResponse> =
        apiCall { api.createSlot(request) }

    /** includeCancelled (the schedule) also returns cancelled sessions; cached apart, so Home's
     *  instant paint never shows one. */
    open suspend fun mySlots(includeCancelled: Boolean = false): ApiResult<List<SlotResponse>> =
        if (includeCancelled) cachedRead("mySlotsAll") { apiCall { api.mySlots(true) } }
        else cachedRead("mySlots") { apiCall { api.mySlots() } }

    // Last cached slots, no network — for painting the coach's "coming up" instantly.
    open suspend fun cachedMySlots(): List<SlotResponse>? = cachePeek("mySlots")

    /** Booked athletes are told, with the reason when there is one. */
    open suspend fun deleteSlot(slotId: String, reason: String? = null): ApiResult<MessageResponse> =
        apiCall { api.deleteSlot(slotId, reason?.trim()?.ifEmpty { null }) }

    open suspend fun updateSlot(slotId: String, request: CreateSlotRequest): ApiResult<SlotResponse> =
        apiCall { api.updateSlot(slotId, request) }

    open suspend fun deleteSlotSeries(slotId: String, reason: String? = null): ApiResult<MessageResponse> =
        apiCall { api.deleteSlotSeries(slotId, reason?.trim()?.ifEmpty { null }) }

    open suspend fun restoreSlot(slotId: String): ApiResult<SlotResponse> =
        apiCall { api.restoreSlot(slotId) }

    open suspend fun addClosure(request: com.vasilisneo.trackstar.data.api.BookingClosureRequest): ApiResult<com.vasilisneo.trackstar.data.api.BookingProfile> =
        apiCall { api.addClosure(request) }.also { rememberProfile(it) }

    open suspend fun removeClosure(closureId: String): ApiResult<com.vasilisneo.trackstar.data.api.BookingProfile> =
        apiCall { api.removeClosure(closureId) }.also { rememberProfile(it) }

    // Athlete
    open suspend fun availableSlots(includeCancelled: Boolean = false): ApiResult<List<SlotResponse>> =
        if (includeCancelled) cachedRead("availableSlotsAll") { apiCall { api.availableSlots(true) } }
        else cachedRead("availableSlots") { apiCall { api.availableSlots() } }

    open suspend fun cachedAvailableSlots(): List<SlotResponse>? = cachePeek("availableSlots")

    open suspend fun myBookings(): ApiResult<List<SlotResponse>> =
        cachedRead("myBookings") { apiCall { api.myBookings() } }

    open suspend fun cachedMyBookings(): List<SlotResponse>? = cachePeek("myBookings")

    open suspend fun book(slotId: String): ApiResult<SlotResponse> =
        apiCall { api.book(slotId) }

    open suspend fun cancel(slotId: String): ApiResult<SlotResponse> =
        apiCall { api.cancel(slotId) }

    open suspend fun cancelledBookings(): ApiResult<List<SlotResponse>> =
        apiCall { api.cancelledBookings() }

    open suspend fun dismissCancelled(slotId: String): ApiResult<MessageResponse> =
        apiCall { api.dismissCancelled(slotId) }
}

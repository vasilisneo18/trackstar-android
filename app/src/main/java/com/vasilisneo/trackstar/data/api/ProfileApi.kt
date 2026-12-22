package com.vasilisneo.trackstar.data.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT

// Protected profile endpoint (/api/profile). Requires the Bearer token, added by
// NetworkClient's auth interceptor.
interface ProfileApi {
    @GET("profile")
    suspend fun getProfile(): Response<ProfileResponse>

    /** The devices logged in to this account; `deviceId` marks this one. */
    @GET("profile/devices")
    suspend fun devices(@retrofit2.http.Query("deviceId") deviceId: String): Response<List<SignedInDevice>>

    /** Logs one of them out. */
    @retrofit2.http.DELETE("profile/devices/{id}")
    suspend fun signOutDevice(@retrofit2.http.Path("id") id: String): Response<MessageResponse>

    // Partial update — only non-null fields are applied server-side (UserService.updateProfile).
    @PUT("profile")
    suspend fun updateProfile(@Body request: UpdateProfileRequest): Response<ProfileResponse>
}

// Matches com.fitnessbook.dto.UserProfileResponse (subset used by the Profile screen).
data class ProfileResponse(
    val id: String?,
    val email: String?,
    val firstName: String?,
    val lastName: String?,
    val age: Int?,
    val role: String?,
    val gender: String?,
    val height: Double?,
    val weight: Double?,
    val targetWeight: Double?,
    val country: String?,
    val coachId: String? = null,
    val coachName: String?,
    val coachingSince: String?,
    val notifyOnOpenSlot: Boolean? = null,
    val bookingEnabled: Boolean? = null,        // this user's own coach setting
    val coachBookingEnabled: Boolean? = null,   // whether this user's linked coach offers booking
    val notifyPlanUpdates: Boolean? = null,
    val notifyComments: Boolean? = null,
    val notifySessionCompletions: Boolean? = null,
    val bronzeGrantsRemaining: Int? = null,   // coach: free Bronze grants left to give athletes
    val communityTermsAccepted: Boolean? = null,   // agreed to the community guidelines
    val newSlotAlerts: Boolean? = null,    // client: push when my coach adds sessions (on unless off)
    val openSpotAlerts: Boolean? = null,   // client: push when a full session frees a spot
    // What this athlete shares with their coach: the plan unless switched off; workout history,
    // diet and activities only once switched on. The server refuses the rest (403 not_shared).
    val sharePlanWithCoach: Boolean? = null,
    val shareHistoryWithCoach: Boolean? = null,
    val shareDietWithCoach: Boolean? = null,
    val shareActivitiesWithCoach: Boolean? = null,
    val shareProfileWithCoach: Boolean? = null,   // age, gender, height, weight
    val shareNotesWithCoach: Boolean? = null,     // exercise comments + set notes copied into the coach chat
    val grantedBy: String? = null,   // who a granted plan is from (a coach); null = Trackstar
) {
    val sharesProfile: Boolean get() = shareProfileWithCoach == true
    val sharesNotes: Boolean get() = shareNotesWithCoach == true
    val sharesPlan: Boolean get() = sharePlanWithCoach != false
    val sharesHistory: Boolean get() = shareHistoryWithCoach == true
    val sharesDiet: Boolean get() = shareDietWithCoach == true
    val sharesActivities: Boolean get() = shareActivitiesWithCoach == true
}

// Partial profile update — mirrors com.fitnessbook.dto.UpdateProfileRequest. Only non-null fields are
// serialized (Gson omits nulls) and applied server-side, so this doubles as a per-field patch.
data class UpdateProfileRequest(
    val firstName: String? = null,
    val lastName: String? = null,
    val age: Int? = null,
    val gender: String? = null,
    val height: Double? = null,
    val weight: Double? = null,
    val targetWeight: Double? = null,
    val country: String? = null,
    val role: String? = null,          // "athlete" | "coach"
    val notifyOnOpenSlot: Boolean? = null,
    val bookingEnabled: Boolean? = null,
    val notifyPlanUpdates: Boolean? = null,
    val notifyComments: Boolean? = null,
    val notifySessionCompletions: Boolean? = null,
    val newSlotAlerts: Boolean? = null,
    val openSpotAlerts: Boolean? = null,
    val sharePlanWithCoach: Boolean? = null,
    val shareHistoryWithCoach: Boolean? = null,
    val shareDietWithCoach: Boolean? = null,
    val shareActivitiesWithCoach: Boolean? = null,
    val shareProfileWithCoach: Boolean? = null,
    val shareNotesWithCoach: Boolean? = null,
)

package com.vasilisneo.trackstar.ui.screens.main.coach

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vasilisneo.trackstar.data.api.ProfileResponse
import com.vasilisneo.trackstar.data.api.UpdateProfileRequest
import com.vasilisneo.trackstar.data.auth.ProfileRepository
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.workout.AthleteRepository
import kotlinx.coroutines.launch

// Athlete-side "My Coach" tab. Ports the coach section iOS shows in ProfileView (getMyCoach):
// when linked, the coach's name + "coaching since"; when unlinked, an empty state pointing the
// athlete at their QR / an invite link. The MyTeam tab renders this for athletes; coaches get
// AthletesScreen instead.
class MyCoachViewModel : ViewModel() {

    private val repo = AthleteRepository()
    private val profileRepo = ProfileRepository()

    // What this athlete shares with their coach (from their own profile).
    var sharesPlan by mutableStateOf(true)
        private set
    var sharesHistory by mutableStateOf(false)
        private set
    var sharesDiet by mutableStateOf(false)
        private set
    var sharesActivities by mutableStateOf(false)
        private set
    var sharesProfile by mutableStateOf(false)
        private set
    var sharesNotes by mutableStateOf(false)
        private set

    var coach by mutableStateOf<ProfileResponse?>(null)
        private set
    // True once the first load settles, so the UI can tell "still loading" from "no coach".
    var loaded by mutableStateOf(false)
        private set

    init { fetch() }

    /** Debug screenshots only (activityDemo=coachSharing): a coach without a server. */
    fun showDemo(c: ProfileResponse) { coach = c; loaded = true; sharesHistory = true }

    private fun applySharing(p: ProfileResponse) {
        sharesPlan = p.sharesPlan; sharesHistory = p.sharesHistory
        sharesDiet = p.sharesDiet; sharesActivities = p.sharesActivities; sharesProfile = p.sharesProfile
        sharesNotes = p.sharesNotes
    }

    /** Only the switches passed in change; the screen updates straight away. */
    fun setSharing(plan: Boolean? = null, history: Boolean? = null, diet: Boolean? = null, activities: Boolean? = null, profile: Boolean? = null, notes: Boolean? = null) {
        plan?.let { sharesPlan = it }; history?.let { sharesHistory = it }
        diet?.let { sharesDiet = it }; activities?.let { sharesActivities = it }; profile?.let { sharesProfile = it }
        notes?.let { sharesNotes = it }
        viewModelScope.launch {
            val r = profileRepo.updateProfile(UpdateProfileRequest(
                sharePlanWithCoach = plan, shareHistoryWithCoach = history,
                shareDietWithCoach = diet, shareActivitiesWithCoach = activities, shareProfileWithCoach = profile,
                shareNotesWithCoach = notes,
            ))
            if (r is ApiResult.Success) applySharing(r.data)
        }
    }

    fun fetch() {
        viewModelScope.launch {
            profileRepo.cachedProfile()?.let(::applySharing)
            (profileRepo.getProfile() as? ApiResult.Success)?.data?.let(::applySharing)
        }
        viewModelScope.launch {
            // Paint the cached coach first (if linked) so the card renders instantly, then refresh.
            if (coach == null) repo.cachedMyCoach()?.let { coach = it; loaded = true }
            when (val r = repo.getMyCoach()) {
                is ApiResult.Success -> coach = r.data
                // The backend 400s ("No coach linked") when unlinked — that's the empty state, not
                // an error to surface. Any other failure also falls through to the empty state.
                is ApiResult.Error -> coach = null
            }
            loaded = true
        }
    }
}

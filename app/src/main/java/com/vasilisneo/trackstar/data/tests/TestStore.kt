package com.vasilisneo.trackstar.data.tests

import com.vasilisneo.trackstar.data.api.NetworkClient
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.auth.apiCall
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Coach tests: the coach's list (coach tab widget) and the tests set for me (Home cards).
 *  Mirrors iOS's Store/TestStore.swift. */
object TestStore {
    private val api get() = NetworkClient.testApi

    /** Tests I've set, newest first. */
    private val _coachTests = MutableStateFlow<List<CoachTestView>>(emptyList())
    val coachTests: StateFlow<List<CoachTestView>> = _coachTests
    /** Tests set for me, newest first. */
    private val _myTests = MutableStateFlow<List<CoachTestView>>(emptyList())
    val myTests: StateFlow<List<CoachTestView>> = _myTests

    /** A tapped push's test, for Home (set for me) or the coach tab (an athlete's result) to open. */
    val pendingMyTest = MutableStateFlow<String?>(null)
    val pendingCoachTest = MutableStateFlow<String?>(null)

    /** Tests a client still owes a result on — the latest round of each, for the Team rows. */
    fun openCount(tests: List<CoachTestView>, athleteId: String): Int =
        tests.groupBy { it.seriesId }.values.mapNotNull { r -> r.maxByOrNull { it.round } }
            .count { it.waitingIds?.contains(athleteId) == true }

    suspend fun loadCoach() {
        (apiCall { api.coachTests() } as? ApiResult.Success)?.let { _coachTests.value = it.data }
    }

    suspend fun loadMine() {
        (apiCall { api.myTests() } as? ApiResult.Success)?.let { _myTests.value = it.data }
    }

    /** I'm in at least one challenge (a test whose results the coach shares). */
    fun hasChallenges(tests: List<CoachTestView>): Boolean = tests.any { it.shareResults }

    /** Leaderboards: every test I've set as a coach, or the challenges I'm in. */
    suspend fun boards(asCoach: Boolean) = apiCall { if (asCoach) api.coachBoards() else api.myBoards() }

    fun reset() {
        _coachTests.value = emptyList(); _myTests.value = emptyList()
        pendingMyTest.value = null; pendingCoachTest.value = null
    }

    // Coach

    suspend fun coachDetail(id: String) = apiCall { api.coachDetail(id) }
    suspend fun create(body: CoachTestRequest) = apiCall { api.create(body) }.also { loadCoach() }
    suspend fun update(id: String, body: CoachTestRequest) = apiCall { api.update(id, body) }.also { loadCoach() }
    suspend fun retest(id: String, dueDate: String?) = apiCall { api.retest(id, RetestRequest(dueDate)) }.also { loadCoach() }
    suspend fun delete(id: String) = apiCall { api.delete(id) }.also {
        if (it is ApiResult.Success) _coachTests.value = _coachTests.value.filterNot { t -> t.id == id }
    }
    suspend fun coachLog(id: String, athleteId: String, body: TestResultRequest) =
        apiCall { api.coachLog(id, athleteId, body) }.also { loadCoach() }
    suspend fun coachDeleteResult(id: String, athleteId: String) =
        apiCall { api.coachDeleteResult(id, athleteId) }.also { loadCoach() }

    // Athlete

    suspend fun myDetail(id: String) = apiCall { api.myDetail(id) }
    suspend fun log(id: String, body: TestResultRequest) = apiCall { api.log(id, body) }.also { loadMine() }
    suspend fun deleteMine(id: String) = apiCall { api.deleteMine(id) }.also { loadMine() }
}

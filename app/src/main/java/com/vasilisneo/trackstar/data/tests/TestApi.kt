package com.vasilisneo.trackstar.data.tests

import com.vasilisneo.trackstar.data.api.MessageResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

// Tests and challenges a coach sets athletes (TestController on the backend). Values travel in kg,
// reps, seconds or metres. Mirrors iOS's Model/CoachTest.swift.
interface TestApi {
    @GET("coach/tests")
    suspend fun coachTests(): Response<List<CoachTestView>>

    @GET("coach/tests/leaderboards")
    suspend fun coachBoards(): Response<List<TestBoard>>

    @POST("coach/tests")
    suspend fun create(@Body body: CoachTestRequest): Response<CoachTestView>

    @GET("coach/tests/{id}")
    suspend fun coachDetail(@Path("id") id: String): Response<CoachTestView>

    @PUT("coach/tests/{id}")
    suspend fun update(@Path("id") id: String, @Body body: CoachTestRequest): Response<CoachTestView>

    @POST("coach/tests/{id}/retest")
    suspend fun retest(@Path("id") id: String, @Body body: RetestRequest): Response<CoachTestView>

    @DELETE("coach/tests/{id}")
    suspend fun delete(@Path("id") id: String): Response<MessageResponse>

    @PUT("coach/tests/{id}/results/{athleteId}")
    suspend fun coachLog(@Path("id") id: String, @Path("athleteId") athleteId: String, @Body body: TestResultRequest): Response<CoachTestView>

    @DELETE("coach/tests/{id}/results/{athleteId}")
    suspend fun coachDeleteResult(@Path("id") id: String, @Path("athleteId") athleteId: String): Response<CoachTestView>

    @GET("tests")
    suspend fun myTests(): Response<List<CoachTestView>>

    @GET("tests/leaderboards")
    suspend fun myBoards(): Response<List<TestBoard>>

    @GET("tests/{id}")
    suspend fun myDetail(@Path("id") id: String): Response<CoachTestView>

    @PUT("tests/{id}/result")
    suspend fun log(@Path("id") id: String, @Body body: TestResultRequest): Response<CoachTestView>

    @DELETE("tests/{id}/result")
    suspend fun deleteMine(@Path("id") id: String): Response<CoachTestView>
}

data class TestPerson(val id: String = "", val name: String = "")

data class TestResultView(
    val athleteId: String = "",
    val athleteName: String? = null,
    val value: Double = 0.0,
    val liftedKg: Double? = null,
    val reps: Int? = null,
    val note: String? = null,
    val date: String = "",
    val previousValue: Double? = null,
    val personalBest: Boolean = false,
)

data class TestHistoryPoint(val athleteId: String = "", val round: Int = 1, val date: String = "", val value: Double = 0.0)

data class CoachTestView(
    val id: String = "",
    val seriesId: String = "",
    val round: Int = 1,
    val name: String = "",
    val measure: String = "WEIGHT",
    val higherIsBetter: Boolean = true,
    val exercise: String? = null,
    val notes: String? = null,
    val dueDate: String? = null,
    val shareResults: Boolean = false,
    val allowEstimate: Boolean = false,
    val createdAt: Double = 0.0,
    val coachName: String? = null,
    val assignedCount: Int = 0,
    val resultsCount: Int = 0,
    val myResult: TestResultView? = null,
    val athletes: List<TestPerson>? = null,
    val results: List<TestResultView>? = null,
    val history: List<TestHistoryPoint>? = null,
    /** Clients set it with no result yet (coach views only; older servers leave it out). */
    val waitingIds: List<String>? = null,
)

/** A Leaderboards row: the latest round of a test, its top three (more on a tie), and my place. */
data class TestBoard(
    val id: String = "",
    val seriesId: String = "",
    val round: Int = 1,
    val name: String = "",
    val measure: String = "WEIGHT",
    val higherIsBetter: Boolean = true,
    val exercise: String? = null,
    val dueDate: String? = null,
    val shareResults: Boolean = false,
    val createdAt: Double = 0.0,
    val coachName: String? = null,
    val assignedCount: Int = 0,
    val resultsCount: Int = 0,
    val leaders: List<TestResultView>? = null,
    val myResult: TestResultView? = null,
    val myRank: Int? = null,
)

data class CoachTestRequest(
    val name: String,
    val measure: String,
    val higherIsBetter: Boolean,
    val exercise: String? = null,
    val notes: String? = null,
    val dueDate: String? = null,
    val athleteIds: List<String>,
    val shareResults: Boolean,
    val allowEstimate: Boolean,
)

data class RetestRequest(val dueDate: String?)

data class TestResultRequest(
    val value: Double? = null,
    val liftedKg: Double? = null,
    val reps: Int? = null,
    val note: String? = null,
    val date: String? = null,
)

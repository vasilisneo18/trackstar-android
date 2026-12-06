package com.vasilisneo.trackstar.data.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

// My weigh-ins for the Weight widget (WeightController on the backend): one per day, with the
// height, age, sex and goal from the profile for BMI and the calorie estimate. Mirrors iOS's
// Store/WeightStore.swift models.
interface WeightApi {
    @GET("weight")
    suspend fun log(): Response<WeightLog>

    /** Adds or replaces that day's weigh-in. */
    @POST("weight")
    suspend fun save(@Body body: WeightEntry): Response<WeightLog>

    @DELETE("weight/{date}")
    suspend fun delete(@Path("date") date: String): Response<WeightLog>

    @PUT("weight/goal")
    suspend fun setGoal(@Body body: WeightGoal): Response<WeightLog>
}

data class WeightEntry(val date: String, val weightKg: Double)

data class WeightLog(
    val heightCm: Double? = null,
    val targetWeightKg: Double? = null,
    val targetDate: String? = null,
    val age: Int? = null,
    val gender: String? = null,
    val activityLevel: String? = null,
    val bodyFatPercent: Double? = null,
    val muscularBuild: Boolean? = null,
    val entries: List<WeightEntry>? = null,
    /** The weight given at sign-up / in the profile — shown until the first weigh-in. */
    val profileWeightKg: Double? = null,
)

/** The weight goal, as sent to PUT /api/weight/goal. */
data class WeightGoal(
    val targetWeightKg: Double? = null,
    val targetDate: String? = null,
    val activityLevel: String? = null,
    val bodyFatPercent: Double? = null,
    val muscularBuild: Boolean? = null,
)

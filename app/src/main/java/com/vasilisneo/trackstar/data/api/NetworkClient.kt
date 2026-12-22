package com.vasilisneo.trackstar.data.api

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.vasilisneo.trackstar.data.auth.AuthTokenHolder
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

// Single Retrofit instance for the whole app. Points at the production Spring Boot API —
// the same backend the iOS app uses. No auth-token interceptor yet (only the public
// /api/auth endpoints are wired so far); add one here when protected endpoints (profile,
// plans, sessions) get wired.
object NetworkClient {

    // Trailing slash required so relative @POST paths resolve under /api/. Production, except in a
    // debug build made with -PapiBaseUrl (store screenshots against a local demo backend).
    private val BASE_URL = com.vasilisneo.trackstar.BuildConfig.API_BASE_URL

    // Exposed so TokenAuthenticator can build its own bare Retrofit for /auth/refresh.
    val baseUrl: String get() = BASE_URL

    // Custom adapter for the diet plan: iOS encodes its [DayTabModel: [DietMeal]] dictionary as a
    // flat JSON array (Swift enum-keyed dict quirk), which a plain Map can't parse — see
    // WeeklyDietPlanAdapter. Scoped to WeeklyDietPlanDto; all other types use default Gson.
    val gson: Gson = GsonBuilder()
        .registerTypeAdapter(WeeklyDietPlanDto::class.java, WeeklyDietPlanAdapter())
        .create()

    private val okHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        // The coach roster fires ~2 calls per athlete (plan + sessions) at once; OkHttp's default
        // cap of 5 requests/host would queue the single "coming up" (mySlots) call behind them,
        // making it feel slow. Raise the ceiling so independent screen fetches run in parallel.
        .dispatcher(Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 20
        })
        // Attach the JWT to every request that doesn't already carry one. Public /auth
        // routes simply ignore it; protected routes (profile, plans, sessions) require it.
        .addInterceptor { chain ->
            val request = chain.request()
            val token = AuthTokenHolder.token
            val builder = request.newBuilder()
                // App language, so the backend sends pushes/emails and AI plans in it.
                .header("Accept-Language", com.vasilisneo.trackstar.ui.i18n.I18n.effectiveCode)
            if (token != null && request.header("Authorization") == null) {
                builder.header("Authorization", "Bearer $token")
            }
            chain.proceed(builder.build())
        }
        .addInterceptor(HttpLoggingInterceptor().apply {
            // Only log in debug builds — release shouldn't write request URLs to logcat.
            level = if (com.vasilisneo.trackstar.BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
        })
        // Silently refresh an expired access token on 401 and retry, like iOS's AuthInterceptor.
        .authenticator(TokenAuthenticator())
        .build()

    private val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(okHttp)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()

    // AI generation is a real Claude call, not a quick REST round-trip — matches iOS's
    // APIEndpoint.timeoutInterval = 120 override for these two endpoints. Same auth
    // interceptor/authenticator as the default client, just a longer timeout.
    private val aiOkHttp: OkHttpClient = okHttp.newBuilder()
        .connectTimeout(120, TimeUnit.SECONDS)
        // Reading a whole week out of an imported diet plan can take a minute or more.
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val aiRetrofit: Retrofit = retrofit.newBuilder()
        .client(aiOkHttp)
        .build()

    val authApi: AuthApi = retrofit.create(AuthApi::class.java)
    val profileApi: ProfileApi = retrofit.create(ProfileApi::class.java)
    val planApi: PlanApi = retrofit.create(PlanApi::class.java)
    val commentApi: CommentApi = retrofit.create(CommentApi::class.java)
    val sessionApi: SessionApi = retrofit.create(SessionApi::class.java)
    val dietApi: DietApi = retrofit.create(DietApi::class.java)
    val athleteApi: AthleteApi = retrofit.create(AthleteApi::class.java)
    val templateApi: TemplateApi = retrofit.create(TemplateApi::class.java)
    val notificationApi: NotificationApi = retrofit.create(NotificationApi::class.java)
    val bookingApi: BookingApi = retrofit.create(BookingApi::class.java)
    val checkInApi: CheckInApi = retrofit.create(CheckInApi::class.java)
    val activityApi: ActivityApi = retrofit.create(ActivityApi::class.java)
    val groupApi: GroupApi = retrofit.create(GroupApi::class.java)
    val communityApi: CommunityApi = retrofit.create(CommunityApi::class.java)
    val weightApi: WeightApi = retrofit.create(WeightApi::class.java)
    val foodApi: FoodApi = retrofit.create(FoodApi::class.java)
    val testApi: com.vasilisneo.trackstar.data.tests.TestApi = retrofit.create(com.vasilisneo.trackstar.data.tests.TestApi::class.java)
    val chatApi: com.vasilisneo.trackstar.data.chat.ChatApi = retrofit.create(com.vasilisneo.trackstar.data.chat.ChatApi::class.java)
    val aiApi: AiApi = aiRetrofit.create(AiApi::class.java)
}

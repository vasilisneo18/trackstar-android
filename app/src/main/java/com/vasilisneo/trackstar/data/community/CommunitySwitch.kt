package com.vasilisneo.trackstar.data.community

import android.content.Context
import com.vasilisneo.trackstar.BuildConfig
import com.vasilisneo.trackstar.data.api.NetworkClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** Remote switch for Community (trackstar.fitness/community/config.json). While off, release builds
 *  hide the Community tab, Post to a community, the share-with-your-community prompt, community
 *  links and pushes. Remembered between launches; debug builds always show it. */
object CommunitySwitch {
    private const val URL = "https://trackstar.fitness/community/config.json"
    private const val KEY = "communityEnabled"

    private val _enabled = MutableStateFlow((BuildConfig.DEBUG && !BuildConfig.STORE_SHOTS))
    val enabled: StateFlow<Boolean> = _enabled
    private var prefs: android.content.SharedPreferences? = null
    private data class Config(val enabled: Boolean)
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("trackstar_prefs", Context.MODE_PRIVATE)
        if (!(BuildConfig.DEBUG && !BuildConfig.STORE_SHOTS)) _enabled.value = prefs?.getBoolean(KEY, false) ?: false
    }

    /** Refreshes the switch (call when the app opens and comes back). */
    suspend fun refresh() {
        val config = withContext(Dispatchers.IO) {
            runCatching {
                http.newCall(Request.Builder().url(URL).build()).execute().use { r ->
                    if (r.isSuccessful) NetworkClient.gson.fromJson(r.body?.string() ?: "", Config::class.java) else null
                }
            }.getOrNull()
        } ?: return
        prefs?.edit()?.putBoolean(KEY, config.enabled)?.apply()
        if (!(BuildConfig.DEBUG && !BuildConfig.STORE_SHOTS)) _enabled.value = config.enabled
    }
}

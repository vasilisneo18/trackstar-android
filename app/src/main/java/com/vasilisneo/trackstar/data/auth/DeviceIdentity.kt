package com.vasilisneo.trackstar.data.auth

// Which device is logging in: a random id kept for this install (it stays through log-outs, so
// logging in again keeps this device's place) and a name for Settings › Devices ("Google Pixel 8").
// iOS: DeviceIdentity (id in the Keychain).

import android.content.Context
import android.os.Build
import java.util.UUID

object DeviceIdentity {
    const val PLATFORM = "android"

    /** Set at launch (TrackstarApplication); a fresh id is made if it's read before that. */
    private var cachedId: String? = null

    fun init(context: Context) {
        val prefs = context.getSharedPreferences("trackstar_device", Context.MODE_PRIVATE)
        cachedId = prefs.getString("deviceId", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("deviceId", it).apply()
        }
    }

    val id: String get() = cachedId ?: UUID.randomUUID().toString().also { cachedId = it }

    /** "Google Pixel 8", "Samsung SM-S921B" — the maker once, capitalised. */
    val name: String
        get() {
            val maker = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
            val model = Build.MODEL.orEmpty()
            return when {
                model.startsWith(maker, ignoreCase = true) -> model
                maker.isEmpty() -> model
                else -> "$maker $model"
            }.trim().take(60)
        }
}

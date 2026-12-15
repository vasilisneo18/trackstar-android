package com.vasilisneo.trackstar.data.auth

// Which device is logging in: an id that stays through log-outs and reinstalls (so logging in
// again keeps this device's place instead of listing the phone twice) and a name for
// Settings › Devices ("Google Pixel 8"). iOS: DeviceIdentity (id in the Keychain).

import android.content.Context
import android.os.Build
import android.provider.Settings
import java.util.UUID

object DeviceIdentity {
    const val PLATFORM = "android"

    /** Set at launch (TrackstarApplication); a fresh id is made if it's read before that. */
    private var cachedId: String? = null

    fun init(context: Context) {
        val prefs = context.getSharedPreferences("trackstar_device", Context.MODE_PRIVATE)
        // An install that already has an id keeps it. A new one derives it from ANDROID_ID, which
        // the system keeps for this app on this phone through uninstalls (a random id here was
        // lost with the app's data, so every reinstall added the phone again).
        cachedId = prefs.getString("deviceId", null) ?: (stableId(context) ?: UUID.randomUUID().toString()).also {
            prefs.edit().putString("deviceId", it).apply()
        }
    }

    private fun stableId(context: Context): String? {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        return UUID.nameUUIDFromBytes("trackstar-device:$androidId".toByteArray()).toString()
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

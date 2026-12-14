package com.vasilisneo.trackstar.data.update

import android.content.Context
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import com.google.android.play.core.ktx.requestAppUpdateInfo

/**
 * Asks once per new Play version whether to update, through Play's own update screen (In-App
 * Updates, immediate flow: Update downloads and restarts; back / X is "Later"). Checked on launch
 * and when the app comes back. Only works on builds installed from Play. iOS: UpdateChecker.
 */
object UpdateChecker {
    private const val PREFS = "trackstar_prefs"
    private const val ASKED_KEY = "updateAskedForVersionCode"

    suspend fun check(context: Context, launcher: ActivityResultLauncher<IntentSenderRequest>) {
        val manager = AppUpdateManagerFactory.create(context)
        val info = runCatching { manager.requestAppUpdateInfo() }.getOrNull() ?: return
        val options = AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build()
        when (info.updateAvailability()) {
            // Accepted earlier and the app was left mid-update: carry on with it.
            UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS ->
                runCatching { manager.startUpdateFlowForResult(info, launcher, options) }
            UpdateAvailability.UPDATE_AVAILABLE -> {
                if (!info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) return
                val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val version = info.availableVersionCode()
                if (prefs.getInt(ASKED_KEY, 0) == version) return
                prefs.edit().putInt(ASKED_KEY, version).apply()
                runCatching { manager.startUpdateFlowForResult(info, launcher, options) }
            }
            else -> Unit
        }
    }
}

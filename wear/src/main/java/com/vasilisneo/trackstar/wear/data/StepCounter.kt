package com.vasilisneo.trackstar.wear.data

// Today's steps counted by the watch itself (Health Services' daily steps), live while Home is
// shown — even with the phone away. iOS: WorkoutManager.todaySteps.

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.health.services.client.HealthServices
import androidx.health.services.client.PassiveListenerCallback
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.PassiveListenerConfig

object StepCounter {
    private var listening = false

    private val callback = object : PassiveListenerCallback {
        override fun onNewDataPointsReceived(dataPoints: DataPointContainer) {
            val today = dataPoints.getData(DataType.STEPS_DAILY).lastOrNull() ?: return
            WatchStore.updateWatchSteps(today.value.toInt())
        }
    }

    /** Starts listening (on opening Home); does nothing without the activity permission. */
    fun start(context: Context) {
        if (listening || WorkoutManager.demo) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) return
        listening = true
        runCatching {
            HealthServices.getClient(context).passiveMonitoringClient.setPassiveListenerCallback(
                PassiveListenerConfig.builder().setDataTypes(setOf(DataType.STEPS_DAILY)).build(),
                callback,
            )
        }.onFailure { listening = false }
    }

    fun stop(context: Context) {
        if (!listening) return
        listening = false
        runCatching { HealthServices.getClient(context).passiveMonitoringClient.clearPassiveListenerCallbackAsync() }
    }
}

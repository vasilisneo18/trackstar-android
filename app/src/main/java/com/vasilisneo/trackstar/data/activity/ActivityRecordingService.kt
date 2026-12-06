package com.vasilisneo.trackstar.data.activity

// Foreground service that keeps an activity recording alive with the screen off (Android stops
// background location otherwise). It only holds the "Recording" notification — ActivityRecorder does
// the location work. Started on Start, stopped on Finish / Discard. Outdoors it's a location service;
// Cardio (a machine indoors, no GPS) runs it as a health one, which needs physical activity allowed
// (see canRunIndoors).

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.vasilisneo.trackstar.MainActivity
import com.vasilisneo.trackstar.R
import com.vasilisneo.trackstar.ui.i18n.tr

class ActivityRecordingService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, tr("Activity recording"), NotificationManager.IMPORTANCE_LOW)
            )
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val snapshot = ActivityRecorder.snapshot.value
        val type = snapshot.type
        val indoor = snapshot.isIndoor
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(if (indoor) tr(type.cardioTitle)
                else tr("Recording ${type.label.lowercase()}").replaceFirstChar { it.uppercase() })
            .setContentText(tr(if (indoor) "Trackstar is recording your session." else "Trackstar is recording your route."))
            .setOngoing(true)
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .build()
        val serviceType = when {
            indoor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            indoor -> 0   // Before Android 14 a service needn't say what it's for.
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            else -> 0
        }
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
        } catch (e: Exception) {
            // Not allowed now (a permission taken away, or started from the background): the recording
            // carries on without the notification, as it would with the app open.
            stopSelf()
        }
        return START_NOT_STICKY
    }

    companion object {
        private const val CHANNEL = "activity_recording"
        private const val NOTIFICATION_ID = 4711

        /** Cardio can keep its notification: from Android 14 a health service needs physical activity
         *  allowed (one of its runtime permissions). Before that, no permission is needed. */
        fun canRunIndoors(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) ==
                PackageManager.PERMISSION_GRANTED
    }
}

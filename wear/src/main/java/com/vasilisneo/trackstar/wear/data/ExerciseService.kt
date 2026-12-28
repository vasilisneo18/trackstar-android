package com.vasilisneo.trackstar.wear.data

// Keeps a gym workout or a recording going with the screen off (a foreground service: health, and
// location when it records outdoors), and shows it as an ongoing activity on the watch face, which
// opens the app. Started and stopped by WorkoutManager.

import android.Manifest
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
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.vasilisneo.trackstar.wear.MainActivity
import com.vasilisneo.trackstar.wear.R

class ExerciseService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val outdoor = intent?.getBooleanExtra(EXTRA_OUTDOOR, false) == true
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Workout", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val title = when {
            ActivityRecorder.isActive -> ActivityRecorder.kind?.title ?: "Recording"
            else -> WatchStore.active?.title?.ifBlank { null } ?: "Workout"
        }
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(title)
            .setContentText("Trackstar")
            .setContentIntent(open)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        OngoingActivity.Builder(applicationContext, NOTIFICATION_ID, builder)
            .setStaticIcon(R.drawable.ic_stat_notification)
            .setTouchIntent(open)
            .setStatus(Status.Builder().addTemplate(title).build())
            .build()
            .apply(applicationContext)
        var types = 0
        if (Build.VERSION.SDK_INT >= 34) {
            if (granted(Manifest.permission.ACTIVITY_RECOGNITION) || granted(Manifest.permission.BODY_SENSORS) ||
                granted("android.permission.health.READ_HEART_RATE")) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            if (outdoor && granted(Manifest.permission.ACCESS_FINE_LOCATION)) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else if (outdoor) types = ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        val started = runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, builder.build(), types)
        }.isSuccess
        if (!started) stopSelf()
        return START_STICKY
    }

    private fun granted(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val CHANNEL = "workout"
        private const val NOTIFICATION_ID = 41
        private const val EXTRA_OUTDOOR = "outdoor"

        fun start(context: Context, outdoor: Boolean) {
            runCatching {
                ContextCompat.startForegroundService(context,
                    Intent(context, ExerciseService::class.java).putExtra(EXTRA_OUTDOOR, outdoor))
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ExerciseService::class.java))
        }
    }
}

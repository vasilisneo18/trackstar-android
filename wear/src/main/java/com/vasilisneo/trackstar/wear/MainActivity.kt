package com.vasilisneo.trackstar.wear

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.vasilisneo.trackstar.wear.data.StepCounter
import com.vasilisneo.trackstar.wear.data.WatchStore
import com.vasilisneo.trackstar.wear.data.WorkoutManager
import com.vasilisneo.trackstar.wear.ui.Demo
import com.vasilisneo.trackstar.wear.ui.TrackstarApp

class MainActivity : ComponentActivity() {
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        StepCounter.start(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val demoMode = if (BuildConfig.DEBUG) intent.getStringExtra("watchDemo") else null
        if (demoMode != null) {
            // Screenshots without a phone: demo data, no exercise and no permission prompts.
            WorkoutManager.demo = true
            WatchStore.seedDemo(demoMode)
        } else {
            // Heart rate, steps and the route — asked once, up front (the phone app does the same).
            permissions.launch(buildList {
                add(if (Build.VERSION.SDK_INT >= 36) "android.permission.health.READ_HEART_RATE" else Manifest.permission.BODY_SENSORS)
                add(Manifest.permission.ACTIVITY_RECOGNITION)
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            }.toTypedArray())
        }
        setContent { TrackstarApp(Demo(demoMode)) }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) StepCounter.stop(this)
    }
}

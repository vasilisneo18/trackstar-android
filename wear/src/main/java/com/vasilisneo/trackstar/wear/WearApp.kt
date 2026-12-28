package com.vasilisneo.trackstar.wear

import android.app.Application
import com.vasilisneo.trackstar.wear.data.ActivityRecorder
import com.vasilisneo.trackstar.wear.data.PhoneLink
import com.vasilisneo.trackstar.wear.data.SessionLink
import com.vasilisneo.trackstar.wear.data.WatchStore
import com.vasilisneo.trackstar.wear.data.WorkoutManager

class WearApp : Application() {
    override fun onCreate() {
        super.onCreate()
        WatchStore.init(this)
        SessionLink.init(this)
        WorkoutManager.init(this)
        ActivityRecorder.init(this)
        PhoneLink.init(this)           // the phone's last day, and whether it has the app
        // A workout that was running when the app closed: reattach its Health Services exercise.
        if (WatchStore.active != null) WorkoutManager.recover(this)
    }
}

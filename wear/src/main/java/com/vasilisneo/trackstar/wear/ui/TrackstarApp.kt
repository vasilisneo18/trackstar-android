package com.vasilisneo.trackstar.wear.ui

// The watch app: Today with the logo splash over it as the app opens, and the screens pushed from
// it (swipe right to go back). A workout left running, or started on the phone, opens straight up.
// iOS: TrackstarWatchApp.swift (Root) and WatchSplash.swift.

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.graphics.ExperimentalAnimationGraphicsApi
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.vasilisneo.trackstar.wear.R
import com.vasilisneo.trackstar.wear.data.ActivityRecorder
import com.vasilisneo.trackstar.wear.data.LiveMirror
import com.vasilisneo.trackstar.wear.data.RecordKind
import com.vasilisneo.trackstar.wear.data.WatchStore
import kotlinx.coroutines.delay

/** Screenshot setups (debug builds): `adb shell am start … --es watchDemo <mode>`. */
data class Demo(val mode: String?) {
    val rest get() = mode == "rest"
    val timedRunning get() = mode == "timedRunning"
}

@Composable
fun TrackstarApp(demo: Demo) {
    val nav = rememberSwipeDismissableNavController()
    var splash by rememberSaveable { mutableStateOf(demo.mode != "noSplash") }

    LaunchedEffect(Unit) {
        openDemoScreen(demo.mode, nav)
        // The ring (0.7 s), the star's spring, and a moment to see it.
        if (demo.mode != "holdSplash") { delay(1_600); splash = false }
    }
    // Started on the phone (or left running): open it here too.
    val activeId = WatchStore.active?.id
    LaunchedEffect(activeId) {
        if (activeId != null && nav.currentDestination?.route != "workout") nav.navigate("workout")
    }

    MaterialTheme {
        AppScaffold(timeText = { TimeText() }) {
            SwipeDismissableNavHost(navController = nav, startDestination = "home") {
                composable("home") {
                    HomeScreen(
                        onOpenWorkout = { nav.navigate("workout") },
                        onOpenPicker = { nav.navigate("picker/$it") },
                        onOpenPhoneRecording = { nav.navigate("phoneRecording") },
                        onOpenRecording = { nav.navigate("record/$it") },
                    )
                }
                composable("workout") {
                    WorkoutScreen(onClose = { nav.popBackStack("home", inclusive = false) },
                        demoRest = demo.rest, demoTimedRunning = demo.timedRunning)
                }
                composable("picker/{group}") { entry ->
                    ActivityPickerScreen(entry.arguments?.getString("group") ?: "activity") { nav.navigate("record/$it") }
                }
                composable("record/{id}") { entry ->
                    val kind = RecordKind.find(entry.arguments?.getString("id") ?: "")
                    if (kind != null) ActivityRecordScreen(kind) { nav.popBackStack("home", inclusive = false) }
                }
                composable("phoneRecording") {
                    PhoneRecordingScreen { nav.popBackStack("home", inclusive = false) }
                }
            }
        }
        AnimatedVisibility(splash, exit = fadeOut(tween(300))) { WatchSplash(WatchStore.plan) }
    }
}

/** Debug screenshots: `activity | runStart | running | paused | indoor | rowerStart | indoorRunning |
 *  slopes | skiing | phoneHome | phoneRecording` (and the workout modes, see WatchStore.seedDemo). */
private fun openDemoScreen(mode: String?, nav: NavHostController) {
    when (mode) {
        "activity" -> nav.navigate("picker/activity")
        "indoor" -> nav.navigate("picker/indoor")
        "slopes" -> nav.navigate("picker/slopes")
        "runStart" -> { nav.navigate("picker/activity"); nav.navigate("record/run") }
        "running", "paused" -> {
            ActivityRecorder.seedDemo(RecordKind.find("run")!!, paused = mode == "paused")
            nav.navigate("picker/activity"); nav.navigate("record/run")
        }
        "rowerStart" -> { nav.navigate("picker/indoor"); nav.navigate("record/rower") }
        "indoorRunning" -> {
            ActivityRecorder.seedDemo(RecordKind.find("treadmillRun")!!, paused = false)
            nav.navigate("picker/indoor"); nav.navigate("record/treadmillRun")
        }
        "skiing" -> {
            ActivityRecorder.seedSlopesDemo(RecordKind.find("ski")!!)
            nav.navigate("picker/slopes"); nav.navigate("record/ski")
        }
        "phoneHome" -> LiveMirror.seedPhoneDemo()
        "phoneRecording" -> { LiveMirror.seedPhoneDemo(); nav.navigate("phoneRecording") }
    }
}

/** The phone's launch splash on the watch: the logo in the colour of the account's plan (sent by
 *  the phone), the ring drawing itself round, then the star springing out of the middle. */
@OptIn(ExperimentalAnimationGraphicsApi::class)
@Composable
private fun WatchSplash(plan: String) {
    val res = when (plan) {
        "bronze" -> R.drawable.splash_logo_bronze
        "silver" -> R.drawable.splash_logo_silver
        "gold" -> R.drawable.splash_logo_gold
        else -> R.drawable.splash_logo_free
    }
    val image = AnimatedImageVector.animatedVectorResource(res)
    var atEnd by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { atEnd = true }
    ThemedBackground {
        Image(rememberAnimatedVectorPainter(image, atEnd), null, Modifier.align(Alignment.Center).size(110.dp))
    }
}

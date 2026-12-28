package com.vasilisneo.trackstar.wear.ui

// The watch's taps on the wrist, named like watchOS's (WKInterfaceDevice.play): click on a logged
// set, start / stop for timers, success on a saved workout, failure when the phone can't be reached.

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

enum class Haptic { Click, Start, Stop, Success, Failure }

fun Context.play(haptic: Haptic) {
    val vibrator = runCatching { getSystemService(VibratorManager::class.java).defaultVibrator }.getOrNull()
        ?: @Suppress("DEPRECATION") (getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator) ?: return
    val effect = when (haptic) {
        Haptic.Click -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
        Haptic.Start -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
        Haptic.Stop -> VibrationEffect.createWaveform(longArrayOf(0, 120, 80, 120), -1)
        Haptic.Success -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK)
        Haptic.Failure -> VibrationEffect.createWaveform(longArrayOf(0, 60, 60, 60, 60, 60), -1)
    }
    runCatching { vibrator.vibrate(effect) }
}

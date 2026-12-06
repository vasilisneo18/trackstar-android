package com.vasilisneo.trackstar.ui.components

// "Trackstar" in the colour of the account's plan (white on Free), shown as the app opens, over the
// app, then faded away. The system splash is just the dark background (themes.xml, v31), so the word
// is drawn here. iOS: LaunchSplash.swift.

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.vasilisneo.trackstar.data.billing.BillingManager
import com.vasilisneo.trackstar.ui.theme.TrackstarBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LaunchSplash() {
    var shown by remember { mutableStateOf(true) }
    if (!shown) return
    val plan = remember { BillingManager.lastKnownPlan }
    val alpha = remember { Animatable(1f) }
    val scale = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        delay(700)
        launch { scale.animateTo(1.08f, tween(350, easing = FastOutLinearInEasing)) }
        alpha.animateTo(0f, tween(350, easing = FastOutLinearInEasing))
        shown = false
    }
    Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value }.background(TrackstarBackground), contentAlignment = Alignment.Center) {
        Text("Trackstar", fontSize = 46.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp,
            color = tierAccentColor(plan),
            modifier = Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value })
    }
}

package com.vasilisneo.trackstar.ui.screens.main.workout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The Plan session card's look: a deep indigo gradient with a barbell along the bottom and a faint
 * lifter in the corner. iOS: PlanSessionBackdrop.
 */
@Composable
fun BoxScope.PlanSessionBackdrop(iconSize: Dp = 70.dp) {
    Box(
        Modifier.matchParentSize().background(
            Brush.linearGradient(listOf(Color(0xFF14173A), Color(0xFF38387A)))
        )
    ) {
        Barbell(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 6.dp).height(34.dp)
        )
        Icon(
            Icons.Filled.FitnessCenter, contentDescription = null, tint = Color.White.copy(alpha = 0.14f),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = iconSize * 0.3f, bottom = 10.dp).size(iconSize)
        )
    }
}

/** A barbell side-on: the bar across, with stacked plates and collars near each end. */
@Composable
private fun Barbell(modifier: Modifier) {
    Canvas(modifier) {
        val c = Color.White.copy(alpha = 0.08f)
        val midY = size.height / 2
        val h = size.height
        val d = density
        drawRoundRect(c, Offset(-10 * d, midY - 1.5f * d), Size(size.width + 20 * d, 3 * d), CornerRadius(1.5f * d))
        // Plates: big, medium, small — mirrored at both ends.
        val plates = listOf(9f to 1f, 7f to 0.78f, 5f to 0.56f)
        for (left in listOf(true, false)) {
            var x = if (left) size.width * 0.12f else size.width * 0.88f
            for ((w0, hf) in plates) {
                val w = w0 * d
                val ph = h * hf
                val px = if (left) x else x - w
                drawRoundRect(c, Offset(px, midY - ph / 2), Size(w, ph), CornerRadius(2 * d))
                x += if (left) w + 2 * d else -(w + 2 * d)
            }
            // Collar.
            val cx = if (left) x else x - 4 * d
            drawRect(c, Offset(cx, midY - h * 0.18f), Size(4 * d, h * 0.36f))
        }
    }
}

/**
 * The "copy last week" card's look: a teal gradient with a week strip (seven day tiles) along the
 * bottom and a faint repeat arrow in the corner. iOS: CopyWeekBackdrop.
 */
@Composable
fun BoxScope.CopyWeekBackdrop(iconSize: Dp = 54.dp) {
    Box(
        Modifier.matchParentSize().background(
            Brush.linearGradient(listOf(Color(0xFF08262B), Color(0xFF146166)))
        )
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 8.dp)
        ) {
            repeat(7) { day ->
                Box(
                    Modifier.weight(1f).height(16.dp).background(
                        Color.White.copy(alpha = if (day % 2 == 0) 0.10f else 0.05f), RoundedCornerShape(4.dp)
                    )
                )
            }
        }
        Icon(
            Icons.Filled.Autorenew, contentDescription = null, tint = Color.White.copy(alpha = 0.13f),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = iconSize * 0.25f, bottom = 26.dp).size(iconSize)
        )
    }
}

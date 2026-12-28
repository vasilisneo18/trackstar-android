package com.vasilisneo.trackstar.wear.ui

// Home's cards, drawn like the phone's Home tiles but full width: a coloured backdrop (the same
// barbell, treadmill belt and snowy peaks as on the phone), the icon in a dark circle beside the
// title, and a line or two of detail. Plus the small shared pieces (pill buttons, metric labels,
// the activity icons). iOS: WatchCards.swift.

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.DownhillSkiing
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Rowing
import androidx.compose.material.icons.filled.Snowboarding
import androidx.compose.material.icons.filled.Stairs
import androidx.compose.material.icons.filled.SportsGymnastics
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text

/** The shared tile: backdrop, then the icon and title, then the details. */
@Composable
fun WatchTile(
    icon: ImageVector,
    title: String,
    accent: Color,
    modifier: Modifier = Modifier,
    height: Dp = 92.dp,
    /** The backdrop inset in a faint card, like the phone's Activity, Indoor and Slopes tiles. */
    framed: Boolean = false,
    onClick: (() -> Unit)? = null,
    backdrop: @Composable BoxScope.() -> Unit,
    details: @Composable ColumnScope.() -> Unit,
) {
    val rim = if (framed) 5.dp else 0.dp
    val outer = RoundedCornerShape(18.dp)
    Box(
        modifier
            .fillMaxWidth()
            .clip(outer)
            .then(if (framed) Modifier.background(Color.White.copy(alpha = 0.08f)) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(rim)
    ) {
        Box(Modifier.matchParentSize().clip(RoundedCornerShape(18.dp - rim))) { backdrop() }
        Column(
            Modifier.fillMaxWidth().heightIn(min = height - rim * 2).padding(if (framed) 9.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(26.dp).background(Color.Black.copy(alpha = 0.4f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                }
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
            details()
        }
    }
}

/** A small detail line under a tile's title. */
@Composable
fun TileDetail(text: String) {
    Text(text, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.75f), maxLines = 2,
        overflow = TextOverflow.Ellipsis)
}

/** A compact pill button (the system's buttons are too tall inside a card). */
@Composable
fun Pill(title: String, icon: ImageVector?, filled: Boolean = true, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(32.dp)
            .clip(CircleShape)
            .background(if (filled) Color.White else Color.White.copy(alpha = 0.15f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (filled) Color.Black else Color.White, modifier = Modifier.size(16.dp))
            Box(Modifier.size(4.dp))
        }
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (filled) Color.Black else Color.White)
    }
}

/** A value with its unit, and an optional icon before it. */
@Composable
fun Metric(value: String, unit: String, icon: ImageVector? = null, iconTint: Color = Color(0xFFFF453A)) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        if (icon != null) Icon(icon, null, tint = iconTint, modifier = Modifier.size(12.dp).padding(bottom = 2.dp))
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text(unit, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.padding(bottom = 2.dp))
    }
}

/** The phone's icon for an activity type (outdoors) or machine (indoors). */
fun activityIcon(type: String, indoor: Boolean = false): ImageVector = when (type) {
    "walk", "hike" -> Icons.AutoMirrored.Filled.DirectionsWalk
    "ride" -> Icons.AutoMirrored.Filled.DirectionsBike
    "row" -> Icons.Filled.Rowing
    "elliptical" -> Icons.Filled.SportsGymnastics
    "stairs" -> Icons.Filled.Stairs
    "ski" -> Icons.Filled.DownhillSkiing
    "snowboard" -> Icons.Filled.Snowboarding
    "gym" -> Icons.Filled.FitnessCenter
    else -> Icons.AutoMirrored.Filled.DirectionsRun
}

// MARK: - Backdrops

/** Deep indigo with a barbell along the bottom and a faint lifter (the phone's Plan session card). */
@Composable
fun BoxScope.SessionBackdrop() {
    Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(Color(0xFF14173A), Color(0xFF38387A)))))
    Canvas(Modifier.matchParentSize()) {
        drawBarbell(Offset(-8.dp.toPx(), size.height - 30.dp.toPx()), Size(size.width + 16.dp.toPx(), 26.dp.toPx()),
            Color.White.copy(alpha = 0.08f))
    }
    Icon(Icons.Filled.FitnessCenter, null, tint = Color.White.copy(alpha = 0.14f),
        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 8.dp).size(40.dp))
}

/** Dark green streets with a route across them (the phone shows a map of where you last trained). */
@Composable
fun BoxScope.ActivityBackdrop(accent: Color) {
    Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(Color(0xFF0F241F), Color(0xFF1F4238)))))
    Canvas(Modifier.matchParentSize()) {
        val w = size.width; val h = size.height
        val streets = Color.White.copy(alpha = 0.07f); val sw = 3.dp.toPx()
        drawLine(streets, Offset(0f, h * 0.35f), Offset(w, h * 0.2f), sw)
        drawLine(streets, Offset(0f, h * 0.8f), Offset(w, h * 0.7f), sw)
        drawLine(streets, Offset(w * 0.25f, 0f), Offset(w * 0.35f, h), sw)
        drawLine(streets, Offset(w * 0.7f, 0f), Offset(w * 0.62f, h), sw)
        val route = Path().apply {
            moveTo(w * 0.30f, h * 0.95f); lineTo(w * 0.33f, h * 0.77f); lineTo(w * 0.63f, h * 0.71f)
            lineTo(w * 0.67f, h * 0.45f); lineTo(w * 0.92f, h * 0.40f)
        }
        drawPath(route, accent.copy(alpha = 0.55f), style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent), endY = h / 2))
    }
}

/** Red with a treadmill belt along the bottom and a faint runner (the phone's Indoor card). */
@Composable
fun BoxScope.IndoorBackdrop() {
    Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(Color(0xFF3D121F), Color(0xFF8C2933)))))
    Canvas(Modifier.matchParentSize()) {
        val bandTop = size.height - 14.dp.toPx(); val bandBottom = size.height - 6.dp.toPx()
        val c = Color.White.copy(alpha = 0.07f)
        drawRect(c, Offset(0f, bandTop), Size(size.width, 2.dp.toPx()))
        drawRect(c, Offset(0f, bandBottom - 2.dp.toPx()), Size(size.width, 2.dp.toPx()))
        var x = 0f
        val step = 14.dp.toPx()
        while (x < size.width) {
            drawPath(Path().apply {
                moveTo(x, bandBottom); lineTo(x + 5.dp.toPx(), bandTop); lineTo(x + 8.dp.toPx(), bandTop)
                lineTo(x + 3.dp.toPx(), bandBottom); close()
            }, c)
            x += step
        }
    }
    Icon(Icons.AutoMirrored.Filled.DirectionsRun, null, tint = Color.White.copy(alpha = 0.16f),
        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 4.dp).size(40.dp))
}

/** Evening blue with two snowy peaks along the bottom (the phone's Slopes card). */
@Composable
fun BoxScope.SlopesBackdrop() {
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0xFF1A294D), Color(0xFF52739E)))))
    Canvas(Modifier.matchParentSize()) {
        val w = size.width; val h = 40.dp.toPx(); val top = size.height - h
        val peaks = Path().apply {
            moveTo(0f, top + h); lineTo(w * 0.30f, top + h * 0.15f); lineTo(w * 0.48f, top + h * 0.55f)
            lineTo(w * 0.70f, top); lineTo(w, top + h * 0.45f); lineTo(w, top + h); close()
        }
        drawPath(peaks, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.95f), Color(0xFFC7D9F2)), startY = top, endY = top + h))
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent), endY = size.height / 2))
    }
}

/** The plain card fill (Steps, like the phone's). */
@Composable
fun BoxScope.PlainBackdrop() {
    Box(Modifier.matchParentSize().background(Color.White.copy(alpha = 0.10f)))
}

/** A barbell side-on: the bar across, with stacked plates and collars near each end. */
private fun DrawScope.drawBarbell(origin: Offset, area: Size, color: Color) {
    val midY = origin.y + area.height / 2; val h = area.height
    val d = density
    drawRoundRect(color, Offset(origin.x, midY - 1.5f * d), Size(area.width, 3f * d), CornerRadius(1.5f * d))
    val plates = listOf(7f to 1f, 5f to 0.78f, 4f to 0.56f)
    for (left in listOf(true, false)) {
        var x = if (left) origin.x + area.width * 0.12f else origin.x + area.width * 0.88f
        for ((pw, ph) in plates) {
            val w = pw * d; val ht = h * ph
            val px = if (left) x else x - w
            drawRoundRect(color, Offset(px, midY - ht / 2), Size(w, ht), CornerRadius(2f * d))
            x += if (left) w + 2 * d else -(w + 2 * d)
        }
        val cx = if (left) x else x - 3 * d
        drawRect(color, Offset(cx, midY - h * 0.18f), Size(3 * d, h * 0.36f))
    }
}

/** Dims a view while it can't be used. */
fun Modifier.dimmed(off: Boolean): Modifier = if (off) alpha(0.45f) else this

/** The screens' shared background. */
@Composable
fun ThemedBackground(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(com.vasilisneo.trackstar.wear.data.WatchStore.theme.background), content = content)
}


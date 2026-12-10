package com.vasilisneo.trackstar.ui.screens.main.coach

// The coach tab's widgets below the team: Needs attention (clients falling behind this week) and
// Team this week (the roster's done vs planned, as a ring and a bar per day).
// iOS: CoachWidgets.swift.

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vasilisneo.trackstar.data.api.ProfileResponse
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import kotlin.math.roundToInt

private val WidgetFill = Color.White.copy(alpha = 0.06f)

/** The coach tab's widgets, in rows the coach can rearrange (the same layout as Home). Templates and
 *  Check-ins are small enough to share a row. */
enum class CoachWidget(override val key: String) : com.vasilisneo.trackstar.ui.screens.main.workout.LayoutWidget {
    Templates("templates"), CheckIns("checkIns"), Booking("booking"), Attention("attention"), TeamWeek("teamWeek"), Tests("tests");

    override val resizable: Boolean get() = this == Templates || this == CheckIns

    companion object {
        val defaultRows = listOf(listOf(Templates, CheckIns), listOf(Booking), listOf(Attention), listOf(TeamWeek), listOf(Tests))
        fun parse(raw: String) = com.vasilisneo.trackstar.ui.screens.main.workout.WidgetLayout.parse(raw, entries, defaultRows)
    }
}

/** A half-width coach tool (Templates, Check-ins): a graphite tile with its icon large and faded in
 *  the corner, its name, and a line about it. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun CoachToolTile(title: String, icon: ImageVector, detail: String, onClick: () -> Unit, modifier: Modifier = Modifier,
                           onLongPress: () -> Unit = {}) {
    // Framed like Home's Cardio and Activity tiles, at their height — so side by side it's square.
    // Long-press here too: the tile's own click would otherwise swallow it (no Rearrange / Remove).
    Box(
        modifier.fillMaxWidth().height(164.dp).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.06f))
            .combinedClickable(onClick = onClick, onLongClick = onLongPress).padding(10.dp)
    ) {
        // The inner panel: a dark gradient with the icon faint in the corner.
        Box(Modifier.matchParentSize().clip(RoundedCornerShape(14.dp))
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF2B2B2B), Color(0xFF1A1A1A))))) {
            Icon(icon, null, tint = Color.White.copy(alpha = 0.06f),
                modifier = Modifier.align(Alignment.BottomEnd).offset(x = 12.dp, y = 12.dp).size(84.dp).rotate(-10f))
        }
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = TrackstarAccent, modifier = Modifier.size(15.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
            }
            androidx.compose.material3.Text(detail, fontSize = 11.sp, fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.75f), maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}
private val Warning = Color(0xFFFF9F0A)

/** Up to three clients behind this week, the most missed first; tap one to open them. */
@Composable
internal fun NeedsAttentionWidget(
    items: List<AthleteAttention>,
    onAthleteClick: (ProfileResponse) -> Unit,
    onShowAll: () -> Unit,
    modifier: Modifier = Modifier,
    noAthletes: Boolean = false,
) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(WidgetFill)) {
        CoachWidgetHeader(
            "Needs attention", Icons.Filled.ErrorOutline,
            trailing = if (items.isEmpty()) null else "${items.size}",
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 4.dp),
        )
        if (items.isEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 14.dp),
            ) {
                Icon(Icons.Filled.CheckCircle, null, tint = if (noAthletes) Color.White.copy(alpha = 0.3f) else Color(0xFF34C759), modifier = Modifier.size(22.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(if (noAthletes) "No athletes yet" else "Everyone's on track", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text(if (noAthletes) "Athletes who miss sessions show up here." else "No missed sessions this week.",
                        fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
                }
            }
        } else {
            items.take(3).forEach { item -> AttentionRow(item) { onAthleteClick(item.athlete) } }
            if (items.size > 3) {
                Text(
                    trf("%d more", items.size - 3),
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.8f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onShowAll).padding(vertical = 12.dp),
                )
            } else {
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun AttentionRow(item: AthleteAttention, onClick: () -> Unit) {
    val name = item.athlete.fullName
    val color = AvatarPalette[(name.sumOf { it.code }).mod(AvatarPalette.size)]
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(38.dp).clip(CircleShape).background(color.copy(alpha = 0.25f))) {
            Text(item.athlete.athleteInitials, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = color)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when (item.missed) {
                    0 -> tr("No sessions planned this week")
                    1 -> tr("Missed 1 session")
                    else -> trf("Missed %d sessions", item.missed)
                },
                fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                color = if (item.missed > 0) Warning else Color.White.copy(alpha = 0.5f),
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(18.dp))
    }
}

private val DayLetters = listOf("M", "T", "W", "T", "F", "S", "S")
private val BarHeight = 56.dp

/** The roster's week: sessions done out of planned across every client, as a ring, and a bar per
 *  day — done in the accent, missed (a past day) in orange, still to come in grey — with a key. */
@Composable
internal fun TeamWeekWidget(planned: List<Int>, done: List<Int>, today: Int, modifier: Modifier = Modifier) {
    val totalPlanned = planned.sum()
    val totalDone = done.sum()
    val progress = if (totalPlanned == 0) 0f else (totalDone.toFloat() / totalPlanned).coerceAtMost(1f)
    val shown by animateFloatAsState(progress, tween(600), label = "teamRing")
    val missed = (0 until today).sumOf { (planned[it] - done[it]).coerceAtLeast(0) }
    val toCome = (today until 7).sumOf { (planned[it] - done[it]).coerceAtLeast(0) }
    val accent = TrackstarAccent
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(WidgetFill).padding(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            CoachWidgetHeader("Team this week", Icons.Filled.Groups, trailing = null)
            Text("Sessions your athletes have done, out of those planned", fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(78.dp)) {
                Canvas(Modifier.size(78.dp)) {
                    val w = 8.dp.toPx()
                    val inset = w / 2
                    val arc = Size(size.width - w, size.height - w)
                    drawArc(Color.White.copy(alpha = 0.1f), 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
                    drawArc(accent, -90f, 360f * shown, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${(progress * 100).roundToInt()}%", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("done", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.5f))
                }
            }
            val scale = maxOf(1, planned.maxOrNull() ?: 0, done.maxOrNull() ?: 0).toFloat()
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.weight(1f)) {
                for (d in 0 until 7) {
                    val left = (planned[d] - done[d]).coerceAtLeast(0)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        // How many, over the bar: 1/2 (done/planned), or an unplanned session's count.
                        Text(
                            if (planned[d] > 0) "${done[d]}/${planned[d]}" else if (done[d] > 0) "${done[d]}" else " ",
                            fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.55f), maxLines = 1,
                        )
                        Spacer(Modifier.height(4.dp))
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Bottom),
                            modifier = Modifier.width(12.dp).height(BarHeight),
                        ) {
                            if (left > 0) {
                                Box(
                                    Modifier.fillMaxWidth().height(BarHeight * (left / scale) - 2.dp).clip(RoundedCornerShape(3.dp))
                                        .background(if (d < today) Warning.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.18f))
                                )
                            }
                            if (done[d] > 0) {
                                Box(
                                    Modifier.fillMaxWidth().height(BarHeight * (done[d] / scale) - (if (left > 0) 0.dp else 2.dp))
                                        .clip(RoundedCornerShape(3.dp)).background(accent)
                                )
                            }
                            if (planned[d] == 0 && done[d] == 0) {
                                Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.08f)))
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            DayLetters[d], fontSize = 11.sp,
                            fontWeight = if (d == today) FontWeight.Bold else FontWeight.Medium,
                            color = if (d == today) Color.White else Color.White.copy(alpha = 0.4f),
                            modifier = if (d == today) Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.15f))
                                .padding(horizontal = 4.dp, vertical = 1.dp) else Modifier.padding(vertical = 1.dp),
                        )
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LegendKey(accent, "Done")
            LegendKey(Warning, "Missed")
            LegendKey(Color.White.copy(alpha = 0.25f), "To come")
        }
        Text(
            if (totalPlanned == 0) tr("No sessions planned this week") else buildList {
                add(trf("%1\$d of %2\$d done", totalDone, totalPlanned))
                if (missed > 0) add(trf("%d missed", missed))
                if (toCome > 0) add(trf("%d to come", toCome))
            }.joinToString(" · "),
            fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.75f),
        )
    }
}

@Composable
private fun LegendKey(color: Color, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Text(title, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.55f))
    }
}

/** The small uppercase title row the coach widgets share. */
@Composable
private fun CoachWidgetHeader(title: String, icon: ImageVector, trailing: String?, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth().height(20.dp)) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            tr(title).uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
            color = Color.White.copy(alpha = 0.45f), modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Text(
                trailing, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Warning,
                modifier = Modifier.clip(CircleShape).background(Warning.copy(alpha = 0.15f)).padding(horizontal = 7.dp, vertical = 1.dp),
            )
        }
    }
}

// Before there are athletes: the widgets' shape with grey placeholders (like a loading skeleton,
// but still), fading out row by row — what fills in, without made-up names or numbers.
private val Placeholder = Color.White.copy(alpha = 0.08f)

@Composable
private fun PlaceholderBar(width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp = 10.dp) {
    Box(Modifier.width(width).height(height).clip(RoundedCornerShape(height / 2)).background(Placeholder))
}

@Composable
internal fun NeedsAttentionPlaceholder(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(WidgetFill).padding(bottom = 8.dp)) {
        CoachWidgetHeader("Needs attention", Icons.Filled.ErrorOutline, trailing = null,
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 4.dp))
        listOf(1f to 130.dp, 0.6f to 104.dp, 0.3f to 118.dp).forEach { (fade, w) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().alpha(fade).padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(Placeholder))
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    PlaceholderBar(w, 12.dp)
                    PlaceholderBar(w * 0.6f, 9.dp)
                }
            }
        }
    }
}

@Composable
internal fun TeamWeekPlaceholder(modifier: Modifier = Modifier) {
    val today = java.time.LocalDate.now().dayOfWeek.value - 1
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(WidgetFill).padding(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            CoachWidgetHeader("Team this week", Icons.Filled.Groups, trailing = null)
            Text("Sessions your athletes have done, out of those planned", fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Canvas(Modifier.size(78.dp)) {
                val w = 8.dp.toPx()
                drawArc(Placeholder, 0f, 360f, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w))
            }
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.weight(1f)) {
                listOf(0.6f, 0.45f, 0.8f, 0.55f, 0.4f, 0.25f, 0.15f).forEachIndexed { d, h ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Box(Modifier.width(12.dp).height(BarHeight), contentAlignment = Alignment.BottomCenter) {
                            Box(Modifier.fillMaxWidth().height(BarHeight * h).clip(RoundedCornerShape(3.dp)).background(Placeholder))
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(DayLetters[d], fontSize = 11.sp, fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = if (d == today) 0.6f else 0.3f), modifier = Modifier.padding(vertical = 1.dp))
                    }
                }
            }
        }
        Box(Modifier.alpha(0.6f)) { PlaceholderBar(180.dp, 11.dp) }
    }
}

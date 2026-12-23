package com.vasilisneo.trackstar.ui.screens.main.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vasilisneo.trackstar.data.activity.ActivityFormat
import com.vasilisneo.trackstar.data.api.RecordedActivity
import com.vasilisneo.trackstar.data.api.WorkoutSessionResponse
import com.vasilisneo.trackstar.ui.screens.main.stats.localDate
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent

/** One thing done on the day: a logged workout or a recorded activity. */
sealed class DayDoneItem {
    abstract val key: String
    /** When it started, epoch millis — the card is ordered by it, newest first. */
    abstract val startMillis: Long

    data class Workout(val session: WorkoutSessionResponse) : DayDoneItem() {
        override val key get() = "w-${session.clientId ?: session.id}"
        override val startMillis: Long get() {
            val data = session.sessionData ?: return 0L
            return ((data.completedAt - data.durationSeconds) * 1000).toLong()
        }
    }

    data class Activity(val activity: RecordedActivity) : DayDoneItem() {
        override val key get() = "a-${activity.clientId}"
        override val startMillis get() = activity.startedAt
    }
}

/** The day a session was done (from its completion time; its `date` is the day it was planned for). */
fun WorkoutSessionResponse.doneDate(): java.time.LocalDate? = localDate

/** A session done on another day than planned: "Planned for Friday" on the day it was done,
 *  "Done Saturday" on the day it was planned for. iOS: DayDoneCard.movedNote. */
fun WorkoutSessionResponse.movedNote(day: java.time.LocalDate): String? {
    val planned = date?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() } ?: return null
    val done = doneDate() ?: return null
    if (planned == done) return null
    val doneHere = done == day
    val other = if (doneHere) planned else done
    val apart = kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(other, day))
    val name = other.format(java.time.format.DateTimeFormatter.ofPattern(if (apart < 7) "EEEE" else "EEEE d MMM", java.util.Locale.getDefault()))
    return if (doneHere) trf("Planned for %s", name) else trf("Done %s", name)
}

private val CardFill = Color.White.copy(alpha = 0.06f)
private val DoneGreen = Color(0xFF34C759)

/**
 * What was done on the day shown — logged workouts and recorded activities — as one swipeable card
 * at the top of Home, built like ActivityCarouselCard: name and stats on top, then the route map
 * (activity) or the exercises (workout). Newest first; tap opens it. iOS: DayDoneCard.
 */
@Composable
fun DayDoneCard(
    items: List<DayDoneItem>,
    day: java.time.LocalDate,
    title: String,
    onOpenWorkout: (WorkoutSessionResponse) -> Unit,
    onOpenActivity: (RecordedActivity) -> Unit,
    /** A workout finished too soon (sets left): carry on live (true) or quick log the rest (false). */
    onContinue: ((WorkoutSessionResponse, live: Boolean) -> Unit)? = null,
) {
    if (items.isEmpty()) return
    val list = remember(items) { items.sortedByDescending { it.startMillis } }
    val keys = list.map { it.key }
    val pager = rememberPagerState { list.size }
    // Another day (a new set of items) starts on its latest.
    LaunchedEffect(keys) { pager.scrollToPage(0) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardFill).padding(vertical = 14.dp)) {
        androidx.compose.material3.Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.55f),
            modifier = Modifier.padding(horizontal = 18.dp))
        Spacer(Modifier.height(8.dp))
        HorizontalPager(state = pager, key = { list[it].key }) { page ->
            when (val item = list[page]) {
                is DayDoneItem.Activity ->
                    com.vasilisneo.trackstar.ui.screens.main.activity.ActivityCarouselPage(item.activity, onOpenActivity)
                is DayDoneItem.Workout -> WorkoutPage(item.session, item.session.movedNote(day),
                    onContinue = onContinue?.takeIf { item.session.hasSetsLeft }?.let { c -> { live: Boolean -> c(item.session, live) } }) { onOpenWorkout(item.session) }
            }
        }
        if (list.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)) {
                list.indices.forEach { i ->
                    Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White.copy(alpha = if (pager.currentPage == i) 0.6f else 0.2f)))
                }
            }
        }
    }
}

/** Title and start time, then time / sets / exercises, then the exercises where an activity has its map. */
@Composable
private fun WorkoutPage(session: WorkoutSessionResponse, note: String?, onContinue: ((live: Boolean) -> Unit)? = null, onOpen: () -> Unit) {
    val data = session.sessionData
    val exercises = data?.exercises.orEmpty()
    val total = exercises.sumOf { it.sets.size }
    val done = exercises.sumOf { ex -> ex.sets.count { it.actualPerformance != null } }
    val start = data?.let { ((it.completedAt - it.durationSeconds) * 1000).toLong() } ?: 0L
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onOpen)
            .padding(horizontal = 18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.FitnessCenter, contentDescription = null, tint = TrackstarAccent, modifier = Modifier.size(17.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                androidx.compose.material3.Text(data?.title?.trim()?.ifEmpty { null } ?: tr("Workout"), fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (start > 0) androidx.compose.material3.Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        append(java.time.Instant.ofEpochMilli(start).atZone(java.time.ZoneId.systemDefault())
                            .format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT)))
                        if (note != null) {
                            pushStyle(androidx.compose.ui.text.SpanStyle(color = Color(0xFFFF9500).copy(alpha = 0.8f)))
                            append(" · $note")
                            pop()
                        }
                    },
                    fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            if (onContinue != null) {
                // "Continue": resume live or quick log the sets left.
                var menu by remember { androidx.compose.runtime.mutableStateOf(false) }
                Box {
                    Text("Continue", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TrackstarAccent,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { menu = true }.padding(horizontal = 4.dp, vertical = 8.dp))
                    androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        androidx.compose.material3.DropdownMenuItem(text = { Text("Resume live session") }, onClick = { menu = false; onContinue(true) })
                        androidx.compose.material3.DropdownMenuItem(text = { Text("Quick log the rest") }, onClick = { menu = false; onContinue(false) })
                    }
                }
            } else {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color.White.copy(alpha = 0.3f),
                    modifier = Modifier.size(20.dp))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf(
                ActivityFormat.duration(session.durationSeconds ?: data?.durationSeconds ?: 0) to "Time",
                "$done/$total" to "Sets",
                "${exercises.size}" to "Exercises",
            ).forEach { (value, label) ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    androidx.compose.material3.Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                    Text(label, fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
                }
            }
        }
        // The exercises in the map's place: done / total sets each, up to five, then "+N more".
        Column(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.05f))
            .padding(horizontal = 14.dp, vertical = 8.dp)) {
            exercises.take(5).forEach { ex ->
                val d = ex.sets.count { it.actualPerformance != null }
                val t = ex.sets.size
                val all = t > 0 && d == t
                Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (all) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, contentDescription = null,
                        tint = if (all) DoneGreen else Color.White.copy(alpha = 0.35f), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    androidx.compose.material3.Text(ex.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    androidx.compose.material3.Text("$d/$t", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.55f))
                }
            }
            if (exercises.size > 5) androidx.compose.material3.Text(trf("+%s more", exercises.size - 5), fontSize = 12.sp,
                fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.45f), modifier = Modifier.padding(top = 4.dp))
        }
    }
}

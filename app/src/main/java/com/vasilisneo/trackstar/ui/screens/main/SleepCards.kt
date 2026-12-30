package com.vasilisneo.trackstar.ui.screens.main

// Health Connect sleep: the Home card (last night's sleep, bedtime and wake time, the stages through
// the night), the half-width tile (with the week's nights as bars) and the details sheet (any week
// or month, the nightly goal, a night's stages). Sleep is written to Health Connect by a watch or a
// sleep app (Samsung Health, Fitbit, Sleep as Android…). iOS: SleepViews.swift.

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.vasilisneo.trackstar.data.health.HealthConnectManager
import com.vasilisneo.trackstar.data.health.SleepNight
import com.vasilisneo.trackstar.ui.components.loadingShimmer
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.theme.trackstarBackground
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import androidx.compose.material3.Text as RawText

/** The nightly sleep goal in minutes, set on the Sleep sheet (kept on the phone). iOS: SleepGoal. */
object SleepGoal {
    const val KEY = "sleep.goalMinutes"
    const val DEFAULT = 480
    const val MIN = 300
    const val MAX = 660
    const val STEP = 15
}

object SleepFormat {
    /** "7h 32m" ("8h" on the hour, "45m" under one). */
    fun duration(seconds: Long): String {
        val minutes = Math.round(seconds / 60.0).toInt()
        val h = minutes / 60; val m = minutes % 60
        return when { h == 0 -> "${m}m"; m == 0 -> "${h}h"; else -> "${h}h ${m}m" }
    }

    fun minutes(minutes: Int): String = duration(minutes * 60L)

    /** "11:48 PM" / "23:48", as the phone shows times. */
    fun time(i: Instant): String = i.atZone(ZoneId.systemDefault()).toLocalTime()
        .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault()))

    fun span(n: SleepNight): String = "${time(n.start)} – ${time(n.end)}"
}

private val CardFill = Color.White.copy(alpha = 0.06f)
private val SleepGreen = Color(0xFF34C759)
private val SleepOrange = Color(0xFFFF9500)

/** The last 7 nights against the goal: the average, how far under it, and what to say about it. A
 *  single night says little, so nothing here judges one; it needs 3 nights or more. iOS: SleepSummary. */
class SleepSummary(
    /** Seconds asleep on each full night (3h+) of the 7. */
    val nights: List<Long>,
    val goalMinutes: Int,
) {
    enum class Tone(val color: Color) { Good(SleepGreen), Neutral(Color.White.copy(alpha = 0.5f)), Low(SleepOrange) }

    private val goal get() = goalMinutes * 60L
    val average: Long? get() = if (nights.size >= 3) nights.sum() / nights.size else null
    /** How far the average is under the goal (negative when over it). */
    val shortfall: Long? get() = average?.let { goal - it }
    val onGoal: Int get() = nights.count { it >= goal }

    /** "Avg 6h 50m · 1h 10m under goal" — the Home card's line. */
    val line: Pair<String, Tone>? get() {
        val avg = average ?: return null
        val short = shortfall ?: return null
        val a = trf("Avg %s", SleepFormat.duration(avg))
        if (short < 15 * 60) return "$a · ${tr("on goal")}" to Tone.Good
        return "$a · ${trf("%s under goal", SleepFormat.duration(short))}" to (if (short >= 45 * 60) Tone.Low else Tone.Neutral)
    }

    /** A sentence about the week when there's something worth saying: well under the goal, or doing
     *  well. Gentle — no medical advice, nothing about a single night. */
    val insight: Pair<String, Tone>? get() {
        val avg = average ?: return null
        val short = shortfall ?: return null
        return when {
            short >= 45 * 60 -> trf("You've averaged %1\$s over the last %2\$d nights, %3\$s under your goal. An earlier night or two would help your recovery.",
                SleepFormat.duration(avg), nights.size, SleepFormat.duration(short)) to Tone.Low
            nights.size >= 5 && onGoal >= 5 -> trf("%1\$d of your last %2\$d nights on goal. Nice, that's great for recovery.", onGoal, nights.size) to Tone.Good
            short <= 0 -> trf("You're averaging %s, right on your goal.", SleepFormat.duration(avg)) to Tone.Good
            else -> null
        }
    }
}

val SleepNight.Stage.color: Color
    get() = when (this) {
        SleepNight.Stage.Awake -> Color(0xFFFF8C66)
        SleepNight.Stage.Rem -> Color(0xFF73CCFF)
        SleepNight.Stage.Light -> Color(0xFF3380FF)
        SleepNight.Stage.Deep -> Color(0xFF6B52F2)
    }

@Composable
private fun rememberSleepGoal() = com.vasilisneo.trackstar.ui.util.rememberIntPref(SleepGoal.KEY, SleepGoal.DEFAULT)

private fun weekStartOf(d: LocalDate) = d.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))

// MARK: - Home card

/**
 * Last night's sleep (the night before [date]). Full width: the time asleep, bed and wake times and
 * the stages through the night (or the week's nights when there are no stages). Half width: the time
 * asleep against the goal and the week as bars.
 * @param preview the Add widget gallery: only looks (Health Connect asks once it's on Home); with no
 *   sleep this week, an intro instead.
 * @param sample a made-up night — the picture inside the intro.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun SleepCard(date: LocalDate, onOpen: () -> Unit = {}, half: Boolean = false, onLongPress: (() -> Unit)? = null,
              modifier: Modifier = Modifier, preview: Boolean = false, sample: Boolean = false) {
    val context = LocalContext.current
    val health = remember { HealthConnectManager(context) }
    var granted by remember { mutableStateOf(false) }
    var night by remember { mutableStateOf<SleepNight?>(null) }
    /** Seconds asleep each night of the week (Mon → Sun), null without one. */
    var week by remember { mutableStateOf<List<Long?>>(List(7) { null }) }
    /** The 7 nights up to the one shown (not the calendar week) — the average and its line. */
    var last7 by remember { mutableStateOf<List<Long>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    val weekStart = weekStartOf(date)
    val dayIndex = ChronoUnit.DAYS.between(weekStart, date).toInt()

    suspend fun refresh() {
        val sevenBack = date.minusDays(6)
        val nights = health.sleepNights(minOf(weekStart, sevenBack), weekStart.plusDays(7))
        week = (0 until 7).map { nights[weekStart.plusDays(it.toLong())]?.asleepSeconds }
        last7 = (0 until 7).mapNotNull { nights[sevenBack.plusDays(it.toLong())] }.filter { it.isFullNight }.map { it.asleepSeconds }
        night = nights[date]
        loaded = true
    }
    val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { result ->
        granted = result.containsAll(health.sleepPermissions); if (!granted) loaded = true
    }
    LaunchedEffect(Unit) {
        if (sample) {
            val n = SleepNight.sample(date)
            night = n
            week = listOf(7.2, 6.6, 7.9, 7.4, 8.1, 7.0, 7.6).map { (it * 3600).toLong() }.toMutableList<Long?>().also { it[dayIndex] = n.asleepSeconds }
            last7 = week.filterNotNull().filter { it >= 3 * 3600 }
            loaded = true
            return@LaunchedEffect
        }
        if (!health.isAvailable) { loaded = true; return@LaunchedEffect }
        when {
            health.hasSleepPermission() -> granted = true
            preview -> loaded = true
            else -> try { launcher.launch(health.sleepPermissions) } catch (_: IllegalStateException) { loaded = true }
        }
    }
    LaunchedEffect(date, granted) { if (granted && !sample) refresh() }
    val scope = rememberCoroutineScope()
    // Back from Health Connect or a sleep app, or a night just synced.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (granted && !sample) scope.launch { refresh() } }

    val goal by rememberSleepGoal()
    val goalSeconds = goal * 60L
    val nights = week.filterNotNull()
    val summary = SleepSummary(last7, goal)
    val intro = preview && !sample && loaded && nights.isEmpty()
    // No sleep all week (that has started): usually access is off or nothing records it.
    val noSleep = !preview && !sample && loaded && nights.isEmpty() && !weekStart.isAfter(LocalDate.now())
    val accent = TrackstarAccent

    Box(
        modifier.fillMaxWidth().height(164.dp).clip(RoundedCornerShape(20.dp)).background(CardFill)
            .loadingShimmer(!loaded, 20.dp)
            .combinedClickable(enabled = !preview, onClick = onOpen, onLongClick = onLongPress)
            .padding(if (half) 14.dp else 16.dp)
    ) {
        when {
            intro -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SleepHeader()
                    Text(if (half) "Last night's sleep from Health Connect." else "Last night's sleep from Health Connect, with your stages and the week.",
                        fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.65f))
                    Spacer(Modifier.weight(1f))
                    com.vasilisneo.trackstar.ui.components.IntroStartLabel()
                }
                if (!half) Box(Modifier.width(140.dp)) {
                    com.vasilisneo.trackstar.ui.components.PromoPreview(modifier = Modifier.offset(x = 30.dp, y = 6.dp)) {
                        SleepCard(date, sample = true)
                    }
                }
            }
            half -> Column(Modifier.fillMaxSize()) {
                SleepHeader()
                Spacer(Modifier.weight(1f))
                if (noSleep) { SleepHealthHint(granted, compact = true, available = health.isAvailable); return@Column }
                Row(verticalAlignment = Alignment.Bottom) {
                    val n = night
                    if (n != null) {
                        RawText(SleepFormat.duration(n.asleepSeconds), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                        Spacer(Modifier.width(4.dp))
                        if (n.asleepSeconds >= goalSeconds) Icon(Icons.Filled.CheckCircle, null, tint = SleepGreen, modifier = Modifier.padding(bottom = 6.dp).size(14.dp))
                        else RawText("/ " + SleepFormat.minutes(goal), fontSize = 12.sp, fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.45f), maxLines = 1, modifier = Modifier.padding(bottom = 5.dp))
                    } else RawText("–", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.45f))
                }
                summary.average?.let { avg ->
                    RawText(trf("Avg %s", SleepFormat.duration(avg)), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                        color = (summary.line?.second ?: SleepSummary.Tone.Neutral).color, maxLines = 1)
                }
                WeekBars(week, dayIndex, goalSeconds, Modifier.fillMaxWidth().height(30.dp).padding(top = 8.dp))
            }
            else -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SleepHeader()
                    val n = night
                    when {
                        n != null -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RawText(SleepFormat.duration(n.asleepSeconds), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                                if (n.asleepSeconds >= goalSeconds) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(Icons.Filled.CheckCircle, null, tint = SleepGreen, modifier = Modifier.size(15.dp))
                                }
                            }
                            RawText(SleepFormat.span(n), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.5f), maxLines = 1)
                            Spacer(Modifier.weight(1f))
                            SummaryLine(summary) ?: RawText(trf("Goal %s", SleepFormat.minutes(goal)), fontSize = 12.sp,
                                fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.5f), maxLines = 1)
                        }
                        noSleep -> { Spacer(Modifier.weight(1f)); SleepHealthHint(granted, available = health.isAvailable) }
                        else -> {
                            Text(if (date == LocalDate.now()) "No sleep recorded last night." else "No sleep recorded that night.",
                                fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.6f))
                            Spacer(Modifier.weight(1f))
                            SummaryLine(summary)
                        }
                    }
                }
                val n = night
                if (n != null && n.hasStages) SleepStagesChart(n, showsLabels = false, modifier = Modifier.width(140.dp).fillMaxHeight().padding(top = 6.dp))
                else if (!noSleep && nights.isNotEmpty()) Box(Modifier.width(130.dp).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                    WeekBars(week, dayIndex, goalSeconds, Modifier.fillMaxWidth().height(72.dp).padding(bottom = 4.dp))
                }
            }
        }
    }
}

/** The last 7 nights' average against the goal, coloured by how it's going; null (nothing drawn)
 *  until there are enough nights. */
@Composable
private fun SummaryLine(summary: SleepSummary): Unit? {
    val (text, tone) = summary.line ?: return null
    RawText(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = tone.color, maxLines = 1)
    return Unit
}

@Composable
private fun SleepHeader() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Bedtime, null, tint = TrackstarAccent, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text("Sleep", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

/** The week's nights: the one shown in accent, nights on goal green, the rest dimmed. */
@Composable
private fun WeekBars(week: List<Long?>, dayIndex: Int, goalSeconds: Long, modifier: Modifier) {
    val longest = maxOf(week.filterNotNull().maxOrNull() ?: 0L, goalSeconds, 1L)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom, modifier = modifier) {
        week.forEachIndexed { i, v ->
            val t = v ?: 0L
            Box(Modifier.weight(1f).fillMaxHeight(maxOf(0.06f, t.toFloat() / longest)).clip(RoundedCornerShape(50))
                .background(when { i == dayIndex -> TrackstarAccent; t >= goalSeconds -> SleepGreen.copy(alpha = 0.5f); else -> Color.White.copy(alpha = 0.15f) }))
        }
    }
}

// MARK: - Stages chart

/** The night from bedtime to waking, one lane per stage (awake on top, deep at the bottom). */
@Composable
fun SleepStagesChart(night: SleepNight, modifier: Modifier = Modifier, showsLabels: Boolean = true) {
    val lanes = listOf(SleepNight.Stage.Awake, SleepNight.Stage.Rem, SleepNight.Stage.Light, SleepNight.Stage.Deep)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (showsLabels) Column(Modifier.width(40.dp).fillMaxHeight()) {
                lanes.forEach { stage ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        Text(stage.label, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.45f))
                    }
                }
            }
            Canvas(Modifier.weight(1f).fillMaxHeight()) {
                val span = maxOf(Duration.between(night.start, night.end).seconds, 1L).toFloat()
                val laneH = size.height / lanes.size
                lanes.indices.forEach { i ->
                    val y = laneH * (i + 0.5f)
                    drawLine(Color.White.copy(alpha = 0.06f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                }
                night.segments.forEach { seg ->
                    val lane = lanes.indexOf(seg.stage).takeIf { it >= 0 } ?: return@forEach
                    val x0 = (Duration.between(night.start, seg.start).seconds / span * size.width).coerceAtLeast(0f)
                    val x1 = (Duration.between(night.start, seg.end).seconds / span * size.width).coerceAtMost(size.width)
                    val h = laneH * 0.62f
                    drawRoundRect(seg.stage.color, topLeft = Offset(x0, laneH * lane + (laneH - h) / 2),
                        size = Size(maxOf(2.dp.toPx(), x1 - x0), h), cornerRadius = CornerRadius(minOf(3.dp.toPx(), h / 2)))
                }
            }
        }
        if (showsLabels) Row(Modifier.fillMaxWidth().padding(start = 48.dp)) {
            RawText(SleepFormat.time(night.start), fontSize = 10.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.4f))
            Spacer(Modifier.weight(1f))
            RawText(SleepFormat.time(night.end), fontSize = 10.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.4f))
        }
    }
}

// MARK: - No sleep

/** "No sleep yet?": Health Connect itself, Trackstar's access to it, or (access given but nothing
 *  there) a watch or sleep app sending sleep into it. Mirrors iOS SleepHealthHint. */
@Composable
private fun SleepHealthHint(granted: Boolean, modifier: Modifier = Modifier, compact: Boolean = false, available: Boolean = true) {
    val context = LocalContext.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(when {
                !available && compact -> "Sleep comes from Health Connect."
                !available -> "Sleep comes from Health Connect. Install or update it to see it here."
                compact -> "No sleep yet? It comes from Health Connect."
                !granted -> "No sleep yet? It comes from Health Connect. Check Trackstar can read it."
                else -> "No sleep yet? Wear your watch to bed, or let your sleep app share sleep with Health Connect."
            },
            fontSize = if (compact) 11.sp else 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.6f))
        val (label, intent) = if (!available) "Get Health Connect" to android.content.Intent(android.content.Intent.ACTION_VIEW,
            android.net.Uri.parse("market://details?id=com.google.android.apps.healthdata"))
        else (if (granted) "Open Health Connect" else "Check access") to android.content.Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
        if (!compact) Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f))
                .clickable { runCatching { context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            Icon(Icons.Filled.Favorite, null, tint = Color.White, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
        }
    }
}

// MARK: - Details sheet

private enum class SleepScale(val label: String) { Week("Week"), Month("Month") }

/** Sleep for any week or month (‹ › step back and forward): the nightly goal, the average, nights
 *  on goal, a bar per night, and one night's stages (the latest, or the one tapped). Mirrors iOS
 *  SleepDetailSheet. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SleepDetailSheet(onClose: () -> Unit) {
    val context = LocalContext.current
    val health = remember { HealthConnectManager(context) }
    val scope = rememberCoroutineScope()
    // Locked like the other full sheets: only the X closes it (sliding it down first).
    var allowHide by remember { mutableStateOf(false) }
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != androidx.compose.material3.SheetValue.Hidden || allowHide },
    )
    fun close() {
        allowHide = true
        scope.launch { sheetState.hide(); onClose() }
    }

    var scale by remember { mutableStateOf(SleepScale.Week) }
    /** 0 = the current week / month, -1 the one before, and so on. */
    var offset by remember { mutableStateOf(0) }
    var nights by remember { mutableStateOf<Map<LocalDate, SleepNight>>(emptyMap()) }
    var selected by remember { mutableStateOf<Int?>(null) }
    var granted by remember { mutableStateOf(true) }
    var loaded by remember { mutableStateOf(false) }
    /** The last 7 nights up to today, whatever range is shown — the insight at the top. */
    var last7 by remember { mutableStateOf<List<Long>>(emptyList()) }
    var goal by rememberSleepGoal()
    val today = LocalDate.now()
    LaunchedEffect(Unit) {
        val start = today.minusDays(6)
        val recent = health.sleepNights(start, today.plusDays(1))
        last7 = (0 until 7).mapNotNull { recent[start.plusDays(it.toLong())] }.filter { it.isFullNight }.map { it.asleepSeconds }
    }
    val range: Pair<LocalDate, LocalDate> = when (scale) {
        SleepScale.Week -> weekStartOf(today).plusWeeks(offset.toLong()).let { it to it.plusWeeks(1) }
        SleepScale.Month -> today.withDayOfMonth(1).plusMonths(offset.toLong()).let { it to it.plusMonths(1) }
    }
    /** Every day of the range up to today. */
    val days = generateSequence(range.first) { it.plusDays(1) }.takeWhile { it.isBefore(range.second) && !it.isAfter(today) }.toList()
    LaunchedEffect(scale, offset) {
        selected = null
        granted = health.isAvailable && health.hasSleepPermission()
        nights = health.sleepNights(range.first, range.second)
        loaded = true
    }

    val rangeTitle = when {
        scale == SleepScale.Week && offset == 0 -> "This week"
        scale == SleepScale.Week && offset == -1 -> "Last week"
        scale == SleepScale.Month && offset == 0 -> "This month"
        scale == SleepScale.Month && offset == -1 -> "Last month"
        scale == SleepScale.Week -> {
            val last = range.second.minusDays(1)
            val f = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
            "${range.first.format(DateTimeFormatter.ofPattern(if (range.first.year == last.year) "d MMM" else "d MMM yyyy", Locale.ENGLISH))} – ${last.format(f)}"
        }
        else -> range.first.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))
    }
    val recorded = days.mapNotNull { nights[it] }
    // Full nights only (see SleepNight.isFullNight) — what the average and nights on goal count.
    val counted = recorded.filter { it.isFullNight }
    val average = if (counted.isEmpty()) null else counted.sumOf { it.asleepSeconds } / counted.size
    val goalSeconds = goal * 60L
    // The night shown under the chart: the one tapped, or the latest in the range.
    val shownIndex = selected?.takeIf { it in days.indices } ?: days.indexOfLast { nights[it] != null }.takeIf { it >= 0 }

    val scroll = androidx.compose.foundation.rememberScrollState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val collapse = with(density) { (scroll.value / 60.dp.toPx()).coerceIn(0f, 1f) }
    val navBarBottom = androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val accent = TrackstarAccent

    com.vasilisneo.trackstar.ui.components.TrackstarBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        dragHandle = null,
        contentWindowInsets = { androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0) },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.93f)
                .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .trackstarBackground()
        ) {
            // Nav bar: X, centered inline title (fades in as the large title scrolls away), 44dp balance.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp)
            ) {
                com.vasilisneo.trackstar.ui.components.GlassCircleIconButton(onClick = { close() }, contentDescription = tr("Close"), icon = Icons.Filled.Close)
                Text("Sleep", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f).alpha(collapse))
                Spacer(Modifier.size(44.dp))
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll)
                    .padding(start = 16.dp, end = 16.dp, bottom = 40.dp + navBarBottom)
            ) {
                Text("Sleep", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White,
                    modifier = Modifier.padding(top = 8.dp).alpha(1f - collapse))

                SleepSummary(last7, goal).insight?.let { (text, tone) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(tone.color.copy(alpha = 0.12f))
                            .border(1.dp, tone.color.copy(alpha = 0.3f), RoundedCornerShape(18.dp)).padding(16.dp)) {
                        Icon(if (tone == SleepSummary.Tone.Low) Icons.Filled.Bedtime else Icons.Filled.CheckCircle, null,
                            tint = tone.color, modifier = Modifier.size(18.dp))
                        RawText(text, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.85f))
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SleepScale.entries.forEach { sc ->
                        val on = scale == sc
                        Text(sc.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            color = if (on) Color.White else Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) accent else Color.White.copy(alpha = 0.08f))
                                .clickable { scale = sc; offset = 0 }.padding(horizontal = 14.dp, vertical = 9.dp))
                    }
                }

                // The nightly goal: − / + in 15 minutes. The Home card uses it.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardFill).padding(16.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Nightly goal", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.45f))
                        RawText(SleepFormat.minutes(goal), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    RoundButton(Icons.Filled.Remove, "Lower goal", goal > SleepGoal.MIN) { goal = (goal - SleepGoal.STEP).coerceIn(SleepGoal.MIN, SleepGoal.MAX) }
                    RoundButton(Icons.Filled.Add, "Raise goal", goal < SleepGoal.MAX) { goal = (goal + SleepGoal.STEP).coerceIn(SleepGoal.MIN, SleepGoal.MAX) }
                }

                // ‹ Last week › — back through earlier periods, forward up to the current one.
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    RoundButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous", true) { offset -= 1 }
                    Text(rangeTitle, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                        textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    RoundButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next", offset < 0) { offset += 1 }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SleepStat("Average", average?.let(SleepFormat::duration) ?: "–", Modifier.weight(1f))
                    SleepStat("Nights on goal", if (counted.isEmpty()) "–" else "${counted.count { it.asleepSeconds >= goalSeconds }} / ${counted.size}", Modifier.weight(1f))
                }

                if (loaded && (!granted || (offset == 0 && recorded.isEmpty()))) {
                    SleepHealthHint(granted, Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(16.dp),
                        available = health.isAvailable)
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(16.dp)) {
                    Text(rangeTitle, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.5f))
                    // Bars for the whole range (days still to come are empty).
                    val all = generateSequence(range.first) { it.plusDays(1) }.takeWhile { it.isBefore(range.second) }.toList()
                    SleepBarChart(
                        values = all.map { nights[it]?.asleepSeconds ?: 0L },
                        labels = all.map { d ->
                            if (scale == SleepScale.Month) { if ((d.dayOfMonth - 1) % 5 == 0) d.dayOfMonth.toString() else "" }
                            else d.format(DateTimeFormatter.ofPattern("EEEEE", Locale.ENGLISH))
                        },
                        goalSeconds = goalSeconds,
                        selected = shownIndex,
                        onSelect = { i -> if (i in days.indices) selected = i },
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                    )
                }

                shownIndex?.let { i -> nights[days[i]]?.let { NightCard(days[i], it) } }
            }
        }
    }
}

@Composable
private fun NightCard(day: LocalDate, night: SleepNight) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(16.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                RawText(day.format(DateTimeFormatter.ofPattern("EEEE d MMM", Locale.ENGLISH)), fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.55f))
                RawText(SleepFormat.duration(night.asleepSeconds), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Asleep", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.45f))
                RawText(SleepFormat.span(night), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.8f))
            }
        }
        if (night.hasStages) {
            SleepStagesChart(night, Modifier.fillMaxWidth().height(130.dp))
            val total = maxOf(Duration.between(night.start, night.end).seconds, 1L)
            listOf(SleepNight.Stage.Awake, SleepNight.Stage.Rem, SleepNight.Stage.Light, SleepNight.Stage.Deep).forEach { stage ->
                val t = night.seconds(stage)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(stage.color))
                    Spacer(Modifier.width(8.dp))
                    Text(stage.label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.75f))
                    Spacer(Modifier.weight(1f))
                    RawText(SleepFormat.duration(t), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    RawText("${Math.round(t * 100.0 / total)}%", fontSize = 12.sp, fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.45f), textAlign = TextAlign.End, modifier = Modifier.width(38.dp))
                }
            }
        } else Text("No sleep stages for this night.", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.5f))
    }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(40.dp).clip(CircleShape)
            .background(Color.White.copy(alpha = if (enabled) 0.08f else 0.03f))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Icon(icon, contentDescription = tr(label), tint = Color.White.copy(alpha = if (enabled) 0.85f else 0.2f), modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun SleepStat(title: String, value: String, modifier: Modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.clip(RoundedCornerShape(18.dp)).background(CardFill).padding(16.dp)) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.45f))
        RawText(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
    }
}

/** A bar per night in hours (green on goal), the goal as a dashed line, tap to pick a night. */
@Composable
private fun SleepBarChart(values: List<Long>, labels: List<String>, goalSeconds: Long, selected: Int?,
                          onSelect: (Int) -> Unit, modifier: Modifier) {
    val topHours = maxOf(((values.maxOrNull() ?: 0L) / 3600.0), goalSeconds / 3600.0, 8.0)
    val axisMax = (Math.ceil(topHours / 2) * 2).coerceAtLeast(10.0)
    val ticks = (2..axisMax.toInt() step 2).toList()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val labelPx = with(density) { 10.sp.toPx() }
    Canvas(modifier.pointerInput(values.size) {
        detectTapGestures { pos ->
            if (values.isEmpty()) return@detectTapGestures
            val slot = (size.width - 34.dp.toPx()) / values.size
            val i = (pos.x / slot).toInt()
            if (i in values.indices) onSelect(i)
        }
    }) {
        if (values.isEmpty()) return@Canvas
        val axisW = 34.dp.toPx()
        val bottomH = 18.dp.toPx()
        val plotW = size.width - axisW
        val plotH = size.height - bottomH
        fun y(hours: Double) = (plotH * (1 - hours / axisMax)).toFloat()
        val paint = android.graphics.Paint().apply { isAntiAlias = true; textSize = labelPx }
        (listOf(0) + ticks).forEach { t ->
            drawLine(Color.White.copy(alpha = 0.06f), Offset(0f, y(t.toDouble())), Offset(plotW, y(t.toDouble())), 1.dp.toPx())
            paint.color = android.graphics.Color.argb(90, 255, 255, 255)
            drawContext.canvas.nativeCanvas.drawText("${t}h", plotW + 6.dp.toPx(), y(t.toDouble()) + labelPx / 3, paint)
        }
        val slot = plotW / values.size
        val barW = (slot * 0.6f).coerceAtMost(28.dp.toPx())
        values.forEachIndexed { i, v ->
            val x = slot * i + (slot - barW) / 2
            val top = y(v / 3600.0)
            val on = selected == null || selected == i
            val color = if (v >= goalSeconds) SleepGreen else TrackstarAccent
            if (v > 0) drawRoundRect(color.copy(alpha = if (on) 1f else 0.45f), topLeft = Offset(x, top),
                size = Size(barW, plotH - top), cornerRadius = CornerRadius(minOf(4.dp.toPx(), barW / 2)))
            val l = labels.getOrNull(i).orEmpty()
            if (l.isNotEmpty()) {
                paint.color = android.graphics.Color.argb(100, 255, 255, 255)
                paint.textAlign = android.graphics.Paint.Align.CENTER
                drawContext.canvas.nativeCanvas.drawText(l, x + barW / 2, size.height - 2.dp.toPx(), paint)
                paint.textAlign = android.graphics.Paint.Align.LEFT
            }
        }
        drawLine(SleepGreen.copy(alpha = 0.6f), Offset(0f, y(goalSeconds / 3600.0)), Offset(plotW, y(goalSeconds / 3600.0)), 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 3.dp.toPx())))
    }
}

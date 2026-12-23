package com.vasilisneo.trackstar.ui.screens.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Remove
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import com.vasilisneo.trackstar.ui.theme.trackstarBackground
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import com.vasilisneo.trackstar.ui.i18n.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.vasilisneo.trackstar.ui.components.loadingShimmer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import androidx.activity.compose.rememberLauncherForActivityResult
import com.vasilisneo.trackstar.data.health.HealthConnectManager
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** The daily step goal, set on the Steps sheet (kept on the phone); the Home cards show progress
 *  towards it. iOS: StepGoal. */
object StepGoal {
    const val KEY = "steps.goal"
    const val DEFAULT = 10_000
    const val MIN = 2_000
    const val MAX = 30_000
    const val STEP = 500
}

@Composable
private fun rememberStepGoal() = com.vasilisneo.trackstar.ui.util.rememberIntPref(StepGoal.KEY, StepGoal.DEFAULT)
private val CardFill = Color.White.copy(alpha = 0.06f)
private val StepsGreen = Color(0xFF34C759)

// MARK: - Daily card (Workout home) — cumulative steps through the selected day

@Composable
/**
 * @param preview the Add widget gallery: only looks (the Health Connect request comes once the card
 *   is on Home), and with no steps this week it's an intro instead of a card full of zeros.
 * @param sample made-up steps — the picture inside the intro.
 */
fun DailyStepsCard(date: LocalDate, modifier: Modifier = Modifier, preview: Boolean = false, sample: Boolean = false) {
    val context = LocalContext.current
    val health = remember { HealthConnectManager(context) }
    var granted by remember { mutableStateOf(false) }
    var steps by remember { mutableStateOf(0) }
    var hourly by remember { mutableStateOf(List(24) { 0 }) }
    var weekTotal by remember { mutableStateOf(0) }
    // Shimmer until the first Health Connect query returns (or access is refused).
    var loaded by remember { mutableStateOf(false) }
    val weekStart = date.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))

    val launcher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { result -> granted = result.containsAll(health.permissions); if (!granted) loaded = true }

    LaunchedEffect(Unit) {
        if (sample) {
            hourly = listOf(0, 0, 0, 0, 0, 0, 120, 640, 980, 310, 260, 340, 520, 380, 290, 330, 410, 760, 820, 240, 140, 60, 0, 0)
            steps = hourly.sum(); weekTotal = 41_280; loaded = true
            return@LaunchedEffect
        }
        // No Health Connect (or it needs an update): show the hint, not an empty card.
        if (!health.isAvailable) { loaded = true; return@LaunchedEffect }
        when {
            health.hasStepsPermission() -> granted = true
            preview -> loaded = true
            else -> launcher.launchIfAttached(health.permissions)
        }
    }
    LaunchedEffect(date, granted) {
        if (granted && !sample) {
            steps = health.steps(date)
            hourly = health.hourlySteps(date)
            weekTotal = health.weeklySteps(weekStart).sum()
            loaded = true
        }
    }
    // Re-query when the screen resumes (returning from another tab/app) so steps aren't stale.
    val scope = rememberCoroutineScope()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (granted) scope.launch {
            steps = health.steps(date)
            hourly = health.hourlySteps(date)
            weekTotal = health.weeklySteps(weekStart).sum()
        }
    }

    if (preview && loaded && weekTotal == 0) { StepsIntro(date, modifier); return }
    // On Home, no steps all week usually means Health Connect access is off.
    // A future week has no steps yet — nothing to check, so no hint.
    val noSteps = !preview && !sample && loaded && weekTotal == 0 && !weekStart.isAfter(LocalDate.now())

    val goal by rememberStepGoal()
    val accent = TrackstarAccent
    val axisMax = stepsAxisMax(steps)
    val ticks = stepsTicks(steps)
    // Progress is "real" up to this hour: past days are complete, today stops at the current hour.
    val nowHour = if (date == LocalDate.now() && !sample) java.time.LocalTime.now().hour else 23
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardFill)
            .loadingShimmer(!loaded, 22.dp)
            .padding(horizontal = 18.dp, vertical = 22.dp)
    ) {
        // Left column: today's steps on top, this week's total pinned to the bottom. Fixed to the
        // graph height (NOT fillMaxHeight — in a LazyColumn item that has unbounded height, so the
        // card would balloon to fill the screen).
        Column(modifier = Modifier.width(116.dp).height(104.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.DirectionsWalk, null, tint = accent, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text("Steps", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.55f))
            }
            Spacer(Modifier.height(4.dp))
            Text("%,d".format(steps), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
            // A bar towards the daily goal, and the goal (a tick once it's reached).
            val fraction = if (goal > 0) (steps.toFloat() / goal).coerceIn(0f, 1f) else 0f
            val reached = fraction >= 1f
            androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f))) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(fraction).height(4.dp).clip(RoundedCornerShape(50))
                    .background(if (reached) StepsGreen else accent))
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (reached) {
                    Icon(Icons.Filled.CheckCircle, null, tint = StepsGreen, modifier = Modifier.size(11.dp))
                    Spacer(Modifier.width(3.dp))
                }
                androidx.compose.material3.Text(com.vasilisneo.trackstar.ui.i18n.trf("Goal %s", "%,d".format(goal)), fontSize = 11.sp,
                    fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.5f), maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            Text("%,d this week".format(weekTotal), fontSize = 12.sp, color = Color.White.copy(alpha = 0.45f))
        }
        Spacer(Modifier.width(16.dp))
        if (noSteps) {
            StepsHealthHint(granted, Modifier.weight(1f).height(104.dp), available = health.isAvailable)
        } else CumulativeStepsChart(
            hourly = hourly, axisMax = axisMax, ticks = ticks, nowHour = nowHour, accent = accent,
            modifier = Modifier.weight(1f).height(104.dp)
        )
    }
}

/** No steps yet, in Add widget: what the card is for, and the card itself in use. */
@Composable
private fun StepsIntro(date: LocalDate, modifier: Modifier) {
    androidx.compose.foundation.layout.Box(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardFill)) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 22.dp).padding(end = 130.dp).height(104.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.DirectionsWalk, null, tint = TrackstarAccent, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text("Steps", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.55f))
            }
            Text("See today's steps from Health Connect, with your day as a chart and the week's total.",
                fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.75f))
            Spacer(Modifier.weight(1f))
            com.vasilisneo.trackstar.ui.components.IntroStartLabel()
        }
        androidx.compose.foundation.layout.Box(Modifier.align(Alignment.TopEnd).width(140.dp)) {
            com.vasilisneo.trackstar.ui.components.PromoPreview(height = 148.dp,
                modifier = Modifier.offset(x = 34.dp, y = 26.dp)) {
                DailyStepsCard(date, sample = true)
            }
        }
    }
}

/** "No steps yet?" — what's missing and one button to fix it: Health Connect itself, Trackstar's
 *  access to it, or (access given but nothing there) a step counter sending steps into it — Health
 *  Connect only counts steps itself on newer Android. Mirrors iOS StepsHealthHint. */
@Composable
private fun StepsHealthHint(granted: Boolean, modifier: Modifier = Modifier, compact: Boolean = false, available: Boolean = true) {
    val context = LocalContext.current
    val source = remember { if (available && granted) StepSource.find(context) else null }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(when {
                !available && compact -> "Steps come from Health Connect."
                !available -> "Steps come from Health Connect. Install or update it to see them here."
                !granted && compact -> "No steps yet? They come from Health Connect."
                !granted -> "No steps yet? Steps come from Health Connect. Check Trackstar can read them."
                compact -> "No steps yet?"
                else -> source!!.hint
             },
            fontSize = if (compact) 11.sp else 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.6f))
        val (label, intent) = when {
            !available -> "Get Health Connect" to android.content.Intent(android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse("market://details?id=com.google.android.apps.healthdata"))
            !granted -> "Check access" to android.content.Intent(androidx.health.connect.client.HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
            else -> (if (compact) source!!.shortLabel else source!!.label) to source.intent
        }
        Row(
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

/** Where this phone's steps can come from, for the empty Steps card. */
private class StepSource(val hint: String, val label: String, val intent: android.content.Intent) {
    /** The app's name alone, for the narrow half tile ("Open Samsung Health" → "Samsung Health"). */
    val shortLabel get() = label.removePrefix("Open ").removePrefix("Get ")

    companion object {
        private const val SAMSUNG_HEALTH = "com.sec.android.app.shealth"
        private const val GOOGLE_FIT = "com.google.android.apps.fitness"

        fun find(context: android.content.Context): StepSource {
            val pm = context.packageManager
            fun open(pkg: String) = pm.getLaunchIntentForPackage(pkg)
            fun store(pkg: String) = android.content.Intent(android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse("market://details?id=$pkg"))
            val samsung = android.os.Build.MANUFACTURER.equals("samsung", ignoreCase = true)
            return when {
                // Samsung: Samsung Health counts them; it shares them once connected in its settings.
                samsung -> open(SAMSUNG_HEALTH)?.let {
                    StepSource("No steps yet? In Samsung Health, connect Health Connect and allow Steps.", "Open Samsung Health", it)
                } ?: StepSource("No steps yet? Get Samsung Health to count them and share them with Health Connect.",
                    "Get Samsung Health", store(SAMSUNG_HEALTH))
                // Android 14+: Health Connect can count steps from the phone itself.
                android.os.Build.VERSION.SDK_INT >= 34 -> StepSource(
                    "No steps yet? Check Health Connect is counting steps, or connect a step counter app.",
                    "Open Health Connect",
                    android.content.Intent(androidx.health.connect.client.HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS))
                else -> open(GOOGLE_FIT)?.let {
                    StepSource("No steps yet? In Google Fit, allow it to share Steps with Health Connect.", "Open Google Fit", it)
                } ?: StepSource("No steps yet? Get a step counter like Google Fit and let it share steps with Health Connect.",
                    "Get Google Fit", store(GOOGLE_FIT))
            }
        }
    }
}

@Composable
private fun CumulativeStepsChart(hourly: List<Int>, axisMax: Int, ticks: List<Int>, nowHour: Int, accent: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val n = 24
        val maxF = axisMax.toFloat().coerceAtLeast(1f)
        fun px(i: Int) = size.width * i / (n - 1)
        fun py(v: Int) = size.height * (1f - (v / maxF).coerceIn(0f, 1f))

        // Baseline + a gridline at each tick.
        drawLine(Color.White.copy(alpha = 0.06f), Offset(0f, size.height), Offset(size.width, size.height), 1f)
        ticks.forEach { t ->
            val y = size.height * (1f - t / maxF)
            drawLine(Color.White.copy(alpha = 0.06f), Offset(0f, y), Offset(size.width, y), 1f)
        }

        // Cumulative running total per hour.
        var running = 0
        val pts = (0 until n).map { running += hourly[it]; Offset(px(it), py(running)) }
        val cut = nowHour.coerceIn(0, n - 1)

        // Filled area + solid line up to the current hour.
        val area = Path().apply {
            moveTo(0f, size.height)
            (0..cut).forEach { lineTo(pts[it].x, pts[it].y) }
            lineTo(pts[cut].x, size.height)
            close()
        }
        drawPath(area, Brush.verticalGradient(listOf(accent.copy(alpha = 0.35f), accent.copy(alpha = 0.02f))))

        val line = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            (1..cut).forEach { lineTo(pts[it].x, pts[it].y) }
        }
        drawPath(line, accent, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))

        // Faded dashed line flat across the rest of the day.
        if (cut < n - 1) {
            val faded = Path().apply {
                moveTo(pts[cut].x, pts[cut].y)
                (cut + 1 until n).forEach { lineTo(pts[it].x, pts[it].y) }
            }
            drawPath(faded, accent.copy(alpha = 0.22f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))))
        }
    }
}

// Y-axis grows with the day's steps in round-thousand ticks: pick a round step (1k, then 2k, 5k,
// 10k… as the count climbs, keeping ≤5 ticks) and round the top up to the next multiple of it — so
// 2,300 → top 3,000 (1k/2k/3k) and 5,000 → top 6,000 (not a half-empty 10k).
private fun stepsAxisStep(steps: Int): Int =
    listOf(1000, 2000, 5000, 10000, 20000, 50000, 100000).firstOrNull { steps / it + 1 <= 5 } ?: 100000

private fun stepsAxisMax(steps: Int): Int {
    val step = stepsAxisStep(steps)
    val m = (steps / step + 1) * step
    return if (m / step < 3) 3 * step else m   // always show at least 3 ticks
}

private fun stepsTicks(steps: Int): List<Int> {
    val step = stepsAxisStep(steps)
    val max = stepsAxisMax(steps)
    return generateSequence(step) { it + step }.takeWhile { it <= max }.toList()
}

private fun kLabel(v: Int): String {
    if (v == 0) return "0"
    val k = v / 1000.0
    return if (k == kotlin.math.floor(k)) "${k.toInt()}k" else "%.1fk".format(k)
}

// MARK: - Weekly chart (Stats) — steps per day, tap a bar to inspect it

@Composable
fun WeeklyStepsCard(weekStart: LocalDate, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val health = remember { HealthConnectManager(context) }
    var granted by remember { mutableStateOf(false) }
    var days by remember { mutableStateOf(List(7) { 0 }) }
    var selected by remember { mutableStateOf<Int?>(null) }

    val launcher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { result -> granted = result.containsAll(health.permissions) }

    LaunchedEffect(Unit) {
        if (!health.isAvailable) return@LaunchedEffect
        if (health.hasStepsPermission()) granted = true else launcher.launchIfAttached(health.permissions)
    }
    LaunchedEffect(weekStart, granted) {
        if (granted) days = health.weeklySteps(weekStart)
    }
    // Re-query when the screen resumes so the week's steps aren't stale.
    val scope = rememberCoroutineScope()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (granted) scope.launch { days = health.weeklySteps(weekStart) }
    }

    if (!health.isAvailable) return

    val accent = TrackstarAccent
    val dateFmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH) }

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Steps this week", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Spacer(Modifier.weight(1f))
            val sel = selected
            if (sel != null) {
                Text(
                    "%,d · %s".format(days[sel], weekStart.plusDays(sel.toLong()).format(dateFmt)),
                    fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f)
                )
            } else {
                Text("%,d total".format(days.sum()), fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
            }
        }

        val maxSteps = (days.maxOrNull() ?: 0).coerceAtLeast(1)
        Canvas(
            modifier = Modifier.fillMaxWidth().height(130.dp).pointerInput(Unit) {
                detectTapGestures { offset ->
                    val idx = (offset.x / (size.width / 7f)).toInt().coerceIn(0, 6)
                    selected = if (selected == idx) null else idx
                }
            }
        ) {
            drawLine(Color.White.copy(alpha = 0.06f), Offset(0f, 0f), Offset(size.width, 0f), 1f)
            drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, size.height), Offset(size.width, size.height), 1f)
            val slot = size.width / 7f
            val barW = 18.dp.toPx()
            days.forEachIndexed { i, count ->
                val h = (count.toFloat() / maxSteps) * size.height
                val left = i * slot + (slot - barW) / 2
                val dim = selected != null && selected != i
                drawRoundRect(
                    color = if (dim) accent.copy(alpha = 0.3f) else accent,
                    topLeft = Offset(left, size.height - h),
                    size = Size(barW, h.coerceAtLeast(0f)),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                )
            }
        }

        Row(Modifier.fillMaxWidth()) {
            (0 until 7).forEach { i ->
                Text(
                    weekStart.plusDays(i.toLong()).dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.ENGLISH),
                    fontSize = 11.sp, color = Color.White.copy(alpha = 0.4f),
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                )
            }
        }
    }
}


/** Half-width Steps tile beside Activity on Home: today's count, the week total and a mini week of
 *  bars (today's in accent). Mirrors iOS's StepsHalfTile. */
@Composable
fun StepsHalfTile(date: LocalDate, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val health = remember { HealthConnectManager(context) }
    var granted by remember { mutableStateOf(false) }
    var steps by remember { mutableStateOf(0) }
    var week by remember { mutableStateOf(List(7) { 0 }) }
    var loaded by remember { mutableStateOf(false) }
    val weekStart = date.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
    val dayIndex = java.time.temporal.ChronoUnit.DAYS.between(weekStart, date).toInt()

    val launcher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { result -> granted = result.containsAll(health.permissions); if (!granted) loaded = true }
    LaunchedEffect(Unit) {
        if (!health.isAvailable) { loaded = true; return@LaunchedEffect }
        if (health.hasStepsPermission()) granted = true else launcher.launchIfAttached(health.permissions)
    }
    LaunchedEffect(date, granted) {
        if (granted) {
            steps = health.steps(date)
            week = health.weeklySteps(weekStart)
            loaded = true
        }
    }
    val scope = rememberCoroutineScope()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (granted) scope.launch { steps = health.steps(date); week = health.weeklySteps(weekStart) }
    }

    val goal by rememberStepGoal()
    val accent = TrackstarAccent
    Column(
        modifier = modifier.fillMaxWidth().height(164.dp).clip(RoundedCornerShape(20.dp)).background(CardFill)
            .loadingShimmer(!loaded, 20.dp).padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.layout.Box(
                Modifier.size(32.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.DirectionsWalk, null, tint = accent, modifier = Modifier.size(15.dp)) }
            Spacer(Modifier.width(8.dp))
            Text("Steps", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Spacer(Modifier.weight(1f))
        if (loaded && week.all { it == 0 } && !weekStart.isAfter(LocalDate.now())) { StepsHealthHint(granted, compact = true, available = health.isAvailable); return@Column }
        Row(verticalAlignment = Alignment.Bottom) {
            Text("%,d".format(steps), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
            Spacer(Modifier.width(4.dp))
            if (steps >= goal) Icon(Icons.Filled.CheckCircle, null, tint = StepsGreen, modifier = Modifier.padding(bottom = 6.dp).size(14.dp))
            else androidx.compose.material3.Text("/ " + "%,d".format(goal), fontSize = 12.sp, fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.45f), maxLines = 1, modifier = Modifier.padding(bottom = 5.dp))
        }
        Text(com.vasilisneo.trackstar.ui.i18n.trf("%s this week", "%,d".format(week.sum())), fontSize = 11.sp,
            fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.5f), maxLines = 1)
        // Mini week: today's bar in accent, the rest dimmed.
        val maxSteps = maxOf(week.maxOrNull() ?: 0, 1)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom,
            modifier = Modifier.fillMaxWidth().height(30.dp).padding(top = 8.dp)) {
            week.forEachIndexed { i, v ->
                androidx.compose.foundation.layout.Box(
                    Modifier.weight(1f).height(maxOf(4f, 22f * v / maxSteps).dp)
                        .clip(RoundedCornerShape(50)).background(if (i == dayIndex) accent else if (v >= goal) StepsGreen.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.15f))
                )
            }
        }
    }
}

/** The permission check above suspends; if the card leaves the screen meanwhile (a tab switch, the
 *  Stats list re-laying out) its launcher is unregistered and launch() throws. Skip it then — the
 *  card asks again the next time it appears. */
private fun <I> androidx.activity.result.ActivityResultLauncher<I>.launchIfAttached(input: I) {
    try { launch(input) } catch (_: IllegalStateException) { }
}

// MARK: - Details sheet (tap Steps on Home)

private enum class StepsScale(val label: String) { Week("Week"), Month("Month"), Year("Year") }

/** Steps for any week, month or year (‹ › step back and forward), with a bar chart, the total, the
 *  daily average and the best day (best month for a year). Mirrors iOS StepsDetailSheet. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun StepsDetailSheet(onClose: () -> Unit) {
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

    var scale by remember { mutableStateOf(StepsScale.Week) }
    /** 0 = the current week / month / year, -1 the one before, and so on. */
    var offset by remember { mutableStateOf(0) }
    var buckets by remember { mutableStateOf<List<Pair<LocalDate, Int>>>(emptyList()) }
    var selected by remember { mutableStateOf<Int?>(null) }
    var granted by remember { mutableStateOf(true) }
    var goal by rememberStepGoal()
    val byMonth = scale == StepsScale.Year
    val today = LocalDate.now()

    val range: Pair<LocalDate, LocalDate> = when (scale) {
        StepsScale.Week -> today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
            .plusWeeks(offset.toLong()).let { it to it.plusWeeks(1) }
        StepsScale.Month -> today.withDayOfMonth(1).plusMonths(offset.toLong()).let { it to it.plusMonths(1) }
        StepsScale.Year -> today.withDayOfYear(1).plusYears(offset.toLong()).let { it to it.plusYears(1) }
    }
    LaunchedEffect(scale, offset) {
        selected = null
        granted = health.isAvailable && health.hasStepsPermission()
        buckets = health.stepBuckets(range.first, range.second, byMonth)
    }

    val rangeTitle = when {
        scale == StepsScale.Week && offset == 0 -> "This week"
        scale == StepsScale.Week && offset == -1 -> "Last week"
        scale == StepsScale.Month && offset == 0 -> "This month"
        scale == StepsScale.Month && offset == -1 -> "Last month"
        scale == StepsScale.Year && offset == 0 -> "This year"
        scale == StepsScale.Year && offset == -1 -> "Last year"
        scale == StepsScale.Week -> {
            val last = range.second.minusDays(1)
            val f = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
            "${range.first.format(DateTimeFormatter.ofPattern(if (range.first.year == last.year) "d MMM" else "d MMM yyyy", Locale.ENGLISH))} – ${last.format(f)}"
        }
        scale == StepsScale.Month -> range.first.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))
        else -> range.first.year.toString()
    }
    val total = buckets.sumOf { it.second }
    // Only days up to today count towards the average (future days would drag it down).
    val dailyAverage = if (byMonth) {
        val end = minOf(today.plusDays(1), range.second)
        val days = java.time.temporal.ChronoUnit.DAYS.between(range.first, end).coerceAtLeast(1)
        (total / days).toInt()
    } else buckets.count { !it.first.isAfter(today) }.let { if (it == 0) 0 else total / it }
    val best = buckets.maxByOrNull { it.second }?.takeIf { it.second > 0 }
    fun label(d: LocalDate, wide: Boolean): String = d.format(DateTimeFormatter.ofPattern(when (scale) {
        StepsScale.Year -> if (wide) "MMMM" else "MMMMM"
        StepsScale.Month -> if (wide) "EEEE d MMM" else "d"
        StepsScale.Week -> if (wide) "EEEE d MMM" else "EEEEE"
    }, Locale.ENGLISH))

    val scroll = androidx.compose.foundation.rememberScrollState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val collapse = with(density) { (scroll.value / 60.dp.toPx()).coerceIn(0f, 1f) }
    val navBarBottom = androidx.compose.foundation.layout.WindowInsets.navigationBars
        .asPaddingValues().calculateBottomPadding()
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
                com.vasilisneo.trackstar.ui.components.GlassCircleIconButton(onClick = { close() }, contentDescription = "Close",
                    icon = androidx.compose.material.icons.Icons.Filled.Close)
                Text("Steps", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f).alpha(collapse))
                Spacer(Modifier.size(44.dp))
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll)
                    .padding(start = 16.dp, end = 16.dp, bottom = 40.dp + navBarBottom)
            ) {
                Text("Steps", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White,
                    modifier = Modifier.padding(top = 8.dp).alpha(1f - collapse))

                // Chips rather than a segmented control so longer labels fit.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StepsScale.entries.forEach { sc ->
                        val on = scale == sc
                        Text(sc.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            color = if (on) Color.White else Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) accent else Color.White.copy(alpha = 0.08f))
                                .clickable { scale = sc; offset = 0 }.padding(horizontal = 14.dp, vertical = 9.dp))
                    }
                }

                // The daily goal: − / + in 500s. The Home cards use it.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardFill).padding(16.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Daily goal", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.45f))
                        androidx.compose.material3.Text("%,d".format(goal), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        val elapsed = buckets.filter { !it.first.isAfter(today) }
                        if (!byMonth && elapsed.isNotEmpty()) androidx.compose.material3.Text(
                            com.vasilisneo.trackstar.ui.i18n.trf("Reached on %1\$d of %2\$d days", elapsed.count { it.second >= goal }, elapsed.size),
                            fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
                    }
                    StepsPeriodButton(androidx.compose.material.icons.Icons.Filled.Remove, "Lower goal", goal > StepGoal.MIN) {
                        goal = (goal - StepGoal.STEP).coerceIn(StepGoal.MIN, StepGoal.MAX)
                    }
                    StepsPeriodButton(androidx.compose.material.icons.Icons.Filled.Add, "Raise goal", goal < StepGoal.MAX) {
                        goal = (goal + StepGoal.STEP).coerceIn(StepGoal.MIN, StepGoal.MAX)
                    }
                }

                // ‹ Last week › — back through earlier periods, forward up to the current one.
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    StepsPeriodButton(androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous", true) { offset -= 1 }
                    Text(rangeTitle, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                        textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    StepsPeriodButton(androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next", offset < 0) { offset += 1 }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StepsStat("Total", total, Modifier.weight(1f))
                    StepsStat("Daily average", dailyAverage, Modifier.weight(1f))
                }

                // No access, or nothing counting steps: what to do, instead of an empty chart.
                if (!granted || (offset == 0 && total == 0)) {
                    StepsHealthHint(granted, Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(16.dp),
                        available = health.isAvailable)
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(16.dp)
                ) {
                    val hit = selected?.let { buckets.getOrNull(it) }
                    Text(if (hit != null) "${label(hit.first, true)} · ${"%,d".format(hit.second)}" else rangeTitle,
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = if (hit != null) 0.7f else 0.5f))
                    StepsBarChart(
                        values = buckets.map { it.second },
                        labels = buckets.mapIndexed { i, b ->
                            // A month: every 5th day, so 31 labels don't crowd.
                            if (scale == StepsScale.Month && (b.first.dayOfMonth - 1) % 5 != 0) "" else label(b.first, false)
                        },
                        average = if (byMonth) 0 else dailyAverage,
                        goal = if (byMonth) 0 else goal,
                        selected = selected,
                        accent = accent,
                        onSelect = { selected = if (selected == it) null else it },
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                    )
                }

                if (best != null) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardFill).padding(16.dp)) {
                        Text(if (byMonth) "Best month" else "Best day", fontSize = 14.sp, fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.6f))
                        Spacer(Modifier.weight(1f))
                        Text("${label(best.first, true)} · ${"%,d".format(best.second)}", fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun StepsPeriodButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape)
            .background(Color.White.copy(alpha = if (enabled) 0.08f else 0.03f))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Icon(icon, contentDescription = label, tint = Color.White.copy(alpha = if (enabled) 0.85f else 0.2f), modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun StepsStat(title: String, value: Int, modifier: Modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.clip(RoundedCornerShape(18.dp)).background(CardFill).padding(16.dp)) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.45f))
        Text("%,d".format(value), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
    }
}

/** Bars with a y axis (gridlines + k labels), labels under the bars, an optional dashed average
 *  line, and tap-to-select (the others dim). */
@Composable
private fun StepsBarChart(values: List<Int>, labels: List<String>, average: Int, selected: Int?, accent: Color,
                          onSelect: (Int) -> Unit, modifier: Modifier, goal: Int = 0) {
    val top = maxOf(values.maxOrNull() ?: 0, average, goal, 1)
    val axisMax = stepsAxisMax(top)
    val ticks = stepsTicks(top)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val labelPx = with(density) { 10.sp.toPx() }
    Canvas(modifier.pointerInput(values.size) {
        detectTapGestures { pos ->
            if (values.isEmpty()) return@detectTapGestures
            val axisW = 34.dp.toPx()
            val slot = (size.width - axisW) / values.size
            val i = ((pos.x) / slot).toInt()
            if (i in values.indices) onSelect(i)
        }
    }) {
        if (values.isEmpty()) return@Canvas
        val axisW = 34.dp.toPx()
        val bottomH = 18.dp.toPx()
        val plotW = size.width - axisW
        val plotH = size.height - bottomH
        fun y(v: Int) = plotH * (1f - v.toFloat() / axisMax)
        val paint = android.graphics.Paint().apply { isAntiAlias = true; textSize = labelPx }
        // Gridlines and the y labels on the right.
        (listOf(0) + ticks).forEach { t ->
            drawLine(Color.White.copy(alpha = 0.06f), Offset(0f, y(t)), Offset(plotW, y(t)), 1.dp.toPx())
            paint.color = android.graphics.Color.argb(90, 255, 255, 255)
            drawContext.canvas.nativeCanvas.drawText(kLabel(t), plotW + 6.dp.toPx(), y(t) + labelPx / 3, paint)
        }
        val slot = plotW / values.size
        val barW = (slot * 0.6f).coerceAtMost(28.dp.toPx())
        values.forEachIndexed { i, v ->
            val x = slot * i + (slot - barW) / 2
            val h = plotH - y(v)
            val on = selected == null || selected == i
            if (v > 0) drawRoundRect(accent.copy(alpha = if (on) 1f else 0.3f), topLeft = Offset(x, plotH - h),
                size = Size(barW, h), cornerRadius = CornerRadius(minOf(4.dp.toPx(), barW / 2)))
            val l = labels.getOrNull(i).orEmpty()
            if (l.isNotEmpty()) {
                paint.color = android.graphics.Color.argb(100, 255, 255, 255)
                paint.textAlign = android.graphics.Paint.Align.CENTER
                drawContext.canvas.nativeCanvas.drawText(l, x + barW / 2, size.height - 2.dp.toPx(), paint)
                paint.textAlign = android.graphics.Paint.Align.LEFT
            }
        }
        if (average > 0) drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, y(average)), Offset(plotW, y(average)), 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
        // The daily goal, green.
        if (goal > 0) drawLine(StepsGreen.copy(alpha = 0.6f), Offset(0f, y(goal)), Offset(plotW, y(goal)), 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 3.dp.toPx())))
    }
}

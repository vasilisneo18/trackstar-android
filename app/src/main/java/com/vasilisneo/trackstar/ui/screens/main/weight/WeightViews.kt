@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.vasilisneo.trackstar.ui.screens.main.weight

// Weight & BMI: the Home card (latest weight, change this month, BMI, a small trend line), the
// progress page (chart with goal, daily calories, BMI / body fat, history), the log-a-weigh-in
// sheet and the goal sheet (target, date, activity, muscular build, body fat). Ports iOS WeightViews.swift.

import android.app.DatePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text as RawText
import androidx.health.connect.client.PermissionController
import com.vasilisneo.trackstar.data.api.WeightEntry
import com.vasilisneo.trackstar.data.api.WeightGoal
import com.vasilisneo.trackstar.data.health.HealthConnectManager
import com.vasilisneo.trackstar.data.weight.ActivityLevel
import com.vasilisneo.trackstar.data.weight.BmiCategory
import com.vasilisneo.trackstar.data.weight.BodyFatCategory
import com.vasilisneo.trackstar.data.weight.CaloriePlan
import com.vasilisneo.trackstar.data.weight.WeightFormat
import com.vasilisneo.trackstar.data.weight.WeightMath
import com.vasilisneo.trackstar.data.weight.WeightState
import com.vasilisneo.trackstar.data.weight.WeightStore
import com.vasilisneo.trackstar.ui.components.TrackstarBottomSheet
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.screens.main.activity.AppSheet
import com.vasilisneo.trackstar.ui.screens.main.community.ConfirmAlert
import com.vasilisneo.trackstar.ui.screens.main.community.MenuItem
import com.vasilisneo.trackstar.ui.screens.main.community.TrackstarMenu
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

private val CardFill = Color.White.copy(alpha = 0.06f)
private val Green = Color(0xFF34C759)
private val Orange = Color(0xFFFF9F0A)
private val Cyan = Color(0xFF64D2FF)
private val Red = Color(0xFFFF453A)
private val Yellow = Color(0xFFFFD60A)

val BmiCategory.color: Color get() = when (this) {
    BmiCategory.Under -> Cyan; BmiCategory.Healthy -> Green; BmiCategory.Over -> Orange; BmiCategory.Obese -> Red
}
val BodyFatCategory.color: Color get() = when (this) {
    BodyFatCategory.Essential -> Cyan; BodyFatCategory.Athletic, BodyFatCategory.Fit -> Green
    BodyFatCategory.Average -> Yellow; BodyFatCategory.High -> Orange
}

private fun shortDay(date: String): String = runCatching {
    LocalDate.parse(date).format(DateTimeFormatter.ofPattern("d MMM"))
}.getOrDefault(date)

private fun longDate(d: LocalDate): String = d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

/** Made-up weigh-ins for the empty card's preview: a month drifting down 1.2 kg. */
object WeightExample {
    const val LATEST_KG = 72.4
    const val CHANGE_KG = -1.2
    const val TARGET_KG = 70.0
    val entries: List<WeightEntry> by lazy {
        val deltas = listOf(0.0, -0.1, 0.1, -0.3, -0.2, -0.5, -0.4, -0.7, -0.6, -0.9, -1.0, -1.2)
        deltas.mapIndexed { i, d ->
            WeightEntry(LocalDate.now().plusDays(((i - deltas.size + 1) * 3).toLong()).toString(), LATEST_KG - CHANGE_KG + d)
        }
    }
}

// MARK: - Home card

/** Tap to open the progress page; + logs a weigh-in. Half width shows the number, change and BMI only.
 *  [pastDay] (a past day picked on Home): that day's weigh-in, or that there wasn't one, and no logging. */
@Composable
fun WeightCard(onOpen: () -> Unit, onLog: () -> Unit, half: Boolean = false, sample: Boolean = false,
               onLongPress: (() -> Unit)? = null, modifier: Modifier = Modifier, preview: Boolean = false,
               pastDay: LocalDate? = null) {
    val state by WeightStore.state.collectAsState()
    LaunchedEffect(Unit) { if (!sample) WeightStore.refresh() }
    // In Add widget, with no weigh-ins: what the card is for and the card in use. On Home an empty
    // card just asks for a first weigh-in.
    val intro = preview && !sample && pastDay == null && state.entries.isEmpty()
    val entries = if (sample) WeightExample.entries else state.entries
    val change = if (sample) WeightExample.CHANGE_KG else state.change(30)
    val target = if (sample) WeightExample.TARGET_KG else state.targetWeightKg
    // The weigh-ins up to the past day shown, and the one on it.
    val pastEntries = pastDay?.let { d -> entries.filter { it.date <= d.toString() } }.orEmpty()
    val pastEntry = pastEntries.lastOrNull()?.takeIf { it.date == pastDay.toString() }
    Box(
        modifier.fillMaxWidth().height(164.dp).clip(RoundedCornerShape(20.dp)).background(CardFill)
            .combinedClickable(onClick = if (intro) onLog else onOpen, onLongClick = onLongPress)
    ) {
        Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.MonitorWeight, null, tint = TrackstarAccent, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("Weight", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                val latest = entries.lastOrNull()
                if (pastDay != null) {
                    // A past day: what was logged then, nothing to log.
                    if (pastEntry != null) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            RawText(WeightFormat.string(pastEntry.weightKg), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Spacer(Modifier.width(4.dp))
                            RawText(WeightFormat.unit, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.5f),
                                modifier = Modifier.padding(bottom = 5.dp))
                        }
                        RawText(shortDay(pastEntry.date), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.5f))
                    } else if (pastEntries.isNotEmpty()) {
                        // Nothing that day: the weigh-in before it, dimmed.
                        val before = pastEntries.last()
                        Row(verticalAlignment = Alignment.Bottom) {
                            RawText(WeightFormat.string(before.weightKg), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.45f))
                            Spacer(Modifier.width(4.dp))
                            RawText(WeightFormat.unit, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.3f),
                                modifier = Modifier.padding(bottom = 5.dp))
                        }
                        RawText(com.vasilisneo.trackstar.ui.i18n.trf("Last logged %s", shortDay(before.date)),
                            fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.5f))
                        Spacer(Modifier.weight(1f))
                        RawText(com.vasilisneo.trackstar.ui.i18n.trf("No weight logged on %s.", shortDay(pastDay.toString())),
                            fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
                    } else {
                        RawText(com.vasilisneo.trackstar.ui.i18n.trf("No weight logged on %s.", shortDay(pastDay.toString())),
                            fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.6f))
                    }
                } else if (intro) {
                    Text("See your progress, BMI and goal at a glance.", fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.65f))
                    Spacer(Modifier.weight(1f))
                    com.vasilisneo.trackstar.ui.components.IntroStartLabel()
                } else if (latest != null) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        RawText(WeightFormat.string(latest.weightKg), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Spacer(Modifier.width(4.dp))
                        RawText(WeightFormat.unit, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.5f),
                            modifier = Modifier.padding(bottom = 5.dp))
                    }
                    if (change != null) WeightChangeChip(change, target, latest.weightKg - change, if (half) null else tr("this month"))
                    else RawText(shortDay(latest.date), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.5f))
                    Spacer(Modifier.weight(1f))
                    if (sample) DotLine(Green, "BMI 23.1", tr("Healthy")) else BodyLine(state)
                } else {
                    Text("Log your weight to see your progress and BMI.", fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.6f))
                }
            }
            if (intro) {
                // The card itself in use, small and tilted, running off the edge like a promo.
                Box(Modifier.width(140.dp)) {
                    com.vasilisneo.trackstar.ui.components.PromoPreview(modifier = Modifier.offset(x = 30.dp, y = 6.dp)) {
                        WeightCard(onOpen = {}, onLog = {}, sample = true)
                    }
                }
            } else if (pastDay != null) {
                // Up to the day shown.
                val upTo = pastEntries.takeLast(30)
                if (upTo.size >= 2 && !half) WeightSparkline(upTo, Modifier.width(120.dp).fillMaxHeight().padding(top = 44.dp, bottom = 8.dp))
            } else if (pastDay == null && entries.size >= 2 && !half) {
                WeightSparkline(entries.takeLast(30), Modifier.width(120.dp).fillMaxHeight().padding(top = 44.dp, bottom = 8.dp))
            }
        }
        // Log weight, in the corner (empty, the whole card does it). Not on a past day.
        if (!intro && pastDay == null) Box(Modifier.align(Alignment.TopEnd).padding(12.dp).size(34.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onLog), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Add, tr("Log weight"), tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

/** "−1.2 kg this month", green when it's heading for the goal, orange when away from it. */
@Composable
fun WeightChangeChip(changeKg: Double, targetKg: Double?, startKg: Double, suffix: String? = null) {
    val good: Boolean? = if (abs(changeKg) < 0.05 || targetKg == null) null else (targetKg - startKg) * changeKg > 0
    val color = when (good) { true -> Green; false -> Orange; null -> Color.White.copy(alpha = 0.7f) }
    Row(Modifier.clip(CircleShape).background(color.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(when {
            changeKg < -0.05 -> Icons.AutoMirrored.Filled.CallReceived
            changeKg > 0.05 -> Icons.AutoMirrored.Filled.CallMade
            else -> Icons.AutoMirrored.Filled.TrendingFlat
        }, null, tint = color, modifier = Modifier.size(11.dp).graphicsLayer { if (changeKg < -0.05) rotationZ = -90f })
        Spacer(Modifier.width(4.dp))
        RawText("${WeightFormat.change(changeKg)} ${WeightFormat.unit}" + (suffix?.let { " $it" } ?: ""),
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)
    }
}

/** "BMI 24.3 · Healthy" — or, for a muscular build with body fat known, "Body fat 14% · Athletic". */
@Composable
fun BodyLine(s: WeightState) {
    val fat = s.bodyFatPercent
    val fatCategory = s.bodyFatCategory
    val bmi = s.currentBmi
    if (s.muscularBuild && fat != null && fatCategory != null) {
        DotLine(fatCategory.color, trf("Body fat %s%%", String.format("%.0f", fat)), tr(fatCategory.label))
    } else if (bmi != null) {
        val c = BmiCategory.of(bmi)
        val muscular = s.muscularBuild && (c == BmiCategory.Over || c == BmiCategory.Obese)
        DotLine(if (muscular) Cyan else c.color, "BMI " + String.format(java.util.Locale.US, "%.1f", bmi),
            tr(if (muscular) "Muscular build" else c.label))
    }
}

@Composable
private fun DotLine(color: Color, value: String, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        RawText(value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
        Spacer(Modifier.width(6.dp))
        RawText(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
    }
}

@Composable
fun WeightSparkline(entries: List<WeightEntry>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (entries.size < 2) return@Canvas
        val values = entries.map { it.weightKg }
        val lo = values.min() - 0.5; val hi = values.max() + 0.5
        val days = entries.map { LocalDate.parse(it.date).toEpochDay().toDouble() }
        val d0 = days.first(); val span = (days.last() - d0).coerceAtLeast(1.0)
        val pts = entries.indices.map { i ->
            Offset(((days[i] - d0) / span * size.width).toFloat(), ((1 - (values[i] - lo) / (hi - lo)) * size.height).toFloat())
        }
        val line = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
        val area = Path().apply { addPath(line); lineTo(pts.last().x, size.height); lineTo(pts[0].x, size.height); close() }
        drawPath(area, Brush.verticalGradient(listOf(TrackstarAccent.copy(alpha = 0.35f), Color.Transparent)))
        drawPath(line, TrackstarAccent, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

// MARK: - Progress page

private enum class Span(val label: String, val days: Int?) { Month("1M", 30), Quarter("3M", 91), Year("1Y", 365), All("All", null) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeightDetailSheet(onClose: () -> Unit) {
    val s by WeightStore.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var span by remember { mutableStateOf(Span.Quarter) }
    var logging by remember { mutableStateOf<LocalDate?>(null) }
    var editingGoal by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var importMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { WeightStore.refresh() }

    val health = remember { HealthConnectManager(context) }
    fun runImport() {
        importing = true
        scope.launch {
            val added = WeightStore.importFromHealth()
            importing = false
            importMessage = if (added > 0) trf("Added %s weigh-ins from Health Connect.", "$added") else tr("No new weigh-ins in Health Connect.")
        }
    }
    val askHealth = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        if (granted.containsAll(health.weightPermissions)) runImport()
        else importMessage = tr("Allow Trackstar to read your weight in Health Connect to import it.")
    }

    val shown = remember(s.entries, span) {
        val latest = s.latest
        val days = span.days
        if (latest == null || days == null) s.entries
        else { val start = LocalDate.parse(latest.date).minusDays(days.toLong()).toString(); s.entries.filter { it.date >= start } }
    }

    AppSheet(onDismissRequest = onClose) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                com.vasilisneo.trackstar.ui.components.GlassCircleIconButton(onClick = onClose, contentDescription = tr("Close"), icon = Icons.Filled.Close)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Weight", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
                val latest = s.latest
                if (latest == null) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Filled.MonitorWeight, null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.size(40.dp))
                        Text("No weigh-ins yet", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        Text("Log your weight once a week or so — the same time of day is best — and your progress shows here.",
                            fontSize = 14.sp, color = Color.White.copy(alpha = 0.55f), textAlign = TextAlign.Center)
                    }
                } else {
                    Summary(s, latest, shown.firstOrNull() ?: latest, onLog = { logging = LocalDate.now() }, onGoal = { editingGoal = true })
                    CalorieCard(s) { editingGoal = true }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Span.entries.forEach { sp ->
                            val on = span == sp
                            Box(Modifier.clip(CircleShape).background(if (on) TrackstarAccent else Color.White.copy(alpha = 0.08f))
                                .clickable { span = sp }.padding(horizontal = 14.dp, vertical = 9.dp)) {
                                Text(sp.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else Color.White.copy(alpha = 0.55f))
                            }
                        }
                    }
                    WeightChart(shown, s.targetWeightKg, Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(16.dp))
                    BmiCard(s) { editingGoal = true }
                    History(s.entries, onEdit = { logging = LocalDate.parse(it.date) }, onDelete = { WeightStore.delete(it) })
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(enabled = !importing) {
                    scope.launch {
                        when {
                            !health.isAvailable -> importMessage = tr("Health Connect isn't available on this phone.")
                            health.hasWeightPermission() -> runImport()
                            else -> askHealth.launch(health.weightPermissions)
                        }
                    }
                }.padding(vertical = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    if (importing) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    else Icon(Icons.Filled.Favorite, null, tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Import from Health Connect", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.75f))
                }
                Spacer(Modifier.height(110.dp))
            }
        }
        // Log weight, pinned to the bottom.
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp)) {
                Row(Modifier.fillMaxWidth().height(54.dp).clip(CircleShape).background(TrackstarAccent).clickable { logging = LocalDate.now() },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Log weight", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
    logging?.let { day -> LogWeightSheet(day) { logging = null } }
    if (editingGoal) WeightGoalSheet { editingGoal = false }
    importMessage?.let { m ->
        androidx.compose.material3.AlertDialog(onDismissRequest = { importMessage = null },
            confirmButton = { androidx.compose.material3.TextButton({ importMessage = null }) { Text("OK") } },
            text = { RawText(m) })
    }
}

/** Now, where it started (in the chosen span) and the goal. */
@Composable
private fun Summary(s: WeightState, latest: WeightEntry, start: WeightEntry, onLog: () -> Unit, onGoal: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onLog), verticalAlignment = Alignment.Bottom) {
                RawText(WeightFormat.string(latest.weightKg), fontSize = 44.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.width(6.dp))
                RawText(WeightFormat.unit, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.5f),
                    modifier = Modifier.padding(bottom = 8.dp))
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Filled.Edit, tr("Change current weight"), tint = Color.White.copy(alpha = 0.4f), modifier = Modifier.size(15.dp).padding(bottom = 2.dp).offset(y = (-10).dp))
            }
            Spacer(Modifier.weight(1f))
            if (start.date != latest.date) WeightChangeChip(latest.weightKg - start.weightKg, s.targetWeightKg, start.weightKg)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            Stat(tr("Start"), WeightFormat.string(start.weightKg), shortDay(start.date), Modifier.weight(1f))
            val target = s.targetWeightKg
            if (target != null) {
                val toGo = target - latest.weightKg
                Stat(tr("Goal"), WeightFormat.string(target),
                    if (abs(toGo) < 0.05) tr("Reached") else trf("%s to go", "${WeightFormat.string(abs(toGo))} ${WeightFormat.unit}"),
                    Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(onClick = onGoal), editable = true)
            } else {
                Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(CardFill).clickable(onClick = onGoal).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Goal", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.45f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.TrackChanges, null, tint = TrackstarAccent, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Set a goal", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TrackstarAccent)
                    }
                    Text("Target weight and date", fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
                }
            }
        }
    }
}

@Composable
private fun Stat(title: String, value: String, detail: String?, modifier: Modifier, editable: Boolean = false) {
    Column(modifier.fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(CardFill).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            RawText(title, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.45f), modifier = Modifier.weight(1f))
            if (editable) Icon(Icons.Filled.Edit, null, tint = Color.White.copy(alpha = 0.4f), modifier = Modifier.size(12.dp))
        }
        Row(verticalAlignment = Alignment.Bottom) {
            RawText(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.width(3.dp))
            RawText(WeightFormat.unit, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.45f), modifier = Modifier.padding(bottom = 4.dp))
        }
        detail?.let { RawText(it, fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f)) }
    }
}

/** How much to eat a day to reach the goal (by its date, or at a steady pace). */
@Composable
private fun CalorieCard(s: WeightState, onGoal: () -> Unit) {
    val plan = s.caloriePlan()
    if (plan != null) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).clickable(onClick = onGoal).padding(16.dp)) {
            CaloriePlanSummary(plan, chevron = true)
        }
    } else if (s.targetWeightKg != null && s.bodyFatPercent == null && s.heightCm == null) {
        Hint(Icons.Filled.LocalFireDepartment, "Add your height in your profile to see how many calories to eat.")
    }
}

@Composable
private fun Hint(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = TrackstarAccent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, fontSize = 14.sp, color = Color.White.copy(alpha = 0.65f))
    }
}

/** "Eat about 2,150 kcal a day", with maintenance, the weekly pace and when you'd get there. */
@Composable
fun CaloriePlanSummary(plan: CaloriePlan, chevron: Boolean = false) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.LocalFireDepartment, null, tint = Orange, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
            Text("Daily calories", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.weight(1f))
            if (chevron) Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(12.dp))
        }
        Row(verticalAlignment = Alignment.Bottom) {
            RawText(WeightFormat.kcal(plan.daily), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.width(5.dp))
            Text("kcal a day", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.5f), modifier = Modifier.padding(bottom = 6.dp))
        }
        if (plan.days == 0) {
            Text("You're at your goal — this keeps you there.", fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f))
        } else {
            val diff = plan.daily - plan.maintenance
            RawText(trf("Maintenance %s · %s a day · %s %s a week", WeightFormat.kcal(plan.maintenance),
                (if (diff < 0) "−" else "+") + WeightFormat.kcal(abs(diff)), WeightFormat.change(plan.kgPerWeek), WeightFormat.unit),
                fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f))
            if (plan.tooFast) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Filled.Warning, null, tint = Orange, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    RawText(plan.fastestDate?.let { trf("Your date is too soon to reach safely — at this pace you'd get there around %s.", longDate(it)) }
                        ?: tr("Your goal needs more activity rather than eating less — this is already as low as is safe."),
                        fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Orange)
                }
            } else {
                RawText(trf(if (plan.suggestedDate) "At a steady pace you'd get there around %s." else "Gets you to your goal by %s.", longDate(plan.targetDate)),
                    fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f))
            }
        }
        val parts = buildList {
            add(tr(if (plan.usedBodyFat) "Worked out from your lean mass." else "An estimate from your weight, height, age and activity."))
            if (plan.guessedProfile) add(tr("Add your age and sex in your profile for a closer number."))
            add(tr("If your weight stops moving for 2–3 weeks, adjust by about 100–200 kcal."))
        }
        RawText(parts.joinToString(" "), fontSize = 12.sp, color = Color.White.copy(alpha = 0.35f))
    }
}

/** The weigh-ins over the span: line + fill, the goal as a dashed line; drag to read a day. */
@Composable
private fun WeightChart(entries: List<WeightEntry>, targetKg: Double?, modifier: Modifier) {
    var selected by remember(entries) { mutableStateOf<Int?>(null) }
    val values = entries.map { WeightFormat.value(it.weightKg) }
    val all = values + listOfNotNull(targetKg?.let { WeightFormat.value(it) })
    val lo = floor((all.minOrNull() ?: 0.0) - 1); val hi = ceil((all.maxOrNull() ?: 0.0) + 1)
    val days = entries.map { LocalDate.parse(it.date).toEpochDay().toDouble() }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val hit = selected?.let { entries.getOrNull(it) }
        RawText(hit?.let { "${shortDay(it.date)} · ${WeightFormat.string(it.weightKg)} ${WeightFormat.unit}" }
            ?: if (entries.size == 1) tr("One weigh-in so far") else trf("%s weigh-ins", "${entries.size}"),
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = if (hit == null) 0.5f else 0.8f))
        Row(Modifier.fillMaxWidth().height(220.dp)) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                val x = { i: Int, w: Float ->
                    if (days.size < 2 || days.last() == days.first()) w / 2 else ((days[i] - days.first()) / (days.last() - days.first()) * w).toFloat()
                }
                fun nearest(px: Float, w: Float) = entries.indices.minByOrNull { abs(x(it, w) - px) }
                Canvas(Modifier.fillMaxSize()
                    .pointerInput(entries) {
                        detectTapGestures { selected = nearest(it.x, size.width.toFloat()) }
                    }
                    .pointerInput(entries) {
                        detectDragGestures(onDragEnd = { selected = null }, onDragCancel = { selected = null }) { change, _ ->
                            selected = nearest(change.position.x, size.width.toFloat())
                        }
                    }) {
                    val w = size.width; val h = size.height
                    val y = { v: Double -> ((1 - (v - lo) / (hi - lo)) * h).toFloat() }
                    // Grid
                    for (k in 0..3) {
                        val gy = h * k / 3f
                        drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, gy), Offset(w, gy), 1.dp.toPx())
                    }
                    targetKg?.let {
                        val gy = y(WeightFormat.value(it))
                        drawLine(Green.copy(alpha = 0.6f), Offset(0f, gy), Offset(w, gy), 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
                    }
                    if (entries.isEmpty()) return@Canvas
                    val pts = entries.indices.map { Offset(x(it, w), y(values[it])) }
                    if (pts.size > 1) {
                        val line = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
                        val area = Path().apply { addPath(line); lineTo(pts.last().x, h); lineTo(pts[0].x, h); close() }
                        drawPath(area, Brush.verticalGradient(listOf(TrackstarAccent.copy(alpha = 0.3f), Color.Transparent)))
                        drawPath(line, TrackstarAccent, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    pts.forEachIndexed { i, p ->
                        if (i == selected) drawCircle(Color.White, 5.dp.toPx(), p)
                        else if (entries.size <= 40) drawCircle(TrackstarAccent, 3.dp.toPx(), p)
                    }
                }
                if (targetKg != null) {
                    val frac = ((hi - WeightFormat.value(targetKg)) / (hi - lo)).toFloat()
                    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                        Text("Goal", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Green.copy(alpha = 0.8f),
                            modifier = Modifier.offset(y = maxHeight * frac - 14.dp))
                    }
                }
            }
            // Y axis on the right.
            Column(Modifier.fillMaxHeight().padding(start = 6.dp), verticalArrangement = Arrangement.SpaceBetween) {
                (0..3).forEach { k ->
                    RawText(String.format(java.util.Locale.US, "%.0f", hi - (hi - lo) * k / 3), fontSize = 10.sp, color = Color.White.copy(alpha = 0.45f))
                }
            }
        }
        if (entries.size >= 2) Row(Modifier.fillMaxWidth()) {
            RawText(shortDay(entries.first().date), fontSize = 10.sp, color = Color.White.copy(alpha = 0.45f), modifier = Modifier.weight(1f))
            RawText(shortDay(entries.last().date), fontSize = 10.sp, color = Color.White.copy(alpha = 0.45f), modifier = Modifier.padding(end = 26.dp))
        }
    }
}

/** BMI on a coloured scale (15–35), with the healthy range for my height, and body fat. */
@Composable
private fun BmiCard(s: WeightState, onGoal: () -> Unit) {
    val bmi = s.currentBmi
    if (bmi == null) { Hint(Icons.Filled.Straighten, "Add your height in your profile to see your BMI."); return }
    val c = BmiCategory.of(bmi)
    val muscular = s.muscularBuild && (c == BmiCategory.Over || c == BmiCategory.Obese)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            RawText("BMI", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(bottom = 4.dp))
            Spacer(Modifier.width(8.dp))
            RawText(String.format(java.util.Locale.US, "%.1f", bmi), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.weight(1f))
            Text(if (muscular) "Muscular build" else c.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (muscular) Cyan else c.color,
                modifier = Modifier.padding(bottom = 4.dp))
        }
        BmiScale(bmi)
        val range = WeightMath.healthyRangeKg(s.heightCm)
        if (s.muscularBuild) {
            Text("BMI reads high when you carry a lot of muscle, so it's only a rough guide for you — body fat tells you more.",
                fontSize = 13.sp, color = Color.White.copy(alpha = 0.55f))
        } else if (range != null) {
            RawText(trf("Healthy for your height: %s–%s %s", WeightFormat.string(range.start), WeightFormat.string(range.endInclusive), WeightFormat.unit),
                fontSize = 13.sp, color = Color.White.copy(alpha = 0.55f))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
        Row(Modifier.fillMaxWidth().clickable(onClick = onGoal), verticalAlignment = Alignment.CenterVertically) {
            val fat = s.bodyFatPercent; val fc = s.bodyFatCategory
            if (fat != null && fc != null) {
                Text("Body fat", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.6f))
                Spacer(Modifier.width(8.dp))
                RawText(String.format("%.0f%%", fat), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.weight(1f))
                Text(fc.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = fc.color)
            } else {
                Icon(Icons.Filled.FitnessCenter, null, tint = TrackstarAccent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (s.muscularBuild) "Add your body fat %" else "Muscular build? Tell us", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    color = TrackstarAccent, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(12.dp))
        }
        if (!s.muscularBuild) Text("BMI is a rough guide — it doesn't tell muscle from fat.", fontSize = 12.sp, color = Color.White.copy(alpha = 0.35f))
    }
}

/** Underweight · Healthy · Overweight · Obese as coloured bands, with a marker at my BMI. */
@Composable
private fun BmiScale(bmi: Double) {
    Canvas(Modifier.fillMaxWidth().height(16.dp)) {
        val lo = 15.0; val hi = 35.0
        val x = { v: Double -> ((v.coerceIn(lo, hi) - lo) / (hi - lo) * size.width).toFloat() }
        val bands = listOf(Triple(15.0, 18.5, BmiCategory.Under), Triple(18.5, 25.0, BmiCategory.Healthy),
            Triple(25.0, 30.0, BmiCategory.Over), Triple(30.0, 35.0, BmiCategory.Obese))
        val cy = size.height / 2; val bh = 8.dp.toPx()
        bands.forEach { (a, b, c) ->
            drawRoundRect(c.color.copy(alpha = 0.75f), Offset(x(a) + 1, cy - bh / 2),
                androidx.compose.ui.geometry.Size((x(b) - x(a) - 2).coerceAtLeast(0f), bh), androidx.compose.ui.geometry.CornerRadius(bh / 2))
        }
        drawCircle(Color.Black.copy(alpha = 0.35f), 8.dp.toPx(), Offset(x(bmi), cy + 1.dp.toPx()))
        drawCircle(Color.White, 8.dp.toPx(), Offset(x(bmi), cy))
    }
}

/** Newest first; tap to change, long-press to change or delete. */
@Composable
private fun History(entries: List<WeightEntry>, onEdit: (WeightEntry) -> Unit, onDelete: (WeightEntry) -> Unit) {
    val list = entries.reversed()
    var menuFor by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<WeightEntry?>(null) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("History", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(bottom = 8.dp))
        val shown = list.take(60)
        shown.forEachIndexed { i, e ->
            val previous = list.getOrNull(i + 1)
            Box {
                Row(Modifier.fillMaxWidth().combinedClickable(onClick = { onEdit(e) }, onLongClick = { menuFor = e.date }).padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    RawText(shortDay(e.date), fontSize = 15.sp, color = Color.White.copy(alpha = 0.8f), modifier = Modifier.weight(1f))
                    previous?.let {
                        RawText(WeightFormat.change(e.weightKg - it.weightKg), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.4f))
                    }
                    RawText("${WeightFormat.string(e.weightKg)} ${WeightFormat.unit}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        color = Color.White, textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 78.dp))
                }
                TrackstarMenu(expanded = menuFor == e.date, onDismissRequest = { menuFor = null }) {
                    MenuItem("Change", Icons.Filled.Edit) { menuFor = null; onEdit(e) }
                    MenuItem("Delete", Icons.Filled.Delete, destructive = true) { menuFor = null; confirm = e }
                }
            }
            if (i < shown.size - 1) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
        }
    }
    confirm?.let { e ->
        ConfirmAlert(title = tr("Delete this weigh-in?"), message = "${shortDay(e.date)} · ${WeightFormat.string(e.weightKg)} ${WeightFormat.unit}",
            confirm = tr("Delete"), onConfirm = { onDelete(e); confirm = null }, onDismiss = { confirm = null })
    }
}

// MARK: - Log a weigh-in

private fun parseNumber(text: String): Double? = text.trim().replace(",", ".").toDoubleOrNull()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogWeightSheet(initialDay: LocalDate = LocalDate.now(), onDismiss: () -> Unit) {
    val s by WeightStore.state.collectAsState()
    val context = LocalContext.current
    var day by remember { mutableStateOf(initialDay) }
    val existing = s.entries.firstOrNull { it.date == day.toString() }
    var text by remember { mutableStateOf((existing ?: s.latest)?.let { WeightFormat.string(it.weightKg) } ?: "") }
    LaunchedEffect(day) { existing?.let { text = WeightFormat.string(it.weightKg) } }
    val valueKg = parseNumber(text)?.let { WeightFormat.kg(it) }?.takeIf { it in 20.0..400.0 }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    TrackstarBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF12121C)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(22.dp)) {
            Text(if (existing == null) "Log weight" else "Change weight", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Row(verticalAlignment = Alignment.Bottom) {
                BasicTextField(text, { text = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6) },
                    textStyle = TextStyle(color = Color.White, fontSize = 52.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true,
                    cursorBrush = SolidColor(TrackstarAccent),
                    modifier = Modifier.width(170.dp).focusRequester(focus),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.Center) {
                            if (text.isEmpty()) RawText("0.0", fontSize = 52.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.25f))
                            inner()
                        }
                    })
                RawText(WeightFormat.unit, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.5f), modifier = Modifier.padding(bottom = 12.dp))
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.07f))
                .clickable {
                    DatePickerDialog(context, { _, y, m, d -> day = LocalDate.of(y, m + 1, d) }, day.year, day.monthValue - 1, day.dayOfMonth)
                        .apply { datePicker.maxDate = System.currentTimeMillis() }.show()
                }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Day", fontSize = 15.sp, color = Color.White, modifier = Modifier.weight(1f))
                RawText(longDate(day), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TrackstarAccent)
            }
            existing?.let {
                RawText(trf("Replaces %s %s logged that day.", WeightFormat.string(it.weightKg), WeightFormat.unit), fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
            }
            Box(Modifier.fillMaxWidth().height(54.dp).clip(CircleShape).background(if (valueKg == null) Color.White.copy(alpha = 0.12f) else TrackstarAccent)
                .clickable(enabled = valueKg != null) { valueKg?.let { WeightStore.log(it, day) }; onDismiss() }, contentAlignment = Alignment.Center) {
                Text("Save", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

// MARK: - Goal

/** Target weight and when to reach it, how active I am, and my build — with the daily calories
 *  updating as I change things. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeightGoalSheet(onDismiss: () -> Unit) {
    val s by WeightStore.state.collectAsState()
    val context = LocalContext.current
    var targetText by remember { mutableStateOf(s.targetWeightKg?.let { WeightFormat.string(it) } ?: "") }
    val savedDate = s.targetDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.takeIf { it.isAfter(LocalDate.now()) }
    var hasDate by remember { mutableStateOf(savedDate != null) }
    var date by remember { mutableStateOf(savedDate ?: LocalDate.now().plusMonths(3)) }
    var activity by remember { mutableStateOf(ActivityLevel.of(s.activityLevel)) }
    var muscular by remember { mutableStateOf(s.muscularBuild) }
    var bodyFatText by remember { mutableStateOf(s.bodyFatPercent?.let { String.format(java.util.Locale.US, "%.0f", it) } ?: "") }

    val targetKg = parseNumber(targetText)?.let { WeightFormat.kg(it) }?.takeIf { it in 20.0..400.0 }
    val bodyFat = parseNumber(bodyFatText)?.takeIf { it in 3.0..70.0 }
    val targetInvalid = targetText.isNotEmpty() && targetKg == null
    val bodyFatInvalid = bodyFatText.isNotEmpty() && bodyFat == null
    val draft = WeightGoal(targetKg, if (targetKg != null && hasDate) date.toString() else null, activity.key, bodyFat, muscular)

    TrackstarBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF12121C), dragHandle = null) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.94f).imePadding()) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    com.vasilisneo.trackstar.ui.components.GlassCircleIconButton(onClick = onDismiss, contentDescription = tr("Close"), icon = Icons.Filled.Close)
                    Text("Weight goal", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    Spacer(Modifier.size(44.dp))
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                    Section("Target weight") {
                        Row(verticalAlignment = Alignment.Bottom) {
                            BasicTextField(targetText, { targetText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6) },
                                textStyle = TextStyle(color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true,
                                cursorBrush = SolidColor(TrackstarAccent), modifier = Modifier.width(130.dp),
                                decorationBox = { inner ->
                                    Box {
                                        if (targetText.isEmpty()) RawText(s.latest?.let { WeightFormat.string(it.weightKg) } ?: "0.0",
                                            fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.25f))
                                        inner()
                                    }
                                })
                            RawText(WeightFormat.unit, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.5f), modifier = Modifier.padding(bottom = 6.dp))
                            Spacer(Modifier.weight(1f))
                            if (targetText.isNotEmpty()) Text("Remove", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.6f),
                                modifier = Modifier.clickable { targetText = ""; hasDate = false }.padding(bottom = 6.dp))
                        }
                        val latest = s.latest
                        if (targetInvalid) {
                            RawText(trf("Enter a weight between %s and %s %s.", WeightFormat.string(20.0), WeightFormat.string(400.0), WeightFormat.unit),
                                fontSize = 13.sp, color = Orange)
                        } else if (targetKg != null && latest != null) {
                            val diff = targetKg - latest.weightKg
                            RawText(if (abs(diff) < 0.05) tr("That's your weight now.")
                                else trf(if (diff < 0) "%s %s to lose" else "%s %s to gain", WeightFormat.string(abs(diff)), WeightFormat.unit),
                                fontSize = 13.sp, color = Color.White.copy(alpha = 0.55f))
                        }
                    }
                    if (targetKg != null) Section("Reach it by") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Set a date", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color.White, modifier = Modifier.weight(1f))
                            Switch(hasDate, { hasDate = it }, colors = SwitchDefaults.colors(checkedTrackColor = TrackstarAccent))
                        }
                        if (hasDate) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(1, 3, 6, 12).forEach { months ->
                                    val d = LocalDate.now().plusMonths(months.toLong())
                                    val on = d == date
                                    Box(Modifier.clip(CircleShape).background(if (on) TrackstarAccent else Color.White.copy(alpha = 0.08f))
                                        .clickable { date = d }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                        RawText(if (months == 12) tr("1 year") else trf("%s mo", "$months"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                            color = if (on) Color.White else Color.White.copy(alpha = 0.6f))
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth().clickable {
                                DatePickerDialog(context, { _, y, m, d -> date = LocalDate.of(y, m + 1, d) }, date.year, date.monthValue - 1, date.dayOfMonth).apply {
                                    datePicker.minDate = System.currentTimeMillis() + 24L * 3600 * 1000
                                    datePicker.maxDate = System.currentTimeMillis() + 5L * 365 * 24 * 3600 * 1000
                                }.show()
                            }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Date", fontSize = 15.sp, color = Color.White, modifier = Modifier.weight(1f))
                                RawText(longDate(date), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TrackstarAccent)
                            }
                            val weeks = maxOf(1, ChronoUnit.DAYS.between(LocalDate.now(), date).toInt() / 7)
                            RawText(trf("About %s weeks from now", "$weeks"), fontSize = 13.sp, color = Color.White.copy(alpha = 0.55f))
                        } else {
                            Text("Without a date we'll pace it steadily — about 0.5 kg a week to lose, 0.25 kg to gain.",
                                fontSize = 13.sp, color = Color.White.copy(alpha = 0.55f))
                        }
                    }
                    Section("How active are you?") {
                        ActivityLevel.entries.forEachIndexed { i, level ->
                            Row(Modifier.fillMaxWidth().clickable { activity = level }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(level.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                    Text(level.detail, fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
                                }
                                Icon(if (activity == level) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null,
                                    tint = if (activity == level) TrackstarAccent else Color.White.copy(alpha = 0.25f), modifier = Modifier.size(22.dp))
                            }
                            if (i < ActivityLevel.entries.size - 1) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                        }
                    }
                    Section("Your build") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Muscular build", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                Text("You lift or carry more muscle than most. BMI can call you overweight when you're not.",
                                    fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
                            }
                            Spacer(Modifier.width(10.dp))
                            Switch(muscular, { muscular = it }, colors = SwitchDefaults.colors(checkedTrackColor = TrackstarAccent))
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Body fat", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                Text("Optional — from a smart scale, a DEXA scan or calipers.", fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
                            }
                            BasicTextField(bodyFatText, { bodyFatText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(4) },
                                textStyle = TextStyle(color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true,
                                cursorBrush = SolidColor(TrackstarAccent), modifier = Modifier.width(64.dp),
                                decorationBox = { inner ->
                                    Box(contentAlignment = Alignment.CenterEnd) {
                                        if (bodyFatText.isEmpty()) RawText("—", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.25f))
                                        inner()
                                    }
                                })
                            RawText("%", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.5f), modifier = Modifier.padding(start = 4.dp))
                        }
                        if (bodyFatInvalid) {
                            Text("Enter a body fat between 3 and 70%.", fontSize = 13.sp, color = Orange)
                        } else if (bodyFat != null) {
                            val c = BodyFatCategory.of(bodyFat, s.profile.isFemale)
                            RawText(trf("%s — calories are worked out from your lean mass, which suits a muscular build.", tr(c.label)),
                                fontSize = 13.sp, color = c.color)
                        }
                    }
                    s.caloriePlan(draft)?.let { plan ->
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(16.dp)) { CaloriePlanSummary(plan) }
                    }
                    Spacer(Modifier.height(110.dp))
                }
            }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp)) {
                val ok = !targetInvalid && !bodyFatInvalid
                Box(Modifier.fillMaxWidth().height(54.dp).clip(CircleShape).background(if (ok) TrackstarAccent else Color.White.copy(alpha = 0.12f))
                    .clickable(enabled = ok) { WeightStore.setGoal(draft); onDismiss() }, contentAlignment = Alignment.Center) {
                    Text("Save", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        RawText(tr(title).uppercase(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.5f))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

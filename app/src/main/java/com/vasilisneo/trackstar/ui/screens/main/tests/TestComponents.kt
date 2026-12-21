package com.vasilisneo.trackstar.ui.screens.main.tests

// Pieces the coach's and the athlete's test screens share: the result entry sheet, the progress
// chart across rounds, a result row and small controls. iOS: TestComponents.swift.

import android.app.DatePickerDialog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.vasilisneo.trackstar.R
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text as RawText
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.tests.CoachTestView
import com.vasilisneo.trackstar.data.tests.TestHistoryPoint
import com.vasilisneo.trackstar.data.tests.TestMath
import com.vasilisneo.trackstar.data.tests.TestMeasure
import com.vasilisneo.trackstar.data.tests.TestResultRequest
import com.vasilisneo.trackstar.data.tests.TestResultView
import com.vasilisneo.trackstar.data.tests.TestUnits
import com.vasilisneo.trackstar.data.tests.measureKind
import com.vasilisneo.trackstar.ui.components.GlassCircleIconButton
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.screens.main.activity.AppSheet
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.util.rememberBooleanPref
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Light gold, the medal colour the tests are drawn in. */
internal val TestGold = Color(0xFFF5D485)
internal val TestOrange = Color(0xFFFF9F0A)
internal val TestGreen = Color(0xFF34C759)
internal val CardFill = Color.White.copy(alpha = 0.06f)

/** Keeps the tests' kg / lb in step with Settings' units. */
@Composable
internal fun SyncTestUnits() {
    TestUnits.metric = rememberBooleanPref("useMetricUnits", true).value
}

@Composable
internal fun TestSectionTitle(title: String, modifier: Modifier = Modifier) {
    RawText(tr(title).uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
        color = Color.White.copy(alpha = 0.45f), modifier = modifier.padding(horizontal = 4.dp))
}

/** iOS's segmented picker: equal pills in a track, the chosen one filled. */
@Composable
internal fun <T> Segmented(options: List<Pair<T, String>>, selected: T, enabled: Boolean = true, onSelect: (T) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.1f)).padding(2.dp),
    ) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(8.dp))
                    .background(if (on) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                    .clickable(enabled = enabled) { onSelect(value) },
            ) {
                Text(label, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                    color = Color.White.copy(alpha = if (enabled) 1f else 0.5f), maxLines = 1)
            }
        }
    }
}

/** A white full-width call to action, solid even when disabled (content scrolls under it). */
@Composable
internal fun TestPrimaryButton(title: String, enabled: Boolean, busy: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp))
            .background(if (enabled || busy) Color.White else Color(0xFF383838))
            .clickable(enabled = enabled && !busy, onClick = onClick),
    ) {
        if (busy) CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        else Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
            color = if (enabled) Color.Black else Color.White.copy(alpha = 0.45f))
    }
}

internal fun shortDate(iso: String): String =
    runCatching { LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("d MMM", com.vasilisneo.trackstar.ui.i18n.I18n.locale)) }
        .getOrDefault(iso)

// MARK: - Log result

/**
 * Enter a result in the test's measure: weight (or a calculated 1RM from a few reps), reps, a time
 * as h:m:s, or a distance in km. [onSave] returns an error message to show, or null when done.
 */
@Composable
fun LogTestResultSheet(
    test: CoachTestView,
    athleteName: String? = null,
    existing: TestResultView? = null,
    onClose: () -> Unit,
    onSave: suspend (TestResultRequest) -> String?,
) {
    SyncTestUnits()
    val metric = TestUnits.metric
    val measure = test.measureKind
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var calculated by remember { mutableStateOf(existing?.liftedKg != null && existing.reps != null) }
    fun shownKg(kg: Double) = TestMeasure.trim(if (metric) kg else kg * TestMeasure.KG_TO_LB)
    var weight by remember {
        mutableStateOf(existing?.let { if (it.liftedKg != null && it.reps != null) shownKg(it.liftedKg) else if (measure == TestMeasure.WEIGHT) shownKg(it.value) else "" } ?: "")
    }
    var reps by remember { mutableStateOf(existing?.let { it.reps?.toString() ?: if (measure == TestMeasure.REPS) it.value.toInt().toString() else "" } ?: "") }
    val secs = if (measure == TestMeasure.TIME) existing?.value?.toInt() else null
    var hours by remember { mutableStateOf(secs?.takeIf { it >= 3600 }?.let { (it / 3600).toString() } ?: "") }
    var minutes by remember { mutableStateOf(secs?.let { (it % 3600 / 60).toString() } ?: "") }
    var seconds by remember { mutableStateOf(secs?.let { (it % 60).toString() } ?: "") }
    var km by remember { mutableStateOf(if (measure == TestMeasure.DISTANCE && existing != null) TestMeasure.trim(existing.value / 1000) else "") }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var date by remember { mutableStateOf(existing?.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun num(s: String) = s.replace(",", ".").trim().toDoubleOrNull()
    val liftedKg = num(weight)?.takeIf { it > 0 }?.let { if (metric) it else it / TestMeasure.KG_TO_LB }
    val request: TestResultRequest? = run {
        val base = TestResultRequest(note = note.trim().ifEmpty { null }, date = date.toString())
        when (measure) {
            TestMeasure.WEIGHT -> when {
                liftedKg == null -> null
                calculated -> reps.toIntOrNull()?.takeIf { it in 2..12 }?.let { base.copy(liftedKg = liftedKg, reps = it) }
                else -> base.copy(value = liftedKg)
            }
            TestMeasure.REPS -> reps.toIntOrNull()?.takeIf { it > 0 }?.let { base.copy(value = it.toDouble()) }
            TestMeasure.TIME -> ((hours.toIntOrNull() ?: 0) * 3600 + (minutes.toIntOrNull() ?: 0) * 60 + (seconds.toIntOrNull() ?: 0))
                .takeIf { it > 0 }?.let { base.copy(value = it.toDouble()) }
            TestMeasure.DISTANCE -> num(km)?.takeIf { it > 0 }?.let { base.copy(value = it * 1000) }
        }
    }
    val unit = if (metric) "kg" else "lb"

    AppSheet(onDismissRequest = onClose) {
        Column(Modifier.fillMaxSize().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp)) {
                GlassCircleIconButton(onClick = onClose, icon = Icons.Filled.Close, contentDescription = "Close")
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RawText(test.name, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    if (athleteName != null) Text(trf("Result for %s", athleteName), fontSize = 15.sp, color = Color.White.copy(alpha = 0.55f))
                    test.notes?.takeIf { it.isNotBlank() }?.let { RawText(it, fontSize = 14.sp, color = Color.White.copy(alpha = 0.55f)) }
                }
                if (measure == TestMeasure.WEIGHT && test.allowEstimate) {
                    Segmented(listOf(false to tr("1 rep"), true to tr("Calculated from reps")), calculated) { calculated = it }
                }
                when (measure) {
                    TestMeasure.WEIGHT -> if (calculated) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            NumberField("Weight", weight, unit, decimal = true, Modifier.weight(1f)) { weight = it }
                            NumberField("Reps", reps, null, decimal = false, Modifier.weight(1f)) { reps = it }
                        }
                        val n = reps.toIntOrNull()
                        if (liftedKg != null && n != null && n in 2..12) {
                            RawText(trf("Calculated 1RM: %s", TestMeasure.WEIGHT.format(TestMath.estimateOneRepMax(liftedKg, n))),
                                fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        } else {
                            Text("Lift 2 to 12 reps and we work out the 1RM.", fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
                        }
                    } else {
                        NumberField("Weight", weight, unit, decimal = true) { weight = it }
                    }
                    TestMeasure.REPS -> NumberField("Reps", reps, null, decimal = false) { reps = it }
                    TestMeasure.TIME -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NumberField("Hours", hours, "h", decimal = false, Modifier.weight(1f)) { hours = it }
                        NumberField("Minutes", minutes, "min", decimal = false, Modifier.weight(1f)) { minutes = it }
                        NumberField("Seconds", seconds, "s", decimal = false, Modifier.weight(1f)) { seconds = it }
                    }
                    TestMeasure.DISTANCE -> NumberField("Distance", km, "km", decimal = true) { km = it }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TestSectionTitle("Note")
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.08f)).padding(14.dp)) {
                        BasicTextField(note, { note = it.take(300) }, textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                            cursorBrush = SolidColor(Color.White), modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (note.isEmpty()) Text("Optional", fontSize = 16.sp, color = Color.White.copy(alpha = 0.4f))
                                inner()
                            })
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable {
                        DatePickerDialog(context, { _, y, m, d -> date = LocalDate.of(y, m + 1, d) }, date.year, date.monthValue - 1, date.dayOfMonth)
                            .apply { datePicker.maxDate = System.currentTimeMillis() }.show()
                    }.padding(vertical = 6.dp),
                ) {
                    Text("Done on", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color.White, modifier = Modifier.weight(1f))
                    RawText(shortDate(date.toString()), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TrackstarAccent)
                }
                error?.let { Text(it, fontSize = 13.sp, color = Color(0xFFFF6961)) }
                Spacer(Modifier.height(8.dp))
            }
            TestPrimaryButton(
                tr("Save result"), enabled = request != null, busy = saving,
                onClick = {
                    val r = request ?: return@TestPrimaryButton
                    saving = true; error = null
                    scope.launch {
                        val message = onSave(r)
                        saving = false
                        if (message == null) onClose() else error = message
                    }
                },
                modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp),
            )
        }
    }
}

@Composable
private fun NumberField(title: String, value: String, suffix: String?, decimal: Boolean, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier) {
        TestSectionTitle(title)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.08f)).padding(horizontal = 14.dp),
        ) {
            BasicTextField(
                value, { v -> onChange(v.filter { it.isDigit() || (decimal && (it == '.' || it == ',')) }.take(7)) },
                textStyle = TextStyle(color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold),
                keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
                singleLine = true, cursorBrush = SolidColor(Color.White), modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (value.isEmpty()) RawText("0", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.25f))
                    inner()
                },
            )
            suffix?.let { RawText(it, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.5f)) }
        }
    }
}

/** Shows an API failure as the message the sheet displays. */
internal fun <T> ApiResult<T>.errorMessage(): String? = (this as? ApiResult.Error)?.message

// MARK: - Progress across rounds

/** One athlete's results round by round; the best sits at the top whichever way is better. */
@Composable
fun TestProgressChart(points: List<TestHistoryPoint>, measure: TestMeasure, higherIsBetter: Boolean, accent: Color, modifier: Modifier = Modifier) {
    val sorted = points.sortedBy { it.round }
    if (sorted.size < 2) return
    val lo = sorted.minOf { it.value }
    val hi = sorted.maxOf { it.value }
    val pad = maxOf((hi - lo) * 0.25, hi * 0.05, 1.0)
    val top = hi + pad
    val bottom = lo - pad
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(110.dp)) {
            Canvas(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 18.dp)) {
                fun at(i: Int, v: Double): Offset {
                    val x = if (sorted.size == 1) size.width / 2 else size.width * i / (sorted.size - 1)
                    var f = ((v - bottom) / (top - bottom)).toFloat()
                    if (!higherIsBetter) f = 1 - f
                    return Offset(x, size.height * (1 - f))
                }
                val path = Path()
                sorted.forEachIndexed { i, p -> at(i, p.value).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
                drawPath(path, accent, style = Stroke(2.dp.toPx()))
                sorted.forEachIndexed { i, p -> drawCircle(accent, 4.dp.toPx(), at(i, p.value)) }
            }
            // Values over the points.
            Row(Modifier.fillMaxWidth()) {
                sorted.forEach { p ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                        RawText(measure.format(p.value), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.7f))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            sorted.forEach { p ->
                RawText("R${p.round}", fontSize = 10.sp, color = Color.White.copy(alpha = 0.45f),
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
    }
}

// MARK: - A result

/** Rank, name, result, and the change since the athlete's last round. */
@Composable
fun TestResultRow(result: TestResultView, test: CoachTestView, rank: Int? = null, highlight: Boolean = false, modifier: Modifier = Modifier) {
    val measure = test.measureKind
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (highlight) TrackstarAccent.copy(alpha = 0.15f) else Color.Transparent)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        if (rank != null) TestPlaceBadge(rank)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RawText(result.athleteName ?: tr("You"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (result.personalBest) PbBadge()
            }
            val parts = buildList {
                if (result.liftedKg != null && result.reps != null) add("${TestMeasure.WEIGHT.format(result.liftedKg)} × ${result.reps}")
                if (result.date.isNotEmpty()) add(shortDate(result.date))
                result.note?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
            RawText(parts.joinToString(" · "), fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            RawText(measure.format(result.value), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
            result.previousValue?.let { measure.change(it, result.value, test.higherIsBetter) }?.let { (text, better) ->
                RawText(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (better) TestGreen else TestOrange)
            }
        }
    }
}

// MARK: - Places

internal object TestMedal {
    val gold = Color(0xFFFACC4D)
    val silver = Color(0xFFCCD4E0)
    val bronze = Color(0xFFD68C54)

    /** The medal for 1st, 2nd and 3rd; null further down. */
    fun color(rank: Int): Color? = when (rank) { 1 -> gold; 2 -> silver; 3 -> bronze; else -> null }
}

/** Our own medal for the podium: the Trackstar ring and star in gold, silver or bronze. */
@Composable
internal fun TrackstarMedal(rank: Int, size: Dp = 40.dp) {
    val (ring, star) = when (rank) {
        1 -> R.drawable.splash_ring_gold to R.drawable.splash_star_gold
        2 -> R.drawable.splash_ring_silver to R.drawable.splash_star_silver
        else -> R.drawable.splash_ring_bronze to R.drawable.splash_star_bronze
    }
    Box(Modifier.size(size)) {
        Image(painterResource(ring), null, modifier = Modifier.fillMaxSize())
        Image(painterResource(star), null, modifier = Modifier.fillMaxSize())
    }
}

/** A place on a leaderboard: a gold, silver or bronze medal for the top three, a plain number below. */
@Composable
internal fun TestPlaceBadge(rank: Int, size: Dp = 26.dp) {
    val medal = TestMedal.color(rank)
    val fontSize = (size.value * 0.52f).sp
    if (medal != null) {
        Box(contentAlignment = Alignment.Center,
            modifier = Modifier.size(size).clip(CircleShape)
                .background(Brush.linearGradient(listOf(lerp(medal, Color.White, 0.35f), medal)))
                .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)) {
            RawText("$rank", fontSize = fontSize, fontWeight = FontWeight.ExtraBold, color = Color.Black.copy(alpha = 0.75f))
        }
    } else {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size).clip(CircleShape).background(Color.White.copy(alpha = 0.1f))) {
            RawText("$rank", fontSize = fontSize, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.7f))
        }
    }
}

@Composable
internal fun PbBadge() {
    RawText("PB", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color.Black,
        modifier = Modifier.clip(CircleShape).background(TestGold).padding(horizontal = 5.dp, vertical = 1.dp))
}

/** "Round 2 · Due Fri 12 Dec" or the measure. */
internal fun joinLabels(vararg parts: String?, fallback: String): String =
    parts.filterNotNull().joinToString(" · ").ifEmpty { fallback }

@Composable
internal fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.TopCenter) {
        CircularProgressIndicator(color = TrackstarAccent, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
    }
}

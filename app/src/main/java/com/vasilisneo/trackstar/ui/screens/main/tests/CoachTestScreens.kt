package com.vasilisneo.trackstar.ui.screens.main.tests

// The coach's side of tests: the coach tab widget, every test, setting one up, and a test's
// results (ranked, who still owes one, each athlete's rounds). iOS: CoachTestViews.swift.

import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text as RawText
import com.vasilisneo.trackstar.data.api.ProfileResponse
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.tests.CoachTestRequest
import com.vasilisneo.trackstar.data.tests.CoachTestView
import com.vasilisneo.trackstar.data.tests.TestMeasure
import com.vasilisneo.trackstar.data.tests.TestBoard
import com.vasilisneo.trackstar.data.tests.TestPerson
import com.vasilisneo.trackstar.data.tests.TestPreset
import com.vasilisneo.trackstar.data.tests.TestRanking
import com.vasilisneo.trackstar.data.tests.TestStore
import com.vasilisneo.trackstar.data.tests.due
import com.vasilisneo.trackstar.data.tests.dueLabel
import com.vasilisneo.trackstar.data.tests.isComplete
import com.vasilisneo.trackstar.data.tests.isOverdue
import com.vasilisneo.trackstar.data.tests.measureKind
import com.vasilisneo.trackstar.data.tests.roundLabel
import com.vasilisneo.trackstar.ui.components.GlassCircleIconButton
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.screens.main.activity.AppSheet
import com.vasilisneo.trackstar.ui.screens.main.activity.FullScreenDialog
import com.vasilisneo.trackstar.ui.screens.main.activity.LocalBarInsets
import com.vasilisneo.trackstar.ui.screens.main.coach.fullName
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.theme.trackstarBackground
import kotlinx.coroutines.launch
import java.time.LocalDate

internal val TestMeasure.icon: ImageVector
    get() = when (this) {
        TestMeasure.WEIGHT -> Icons.Filled.FitnessCenter
        TestMeasure.REPS -> Icons.Filled.Tag
        TestMeasure.TIME -> Icons.Filled.Timer
        TestMeasure.DISTANCE -> Icons.Filled.Straighten
    }

// MARK: - Widget

/**
 * The coach tab's Tests widget: a light gold panel framed in the card (like the Activity and
 * Cardio tiles) with a big faded medal, the open tests one per page — swipe between them — each
 * with how many athletes have done it.
 */
@Composable
fun TestsWidget(onOpen: (testId: String) -> Unit, onNew: () -> Unit, onShowAll: () -> Unit, onLeaderboards: () -> Unit, modifier: Modifier = Modifier) {
    val all by TestStore.coachTests.collectAsState()
    val challenges by TestStore.coachChallenges.collectAsState()
    // The open tests (a challenge shows its leaders), then the last few finished challenges.
    val boards = challenges.associateBy { it.id }
    val active: List<WidgetPage> = all.filterNot { it.isComplete }.map { WidgetPage(it, boards[it.id]) } +
        TestStore.finishedChallenges(challenges, all).take(3).map { WidgetPage(null, it) }
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(10.dp)) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))) {
            // Light gold fading into graphite, with a large faded medal in the corner.
            Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(TestGold.copy(alpha = 0.42f), Color(0xFF29241A)))))
            Icon(Icons.Filled.MilitaryTech, null, tint = TestGold.copy(alpha = 0.14f),
                modifier = Modifier.align(Alignment.BottomEnd).offset(x = 18.dp, y = 22.dp).size(118.dp).rotate(-12f))
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(26.dp)) {
                    Icon(Icons.Filled.MilitaryTech, null, tint = TestGold.copy(alpha = 0.9f), modifier = Modifier.size(13.dp))
                    RawText(tr("Tests").uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = TestGold.copy(alpha = 0.9f))
                    if (all.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable(onClick = onShowAll)) {
                            Text("See all", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.6f))
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(14.dp))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (all.isNotEmpty()) {
                        Box(Modifier.size(26.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.15f)).clickable(onClick = onLeaderboards),
                            contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.EmojiEvents, "Leaderboards", tint = TestMedal.gold, modifier = Modifier.size(14.dp))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.15f)).clickable(onClick = onNew)
                            .padding(horizontal = 10.dp, vertical = 5.dp)) {
                        Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(13.dp))
                        Text("New", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }
                when {
                    active.isEmpty() -> Column(Modifier.height(72.dp).padding(end = 60.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (all.isEmpty()) "Test your athletes" else "No open tests", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text("A 1RM, a timed run, max reps… then retest to see who's improved.", fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f))
                    }
                    active.size == 1 -> WidgetPageView(active.first(), onOpen)
                    else -> {
                        val pager = rememberPagerState { active.size }
                        HorizontalPager(pager, modifier = Modifier.fillMaxWidth()) { i -> WidgetPageView(active[i], onOpen) }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                            repeat(active.size) { i ->
                                Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White.copy(alpha = if (i == pager.currentPage) 0.8f else 0.25f)))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A page of the widget: an open test (with its board when it's a challenge), or a finished challenge. */
private class WidgetPage(val test: CoachTestView?, val board: TestBoard?)

@Composable
private fun WidgetPageView(page: WidgetPage, onOpen: (String) -> Unit) {
    val test = page.test
    val board = page.board
    when {
        board != null && !board.leaders.isNullOrEmpty() -> ChallengePage(board,
            status = if (test != null) trf("%1\$d of %2\$d done", test.resultsCount, test.assignedCount)
                     else joinLabels(board.roundLabel, tr("Finished"), fallback = tr("Finished")),
            overdue = test?.isOverdue == true) { onOpen(board.id) }
        test != null -> TestPage(test) { onOpen(test.id) }
    }
}

/** A challenge: its name and status, and the top three with their results. */
@Composable
private fun ChallengePage(board: TestBoard, status: String, overdue: Boolean, onClick: () -> Unit) {
    val leaders = board.leaders.orEmpty().take(3)
    val ranks = TestRanking.ranks(leaders)
    Column(Modifier.fillMaxWidth().height(72.dp).clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.3f)), contentAlignment = Alignment.Center) {
                Icon(board.measureKind.icon, null, tint = TestGold, modifier = Modifier.size(16.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RawText(board.name, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Icon(Icons.Filled.EmojiEvents, null, tint = Color(0xFFFFD60A), modifier = Modifier.size(13.dp))
                }
                RawText(tr("Challenge") + " · " + status, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                    color = if (overdue) TestOrange else Color.White.copy(alpha = 0.6f), maxLines = 1)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            leaders.forEachIndexed { i, r ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.weight(1f)) {
                    TestPlaceBadge(ranks[i], 18.dp)
                    Column {
                        RawText(r.athleteName?.split(" ")?.firstOrNull()?.ifBlank { null } ?: tr("Athlete"), fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        RawText(board.measureKind.format(r.value), fontSize = 11.sp, fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.6f), maxLines = 1)
                    }
                }
            }
            repeat(3 - leaders.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** One test: its name, round and due date, and a bar of how many have logged a result. */
@Composable
private fun TestPage(test: CoachTestView, onClick: () -> Unit) {
    val fraction = if (test.assignedCount == 0) 0f else test.resultsCount.toFloat() / test.assignedCount
    Column(Modifier.fillMaxWidth().height(72.dp).clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.3f)), contentAlignment = Alignment.Center) {
                Icon(test.measureKind.icon, null, tint = TestGold, modifier = Modifier.size(16.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RawText(test.name, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (test.shareResults) Icon(Icons.Filled.EmojiEvents, null, tint = Color(0xFFFFD60A), modifier = Modifier.size(13.dp))
                }
                RawText(joinLabels(test.roundLabel, test.dueLabel, fallback = tr(test.measureKind.label)), fontSize = 12.sp,
                    fontWeight = FontWeight.Medium, color = if (test.isOverdue) TestOrange else Color.White.copy(alpha = 0.6f), maxLines = 1)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))) {
                Box(Modifier.fillMaxWidth(fraction).height(6.dp).clip(CircleShape).background(TestGold))
            }
            RawText(trf("%1\$d of %2\$d done", test.resultsCount, test.assignedCount), fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.8f))
        }
    }
}

/** A test in a list: its measure, name, round / due date, and how many have done it. */
@Composable
internal fun CoachTestRow(test: CoachTestView, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(test.measureKind.icon, null, tint = TrackstarAccent, modifier = Modifier.size(17.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RawText(test.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (test.shareResults) Icon(Icons.Filled.EmojiEvents, null, tint = Color(0xFFFFD60A), modifier = Modifier.size(12.dp))
            }
            RawText(joinLabels(test.roundLabel, test.dueLabel, fallback = tr(test.measureKind.label)), fontSize = 12.sp, maxLines = 1,
                color = if (test.isOverdue && !test.isComplete) TestOrange else Color.White.copy(alpha = 0.5f))
        }
        RawText("${test.resultsCount}/${test.assignedCount}", fontSize = 13.sp, fontWeight = FontWeight.Bold,
            color = if (test.isComplete) Color.Black else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.clip(CircleShape).background(if (test.isComplete) TestGreen else Color.White.copy(alpha = 0.1f))
                .padding(horizontal = 9.dp, vertical = 3.dp))
    }
}

/** The top of a pushed test screen: back (or close), and the title once the large one scrolls away. */
@Composable
internal fun TestTopBar(title: String, progress: Float, close: Boolean = false, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    val top = LocalBarInsets.current.top
    Box(Modifier.fillMaxWidth().background(Color(0xFF15151F).copy(alpha = 0.92f * progress)).padding(top = top)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 16.dp)) {
            GlassCircleIconButton(onClick = onBack, icon = if (close) Icons.Filled.Close else Icons.Filled.ChevronLeft,
                contentDescription = if (close) "Close" else "Back")
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                RawText(tr(title), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.alpha(progress), maxLines = 1)
            }
            Row(Modifier.widthIn(min = 44.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically) { trailing() }
        }
    }
}

// MARK: - All tests

@Composable
fun CoachTestsListScreen(athletes: List<ProfileResponse>, onClose: () -> Unit) {
    val all by TestStore.coachTests.collectAsState()
    var showNew by remember { mutableStateOf(false) }
    var showBoards by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<String?>(null) }
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val progress = (scroll.value / with(density) { 60.dp.toPx() }).coerceIn(0f, 1f)
    LaunchedEffect(Unit) { TestStore.loadCoach() }
    FullScreenDialog(onDismissRequest = onClose) {
        Box(Modifier.fillMaxSize().trackstarBackground()) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(top = LocalBarInsets.current.top + 60.dp, bottom = 40.dp)
                .padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Tests", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.alpha(1 - progress))
                val openTests = all.filterNot { it.isComplete }
                val done = all.filter { it.isComplete }
                listOf("Open" to openTests, "Done" to done).forEach { (title, tests) ->
                    if (tests.isNotEmpty()) {
                        TestSectionTitle(title, Modifier.padding(top = 8.dp))
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(vertical = 4.dp)) {
                            tests.forEach { t -> CoachTestRow(t) { open = t.id } }
                        }
                    }
                }
                if (all.isEmpty()) {
                    Text("No tests yet. Tap + to set your first.", fontSize = 14.sp, color = Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth().padding(top = 40.dp))
                }
            }
            TestTopBar("Tests", progress, onBack = onClose) {
                if (all.isNotEmpty()) {
                    GlassCircleIconButton(onClick = { showBoards = true }, icon = Icons.Filled.EmojiEvents, contentDescription = "Leaderboards")
                }
                GlassCircleIconButton(onClick = { showNew = true }, icon = Icons.Filled.Add, contentDescription = "New test")
            }
        }
    }
    if (showNew) NewTestScreen(athletes, onClose = { showNew = false }, onSaved = { open = it.id })
    if (showBoards) LeaderboardsScreen(asCoach = true, athletes = athletes, onClose = { showBoards = false })
    open?.let { id -> CoachTestDetailScreen(id, athletes, onClose = { open = null }) }
}

// MARK: - New / edit test

@Composable
fun NewTestScreen(
    athletes: List<ProfileResponse>,
    editing: CoachTestView? = null,
    onClose: () -> Unit,
    onSaved: (CoachTestView) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(editing?.name ?: "") }
    var measure by remember { mutableStateOf(editing?.measureKind ?: TestMeasure.WEIGHT) }
    var higherIsBetter by remember { mutableStateOf(editing?.higherIsBetter ?: true) }
    var notes by remember { mutableStateOf(editing?.notes ?: "") }
    var hasDue by remember { mutableStateOf(editing?.let { it.due != null } ?: true) }
    var due by remember { mutableStateOf(editing?.due ?: LocalDate.now().plusDays(7)) }
    var selected by remember {
        mutableStateOf(editing?.athletes?.map { it.id }?.toSet()
            ?: if (athletes.size == 1) setOfNotNull(athletes.first().id) else emptySet())
    }
    var shareResults by remember { mutableStateOf(editing?.shareResults ?: false) }
    var allowEstimate by remember { mutableStateOf(editing?.allowEstimate ?: false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val title = if (editing == null) "New test" else "Edit test"
    val canSave = name.isNotBlank() && selected.isNotEmpty() && !saving
    val measureLocked = editing != null && editing.resultsCount > 0

    fun pickMeasure(m: TestMeasure) {
        measure = m
        higherIsBetter = m.defaultHigherIsBetter
        if (m != TestMeasure.WEIGHT) allowEstimate = false
    }

    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val progress = (scroll.value / with(density) { 60.dp.toPx() }).coerceIn(0f, 1f)
    val bottom = LocalBarInsets.current.bottom

    FullScreenDialog(onDismissRequest = onClose) {
        Box(Modifier.fillMaxSize().trackstarBackground().imePadding()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll)
                    .padding(top = LocalBarInsets.current.top + 60.dp, bottom = 110.dp + bottom).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                // Collapses into the top bar as the form scrolls.
                Text(title, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.alpha(1 - progress))

                if (editing == null) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TestSectionTitle("Start from")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TestPreset.all.forEach { p ->
                            val on = name == tr(p.name)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.height(34.dp).clip(CircleShape).background(if (on) Color.White else Color.White.copy(alpha = 0.1f))
                                    .clickable {
                                        name = tr(p.name); pickMeasure(p.measure)
                                        higherIsBetter = p.higherIsBetter; allowEstimate = p.allowEstimate
                                        if (notes.isEmpty() || TestPreset.all.any { tr(it.notes) == notes }) notes = tr(p.notes)
                                    }.padding(horizontal = 12.dp)) {
                                Icon(p.measure.icon, null, tint = if (on) Color.Black else Color.White, modifier = Modifier.size(14.dp))
                                Text(p.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.Black else Color.White, maxLines = 1)
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TestSectionTitle("Name")
                    FormField(name, "e.g. Back squat 1RM") { name = it.take(80) }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TestSectionTitle("Measure")
                    Segmented(TestMeasure.entries.map { it to tr(it.label) }, measure, enabled = !measureLocked) { pickMeasure(it) }
                    Segmented(listOf(true to tr("Higher is better"), false to tr("Lower is better")), higherIsBetter) { higherIsBetter = it }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TestSectionTitle("Instructions")
                    FormField(notes, "Optional, e.g. warm up, 3 attempts", minHeight = 80.dp, singleLine = false) { notes = it.take(1000) }
                }

                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill)) {
                    ToggleRow("Due date", Icons.Filled.CalendarMonth, hasDue) { hasDue = it }
                    AnimatedVisibility(hasDue) {
                        Row(Modifier.fillMaxWidth().clickable {
                            DatePickerDialog(context, { _, y, m, d -> due = LocalDate.of(y, m + 1, d) }, due.year, due.monthValue - 1, due.dayOfMonth)
                                .apply { datePicker.minDate = System.currentTimeMillis() - 1000 }.show()
                        }.padding(start = 46.dp, end = 14.dp, bottom = 12.dp)) {
                            RawText(shortDate(due.toString()), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TrackstarAccent)
                        }
                    }
                    RowDivider()
                    ToggleRow("Challenge: athletes see each other's results", Icons.Filled.EmojiEvents, shareResults) { shareResults = it }
                    if (measure == TestMeasure.WEIGHT) {
                        RowDivider()
                        ToggleRow("Allow a calculated 1RM from 2–12 reps", Icons.Filled.Functions, allowEstimate) { allowEstimate = it }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TestSectionTitle("Athletes", Modifier.weight(1f))
                        val everyone = selected.size == athletes.size && athletes.isNotEmpty()
                        Text(if (everyone) "Clear" else "Everyone", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TrackstarAccent,
                            modifier = Modifier.clickable { selected = if (everyone) emptySet() else athletes.mapNotNull { it.id }.toSet() })
                    }
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill)) {
                        athletes.forEach { a ->
                            val id = a.id ?: return@forEach
                            val on = id in selected
                            Row(verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().height(48.dp).clickable { selected = if (on) selected - id else selected + id }
                                    .padding(horizontal = 14.dp)) {
                                RawText(a.fullName, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color.White, modifier = Modifier.weight(1f))
                                Icon(if (on) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null,
                                    tint = if (on) TrackstarAccent else Color.White.copy(alpha = 0.3f), modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
                error?.let { Text(it, fontSize = 13.sp, color = Color(0xFFFF6961)) }
            }

            TestTopBar(title, progress, close = true, onBack = onClose)

            // The button floats over the form, which scrolls on underneath it.
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 8.dp + bottom)) {
                TestPrimaryButton(tr(if (editing == null) "Set test" else "Save"), enabled = canSave, busy = saving, onClick = {
                    saving = true; error = null
                    val body = CoachTestRequest(
                        name = name.trim(), measure = measure.raw, higherIsBetter = higherIsBetter,
                        notes = notes.trim().ifEmpty { null }, dueDate = if (hasDue) due.toString() else null,
                        athleteIds = selected.toList(), shareResults = shareResults,
                        allowEstimate = measure == TestMeasure.WEIGHT && allowEstimate,
                    )
                    scope.launch {
                        val r = if (editing == null) TestStore.create(body) else TestStore.update(editing.id, body)
                        saving = false
                        when (r) {
                            is ApiResult.Success -> { onClose(); onSaved(r.data) }
                            is ApiResult.Error -> error = r.message
                        }
                    }
                })
            }
        }
    }
}

@Composable
private fun FormField(value: String, placeholder: String, minHeight: androidx.compose.ui.unit.Dp = 52.dp, singleLine: Boolean = true, onChange: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().then(if (singleLine) Modifier.height(minHeight) else Modifier.heightIn(min = minHeight))
        .clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.08f)).padding(horizontal = 16.dp, vertical = if (singleLine) 0.dp else 14.dp),
        contentAlignment = Alignment.CenterStart) {
        BasicTextField(value, onChange, singleLine = singleLine, minLines = if (singleLine) 1 else 2,
            textStyle = TextStyle(color = Color.White, fontSize = 16.sp), cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text(placeholder, fontSize = 16.sp, color = Color.White.copy(alpha = 0.45f))
                    inner()
                }
            })
    }
}

@Composable
private fun ToggleRow(title: String, icon: ImageVector, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 14.dp, vertical = 10.dp)) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
        Text(title, fontSize = 15.sp, color = Color.White, modifier = Modifier.weight(1f))
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = TrackstarAccent))
    }
}

@Composable
private fun RowDivider() {
    Box(Modifier.fillMaxWidth().padding(start = 46.dp).height(1.dp).background(Color.White.copy(alpha = 0.08f)))
}

// MARK: - A test's results

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CoachTestDetailScreen(testId: String, athletes: List<ProfileResponse>, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var shownId by remember { mutableStateOf(testId) }
    var test by remember { mutableStateOf<CoachTestView?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var logging by remember { mutableStateOf<TestPerson?>(null) }
    var expanded by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var rowMenu by remember { mutableStateOf<String?>(null) }
    var showEdit by remember { mutableStateOf(false) }
    var showRetest by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    suspend fun load() {
        when (val r = TestStore.coachDetail(shownId)) {
            is ApiResult.Success -> { test = r.data; loadError = null }
            is ApiResult.Error -> loadError = r.message
        }
    }
    LaunchedEffect(shownId) { load() }

    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val progress = (scroll.value / with(density) { 60.dp.toPx() }).coerceIn(0f, 1f)

    FullScreenDialog(onDismissRequest = onClose) {
        Box(Modifier.fillMaxSize().trackstarBackground()) {
            val t = test
            if (t == null) {
                Column(Modifier.padding(top = LocalBarInsets.current.top + 60.dp)) {
                    if (loadError != null) Text(loadError!!, fontSize = 14.sp, color = Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth().padding(top = 60.dp, start = 20.dp))
                    else LoadingBox()
                }
            } else {
                val measure = t.measureKind
                val results = t.results.orEmpty()
                val doneIds = results.map { it.athleteId }.toSet()
                val waiting = t.athletes.orEmpty().filterNot { it.id in doneIds }
                Column(Modifier.fillMaxSize().verticalScroll(scroll)
                    .padding(top = LocalBarInsets.current.top + 60.dp, bottom = 40.dp).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.padding(horizontal = 4.dp).alpha(1 - progress), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        RawText(t.name, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        RawText(listOfNotNull(tr(measure.label), t.roundLabel, t.dueLabel, if (t.shareResults) tr("Challenge") else null).joinToString(" · "),
                            fontSize = 14.sp, color = Color.White.copy(alpha = 0.55f))
                        t.notes?.takeIf { it.isNotBlank() }?.let { RawText(it, fontSize = 14.sp, color = Color.White.copy(alpha = 0.7f)) }
                    }
                    TestSectionTitle(trf("Results · %1\$d/%2\$d", t.resultsCount, t.assignedCount))
                    if (results.isEmpty()) {
                        Text("No results yet.", fontSize = 14.sp, color = Color.White.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(14.dp))
                    } else {
                        val ranks = TestRanking.ranks(results)
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(vertical = 4.dp)) {
                            results.forEachIndexed { i, r ->
                                Box {
                                    TestResultRow(r, t, rank = ranks[i], modifier = Modifier.combinedClickable(
                                        onClick = { expanded = if (expanded == r.athleteId) null else r.athleteId },
                                        onLongClick = { rowMenu = r.athleteId }))
                                    DropdownMenu(rowMenu == r.athleteId, { rowMenu = null }) {
                                        DropdownMenuItem({ Text("Edit result") }, leadingIcon = { Icon(Icons.Filled.Edit, null) },
                                            onClick = { rowMenu = null; logging = TestPerson(r.athleteId, r.athleteName ?: "") })
                                        DropdownMenuItem({ Text("Remove result", color = Color(0xFFFF6961)) }, leadingIcon = { Icon(Icons.Filled.Delete, null, tint = Color(0xFFFF6961)) },
                                            onClick = {
                                                rowMenu = null
                                                scope.launch { (TestStore.coachDeleteResult(t.id, r.athleteId) as? ApiResult.Success)?.let { test = it.data } }
                                            })
                                    }
                                }
                                AnimatedVisibility(expanded == r.athleteId) {
                                    val points = t.history.orEmpty().filter { it.athleteId == r.athleteId }
                                    Box(Modifier.padding(horizontal = 14.dp).padding(bottom = 12.dp)) {
                                        if (points.size >= 2) TestProgressChart(points, measure, t.higherIsBetter, TrackstarAccent)
                                        else Text("First round. Retest later to see their progress.", fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
                                    }
                                }
                            }
                        }
                    }
                    if (waiting.isNotEmpty()) {
                        TestSectionTitle("Still to do", Modifier.padding(top = 6.dp))
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill)) {
                            waiting.forEach { p ->
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 14.dp)) {
                                    RawText(p.name, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color.White, modifier = Modifier.weight(1f))
                                    Text("Log", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                                        modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable { logging = p }
                                            .padding(horizontal = 14.dp, vertical = 6.dp))
                                }
                            }
                        }
                    }
                }
            }
            TestTopBar(test?.name ?: "", progress, onBack = onClose) {
                if (test != null) Box {
                    GlassCircleIconButton(onClick = { menu = true }, icon = Icons.Filled.MoreHoriz, contentDescription = "More")
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text("Retest") }, leadingIcon = { Icon(Icons.Filled.Refresh, null) }, onClick = { menu = false; showRetest = true })
                        DropdownMenuItem({ Text("Edit") }, leadingIcon = { Icon(Icons.Filled.Edit, null) }, onClick = { menu = false; showEdit = true })
                        DropdownMenuItem({ Text("Delete", color = Color(0xFFFF6961)) }, leadingIcon = { Icon(Icons.Filled.Delete, null, tint = Color(0xFFFF6961)) },
                            onClick = { menu = false; confirmDelete = true })
                    }
                }
            }
        }
    }

    val t = test
    logging?.let { person ->
        if (t != null) LogTestResultSheet(t, athleteName = person.name, existing = t.results.orEmpty().firstOrNull { it.athleteId == person.id },
            onClose = { logging = null }) { body ->
            when (val r = TestStore.coachLog(t.id, person.id, body)) {
                is ApiResult.Success -> { test = r.data; null }
                is ApiResult.Error -> r.message
            }
        }
    }
    if (showEdit && t != null) NewTestScreen(athletes, editing = t, onClose = { showEdit = false }, onSaved = { scope.launch { load() } })
    if (showRetest && t != null) RetestSheet(t, onClose = { showRetest = false }) { next -> test = null; shownId = next.id }
    if (confirmDelete && t != null) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        containerColor = Color(0xFF1A1A26),
        title = { Text("Delete this test?", color = Color.White) },
        text = { Text("Its results go too. Earlier rounds stay.", color = Color.White.copy(alpha = 0.7f)) },
        confirmButton = {
            TextButton(onClick = { confirmDelete = false; scope.launch { TestStore.delete(t.id); onClose() } }) { Text("Delete", color = Color(0xFFFF6961)) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = Color.White) } },
    )
}

/** The next round of a test: a new due date, the same athletes. */
@Composable
private fun RetestSheet(test: CoachTestView, onClose: () -> Unit, onCreated: (CoachTestView) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var due by remember { mutableStateOf(LocalDate.now().plusDays(7)) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AppSheet(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Retest", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
            RawText(trf("Round %1\$d of %2\$s, for the same %3\$d athletes. Their results are compared with this round.",
                test.round + 1, test.name, test.assignedCount), fontSize = 14.sp, color = Color.White.copy(alpha = 0.6f))
            Row(Modifier.fillMaxWidth().clickable {
                DatePickerDialog(context, { _, y, m, d -> due = LocalDate.of(y, m + 1, d) }, due.year, due.monthValue - 1, due.dayOfMonth)
                    .apply { datePicker.minDate = System.currentTimeMillis() - 1000 }.show()
            }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Due", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color.White, modifier = Modifier.weight(1f))
                RawText(shortDate(due.toString()), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TrackstarAccent)
            }
            error?.let { Text(it, fontSize = 13.sp, color = Color(0xFFFF6961)) }
            Spacer(Modifier.height(20.dp))
            TestPrimaryButton(tr("Set retest"), enabled = true, busy = saving, onClick = {
                saving = true
                scope.launch {
                    when (val r = TestStore.retest(test.id, due.toString())) {
                        is ApiResult.Success -> { onClose(); onCreated(r.data) }
                        is ApiResult.Error -> error = r.message
                    }
                    saving = false
                }
            })
        }
    }
}


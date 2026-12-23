package com.vasilisneo.trackstar.ui.screens.main.tests

// The athlete's side of tests: the Home card for tests waiting on a result, the result card on the
// day a test was done, a test's page (my result, my rounds, the ranking in a challenge), and every
// test from Stats. iOS: MyTestViews.swift.

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text as RawText
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.tests.CoachTestView
import com.vasilisneo.trackstar.data.tests.TestBoard
import com.vasilisneo.trackstar.data.tests.TestMeasure
import com.vasilisneo.trackstar.data.tests.TestRanking
import com.vasilisneo.trackstar.data.tests.TestResultView
import com.vasilisneo.trackstar.data.tests.TestStore
import com.vasilisneo.trackstar.data.tests.due
import com.vasilisneo.trackstar.data.tests.dueLabel
import com.vasilisneo.trackstar.data.tests.isOverdue
import com.vasilisneo.trackstar.data.tests.measureKind
import com.vasilisneo.trackstar.data.tests.roundLabel
import com.vasilisneo.trackstar.ui.components.GlassCircleIconButton
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.screens.main.activity.FullScreenDialog
import com.vasilisneo.trackstar.ui.screens.main.activity.LocalBarInsets
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.theme.trackstarBackground
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Tests still waiting on my result, soonest due first. */
fun List<CoachTestView>.openForMe(): List<CoachTestView> =
    filter { it.myResult == null }.sortedBy { it.due ?: LocalDate.MAX }

/** Tests I logged a result for on [day]. */
fun List<CoachTestView>.doneOn(day: LocalDate): List<CoachTestView> =
    filter { it.myResult?.date == day.toString() }

@Composable
private fun CardTitle(title: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.height(20.dp)) {
        Icon(Icons.Filled.MilitaryTech, null, tint = color, modifier = Modifier.size(13.dp))
        RawText(tr(title).uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = color)
    }
}

// MARK: - Home cards

/** "Test from your coach": the tests still waiting on my result, with a Log result button each,
 *  then the challenges I've done with my place. */
@Composable
fun MyTestsHomeCard(
    tests: List<CoachTestView>, onOpen: (CoachTestView) -> Unit, onLog: (CoachTestView) -> Unit, modifier: Modifier = Modifier,
    challenges: List<TestBoard> = emptyList(), onOpenChallenge: (TestBoard) -> Unit = {},
) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill)) {
        Box(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 2.dp)) {
            CardTitle(when {
                tests.isEmpty() -> if (challenges.size == 1) "Your challenge" else "Your challenges"
                tests.size == 1 -> "Test from your coach"
                else -> "Tests from your coach"
            }, Color.White.copy(alpha = 0.45f))
        }
        tests.take(2).forEach { test ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().clickable { onOpen(test) }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                    Icon(test.measureKind.icon, null, tint = TrackstarAccent, modifier = Modifier.size(17.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    RawText(test.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    RawText(listOfNotNull(test.dueLabel, test.coachName?.takeIf { it.isNotBlank() }?.let { trf("from %s", it) }).joinToString(" · "),
                        fontSize = 12.sp, maxLines = 1, color = if (test.isOverdue) TestOrange else Color.White.copy(alpha = 0.5f))
                }
                Text("Log result", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                    modifier = Modifier.clip(CircleShape).background(TrackstarAccent).clickable { onLog(test) }.padding(horizontal = 12.dp, vertical = 7.dp))
            }
        }
        if (tests.size > 2) {
            Text(trf("%d more on Stats", tests.size - 2), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.5f),
                modifier = Modifier.padding(horizontal = 14.dp).padding(bottom = 4.dp))
        }
        challenges.take(2).forEach { ChallengeRow(it) { onOpenChallenge(it) } }
        Spacer(Modifier.height(6.dp))
    }
}

/** A challenge I've done: my place, my result, and who leads. */
@Composable
private fun ChallengeRow(board: TestBoard, onClick: () -> Unit) {
    val measure = board.measureKind
    val leader = board.leaders.orEmpty().firstOrNull()
    val mine = board.myResult?.let { measure.format(it.value) }
    val leads = leader?.takeIf { it.athleteId != board.myResult?.athleteId }?.let {
        trf("%1\$s leads with %2\$s", it.athleteName?.split(" ")?.firstOrNull()?.ifBlank { null } ?: tr("Athlete"), measure.format(it.value))
    } ?: if (board.myRank == 1) tr("You're in the lead") else null
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)) {
        val rank = board.myRank
        if (rank != null) TestPlaceBadge(rank, 40.dp)
        else Box(Modifier.size(40.dp).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.EmojiEvents, null, tint = TestMedal.gold, modifier = Modifier.size(17.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            RawText(board.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            RawText(listOfNotNull(mine, leads).joinToString(" · "), fontSize = 12.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, color = Color.White.copy(alpha = 0.5f))
        }
        RawText("${board.resultsCount}/${board.assignedCount}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.5f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(18.dp))
    }
}

/** Home on the day a test was done: the result, a PB tag, and the change since the last round. */
@Composable
fun MyTestResultsDayCard(tests: List<CoachTestView>, onOpen: (CoachTestView) -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
        Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(TestGold.copy(alpha = 0.22f), Color.White.copy(alpha = 0.05f)))))
        Icon(Icons.Filled.MilitaryTech, null, tint = TestGold.copy(alpha = 0.1f),
            modifier = Modifier.align(Alignment.BottomEnd).offset(x = 12.dp, y = 14.dp).size(78.dp).rotate(-12f))
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 2.dp)) {
                CardTitle(if (tests.size == 1) "Test result" else "Test results", TestGold.copy(alpha = 0.9f))
            }
            tests.forEach { test ->
                val r = test.myResult ?: return@forEach
                val measure = test.measureKind
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().clickable { onOpen(test) }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.3f)), contentAlignment = Alignment.Center) {
                        Icon(measure.icon, null, tint = TestGold, modifier = Modifier.size(17.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RawText(test.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            if (r.personalBest) PbBadge()
                        }
                        RawText(resultDetail(test, r), fontSize = 12.sp, color = Color.White.copy(alpha = 0.55f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        RawText(measure.format(r.value), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        r.previousValue?.let { measure.change(it, r.value, test.higherIsBetter) }?.let { (text, better) ->
                            RawText(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (better) TestGreen else TestOrange)
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** "Calculated from 100 kg × 5 · from Nikos", or the round and coach. */
private fun resultDetail(test: CoachTestView, r: TestResultView): String = buildList {
    if (r.liftedKg != null && r.reps != null) add(trf("Calculated from %1\$s × %2\$d", TestMeasure.WEIGHT.format(r.liftedKg), r.reps))
    else test.roundLabel?.let { add(it) }
    test.coachName?.takeIf { it.isNotBlank() }?.let { add(trf("from %s", it)) }
}.joinToString(" · ")

// MARK: - A test

@Composable
fun MyTestDetailScreen(testId: String, startLogging: Boolean = false, onClose: () -> Unit) {
    SyncTestUnits()
    val scope = rememberCoroutineScope()
    var test by remember { mutableStateOf<CoachTestView?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var logging by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    LaunchedEffect(testId) {
        when (val r = TestStore.myDetail(testId)) {
            is ApiResult.Success -> { test = r.data; if (startLogging) logging = true }
            is ApiResult.Error -> loadError = r.message
        }
    }
    val scroll = rememberScrollState()
    val progress = (scroll.value / with(LocalDensity.current) { 60.dp.toPx() }).coerceIn(0f, 1f)

    FullScreenDialog(onDismissRequest = onClose) {
        Box(Modifier.fillMaxSize().trackstarBackground()) {
            val t = test
            if (t == null) {
                Column(Modifier.padding(top = LocalBarInsets.current.top + 60.dp)) {
                    if (loadError != null) Text(loadError!!, fontSize = 14.sp, color = Color.White.copy(alpha = 0.5f), modifier = Modifier.padding(20.dp))
                    else LoadingBox()
                }
            } else {
                val measure = t.measureKind
                val mine = t.history.orEmpty() // only mine comes to an athlete
                Column(Modifier.fillMaxSize().verticalScroll(scroll)
                    .padding(top = LocalBarInsets.current.top + 60.dp, bottom = 40.dp).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.padding(horizontal = 4.dp).alpha(1 - progress), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        RawText(t.name, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        RawText(listOfNotNull(t.coachName?.takeIf { it.isNotBlank() }?.let { trf("from %s", it) }, t.roundLabel, t.dueLabel).joinToString(" · "),
                            fontSize = 14.sp, color = Color.White.copy(alpha = 0.55f))
                        t.notes?.takeIf { it.isNotBlank() }?.let { RawText(it, fontSize = 14.sp, color = Color.White.copy(alpha = 0.75f)) }
                    }
                    MyResultCard(t, onLog = { logging = true }, onRemove = { confirmRemove = true })
                    if (mine.size >= 2) {
                        TestSectionTitle("Your progress", Modifier.padding(top = 4.dp))
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(14.dp)) {
                            TestProgressChart(mine, measure, t.higherIsBetter, TrackstarAccent)
                        }
                    }
                    val results = t.results.orEmpty()
                    if (t.shareResults && results.isNotEmpty()) {
                        TestSectionTitle("Leaderboard", Modifier.padding(top = 4.dp))
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(4.dp)) {
                            val ranks = TestRanking.ranks(results)
                            results.forEachIndexed { i, r ->
                                TestResultRow(r, t, rank = ranks[i], highlight = r.athleteId == t.myResult?.athleteId)
                            }
                        }
                    }
                }
            }
            TestTopBar(test?.name ?: "", progress, onBack = onClose)
        }
    }

    val t = test
    if (logging && t != null) LogTestResultSheet(t, existing = t.myResult, onClose = { logging = false }) { body ->
        when (val r = TestStore.log(t.id, body)) {
            is ApiResult.Success -> { test = r.data; null }
            is ApiResult.Error -> r.message
        }
    }
    if (confirmRemove && t != null) AlertDialog(
        onDismissRequest = { confirmRemove = false },
        containerColor = Color(0xFF1A1A26),
        title = { Text("Remove your result?", color = Color.White) },
        confirmButton = {
            TextButton(onClick = {
                confirmRemove = false
                scope.launch { (TestStore.deleteMine(t.id) as? ApiResult.Success)?.let { test = it.data } }
            }) { Text("Remove", color = Color(0xFFFF6961)) }
        },
        dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel", color = Color.White) } },
    )
}

@Composable
private fun MyResultCard(t: CoachTestView, onLog: () -> Unit, onRemove: () -> Unit) {
    val measure = t.measureKind
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val r = t.myResult
        if (r != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RawText(measure.format(r.value), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White)
                if (r.personalBest) PbBadge()
                Spacer(Modifier.weight(1f))
                r.previousValue?.let { measure.change(it, r.value, t.higherIsBetter) }?.let { (text, better) ->
                    RawText(trf("%s since last time", text), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (better) TestGreen else TestOrange)
                }
            }
            if (r.liftedKg != null && r.reps != null) {
                RawText(trf("Calculated from %1\$s × %2\$d", TestMeasure.WEIGHT.format(r.liftedKg), r.reps), fontSize = 13.sp, color = Color.White.copy(alpha = 0.55f))
            }
            r.note?.takeIf { it.isNotBlank() }?.let { RawText(it, fontSize = 13.sp, color = Color.White.copy(alpha = 0.55f)) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f).height(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).clickable(onClick = onLog),
                    contentAlignment = Alignment.Center) {
                    Text("Update", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
                Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).clickable(onClick = onRemove),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Delete, "Remove", tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(17.dp))
                }
            }
        } else {
            Text("No result yet", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(if (measure == TestMeasure.WEIGHT && t.allowEstimate) "Do a single rep, or lift 2–12 reps and we work out your 1RM."
                 else "Do the test, then log how you did.", fontSize = 13.sp, color = Color.White.copy(alpha = 0.55f))
            Box(Modifier.fillMaxWidth().height(44.dp).clip(CircleShape).background(TrackstarAccent).clickable(onClick = onLog),
                contentAlignment = Alignment.Center) {
                Text("Log result", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
        }
    }
}

// MARK: - Every test (Stats)

/** Stats' entry to every test from the coach, with how many are waiting. */
@Composable
fun MyTestsStatsButton(tests: List<CoachTestView>, onClick: () -> Unit) {
    val open = tests.openForMe().size
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardFill).clickable(onClick = onClick).padding(16.dp)) {
        Icon(Icons.Filled.MilitaryTech, null, tint = TrackstarAccent, modifier = Modifier.size(18.dp))
        Text("Tests from your coach", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Spacer(Modifier.weight(1f))
        if (open > 0) RawText("$open", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White,
            modifier = Modifier.clip(CircleShape).background(TrackstarAccent).padding(horizontal = 8.dp, vertical = 2.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(18.dp))
    }
}

/** Stats' entry to the leaders of every challenge I'm in. */
@Composable
fun MyLeaderboardsStatsButton(onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardFill).clickable(onClick = onClick).padding(16.dp)) {
        Icon(Icons.Filled.EmojiEvents, null, tint = TestMedal.gold, modifier = Modifier.size(18.dp))
        Text("Leaderboards", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Spacer(Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(18.dp))
    }
}

@Composable
fun MyTestsListScreen(onClose: () -> Unit) {
    SyncTestUnits()
    val tests by TestStore.myTests.collectAsState()
    var open by remember { mutableStateOf<String?>(null) }
    var showBoards by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { TestStore.loadMine() }
    val scroll = rememberScrollState()
    val progress = (scroll.value / with(LocalDensity.current) { 60.dp.toPx() }).coerceIn(0f, 1f)
    FullScreenDialog(onDismissRequest = onClose) {
        Box(Modifier.fillMaxSize().trackstarBackground()) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll)
                .padding(top = LocalBarInsets.current.top + 60.dp, bottom = 40.dp).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Tests", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.alpha(1 - progress))
                if (tests.isEmpty()) {
                    Text("Your coach hasn't set you a test yet.", fontSize = 14.sp, color = Color.White.copy(alpha = 0.5f), modifier = Modifier.padding(top = 40.dp))
                } else {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(vertical = 4.dp)) {
                        tests.forEach { test ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth().clickable { open = test.id }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                                Box(Modifier.size(40.dp).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                                    Icon(test.measureKind.icon, null, tint = TrackstarAccent, modifier = Modifier.size(17.dp))
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    RawText(test.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    RawText(joinLabels(test.roundLabel, if (test.myResult == null) test.dueLabel else null, fallback = tr(test.measureKind.label)),
                                        fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f), maxLines = 1)
                                }
                                val r = test.myResult
                                if (r != null) RawText(test.measureKind.format(r.value), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                else Text("To do", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                                    modifier = Modifier.clip(CircleShape).background(TrackstarAccent).padding(horizontal = 9.dp, vertical = 3.dp))
                            }
                        }
                    }
                }
            }
            TestTopBar("Tests", progress, onBack = onClose) {
                if (TestStore.hasChallenges(tests)) {
                    GlassCircleIconButton(onClick = { showBoards = true }, icon = Icons.Filled.EmojiEvents, contentDescription = "Leaderboards")
                }
            }
        }
    }
    open?.let { MyTestDetailScreen(it, onClose = { open = null }) }
    if (showBoards) LeaderboardsScreen(asCoach = false, onClose = { showBoards = false })
}

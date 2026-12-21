package com.vasilisneo.trackstar.ui.screens.main.tests

// Every challenge's leaders in one place: the latest round of each test with its podium (gold,
// silver, bronze), filtered by kind. A coach sees every test they've set; an athlete the challenges
// they're in (tests whose results the coach shares) and their own place. iOS: LeaderboardsView.swift.

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text as RawText
import com.vasilisneo.trackstar.data.api.ProfileResponse
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.tests.TestBoard
import com.vasilisneo.trackstar.data.tests.TestMeasure
import com.vasilisneo.trackstar.data.tests.TestRanking
import com.vasilisneo.trackstar.data.tests.TestResultView
import com.vasilisneo.trackstar.data.tests.TestStore
import com.vasilisneo.trackstar.data.tests.measureKind
import com.vasilisneo.trackstar.data.tests.roundLabel
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.screens.main.activity.FullScreenDialog
import com.vasilisneo.trackstar.ui.screens.main.activity.LocalBarInsets
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.theme.trackstarBackground

@Composable
fun LeaderboardsScreen(asCoach: Boolean, athletes: List<ProfileResponse> = emptyList(), onClose: () -> Unit) {
    SyncTestUnits()
    var boards by remember { mutableStateOf<List<TestBoard>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf<TestMeasure?>(null) }
    var open by remember { mutableStateOf<String?>(null) }
    // Reloaded when a test page closes, so a new result shows.
    LaunchedEffect(open) {
        if (open != null) return@LaunchedEffect
        when (val r = TestStore.boards(asCoach)) {
            is ApiResult.Success -> { boards = r.data; loadError = null }
            is ApiResult.Error -> if (boards == null) loadError = r.message
        }
    }
    val scroll = rememberScrollState()
    val progress = (scroll.value / with(LocalDensity.current) { 60.dp.toPx() }).coerceIn(0f, 1f)

    FullScreenDialog(onDismissRequest = onClose) {
        Box(Modifier.fillMaxSize().trackstarBackground()) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(top = LocalBarInsets.current.top + 60.dp, bottom = 40.dp)) {
                Column(Modifier.padding(horizontal = 16.dp).alpha(1 - progress)) {
                    Text("Leaderboards", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(if (asCoach) "The top three on every test you've set." else "Where you stand in your coach's challenges.",
                        fontSize = 14.sp, color = Color.White.copy(alpha = 0.45f), modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
                }
                val all = boards
                when {
                    all == null && loadError != null ->
                        Text(loadError!!, fontSize = 14.sp, color = Color.White.copy(alpha = 0.5f), textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 60.dp))
                    all == null -> LoadingBox()
                    all.isEmpty() -> EmptyBoards(asCoach)
                    else -> {
                        val kinds = TestMeasure.entries.filter { m -> all.any { it.measureKind == m } }
                        if (kinds.size > 1) {
                            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(tr("All"), null, filter == null) { filter = null }
                                kinds.forEach { m -> FilterChip(tr(m.label), m, filter == m) { filter = m } }
                            }
                        }
                        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            all.filter { filter == null || it.measureKind == filter }.forEach { b ->
                                BoardCard(b, asCoach) { open = b.id }
                            }
                        }
                    }
                }
            }
            TestTopBar("Leaderboards", progress, onBack = onClose)
        }
    }
    open?.let { id ->
        if (asCoach) CoachTestDetailScreen(id, athletes, onClose = { open = null })
        else MyTestDetailScreen(id, onClose = { open = null })
    }
}

@Composable
private fun EmptyBoards(asCoach: Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp).padding(top = 50.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Filled.EmojiEvents, null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(44.dp))
        Text(if (asCoach) "Set a test and the leaders show here." else "No challenges yet.",
            fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.7f), textAlign = TextAlign.Center)
        Text(if (asCoach) "Turn on Share results to make it a challenge your athletes can see."
             else "When your coach sets a challenge, the leaders show here.",
            fontSize = 13.sp, color = Color.White.copy(alpha = 0.45f), textAlign = TextAlign.Center)
    }
}

@Composable
private fun FilterChip(label: String, measure: TestMeasure?, on: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.height(32.dp).clip(CircleShape).background(if (on) Color.White else Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick).padding(horizontal = 12.dp)) {
        val tint = if (on) Color.Black else Color.White.copy(alpha = 0.85f)
        Icon(measure?.icon ?: Icons.Filled.EmojiEvents, null, tint = tint, modifier = Modifier.size(14.dp))
        RawText(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = tint)
    }
}

// MARK: - A challenge

/** One test: its name, the podium (2nd, 1st, 3rd), and for an athlete where they stand. */
@Composable
private fun BoardCard(board: TestBoard, asCoach: Boolean, onClick: () -> Unit) {
    val measure = board.measureKind
    val leaders = board.leaders.orEmpty()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).clickable(onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(TestMedal.gold.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Icon(measure.icon, null, tint = TestMedal.gold, modifier = Modifier.size(16.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                RawText(board.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val parts = buildList {
                    add(tr(measure.label))
                    board.roundLabel?.let { add(it) }
                    if (asCoach) {
                        add(trf("%1\$d of %2\$d done", board.resultsCount, board.assignedCount))
                        if (!board.shareResults) add(tr("Private"))
                    } else board.coachName?.takeIf { it.isNotBlank() }?.let { add(trf("from %s", it)) }
                }
                RawText(parts.joinToString(" · "), fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(18.dp))
        }
        if (leaders.isEmpty()) {
            Box(Modifier.fillMaxWidth().height(60.dp), contentAlignment = Alignment.Center) {
                Text("No results yet", fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
            }
        } else {
            Podium(leaders, measure)
        }
        if (!asCoach) MyPlace(board, measure)
    }
}

@Composable
private fun Podium(leaders: List<TestResultView>, measure: TestMeasure) {
    val ranks = TestRanking.ranks(leaders)
    val slot = { i: Int -> if (i < leaders.size) leaders[i] to ranks[i] else null }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PodiumColumn(slot(1), measure, 34.dp, Modifier.weight(1f))
            PodiumColumn(slot(0), measure, 50.dp, Modifier.weight(1f))
            PodiumColumn(slot(2), measure, 24.dp, Modifier.weight(1f))
        }
        if (leaders.size > 3) {
            RawText(trf("+%d more tied", leaders.size - 3), fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.45f))
        }
    }
}

@Composable
private fun PodiumColumn(entry: Pair<TestResultView, Int>?, measure: TestMeasure, height: Dp, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (entry != null) {
            val (r, rank) = entry
            TrackstarMedal(rank, if (rank == 1) 48.dp else 40.dp)
            RawText(firstName(r.athleteName), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            RawText(measure.format(r.value), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.65f), maxLines = 1)
        } else {
            Box(Modifier.size(40.dp).border(BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)), CircleShape))
            RawText("—", fontSize = 13.sp, color = Color.White.copy(alpha = 0.3f))
            RawText(" ", fontSize = 12.sp)
        }
        val medal = entry?.let { TestMedal.color(it.second) } ?: Color.White
        Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
            .background(Brush.verticalGradient(listOf(medal.copy(alpha = if (entry == null) 0.05f else 0.3f), Color.White.copy(alpha = 0.03f)))),
            contentAlignment = Alignment.TopCenter) {
            // The place on the step, like a real podium.
            if (entry != null) RawText("${entry.second}", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                color = medal.copy(alpha = 0.9f), modifier = Modifier.padding(top = 4.dp))
        }
    }
}

private fun firstName(name: String?): String =
    name?.takeIf { it.isNotBlank() }?.trim()?.substringBefore(' ') ?: tr("Athlete")

@Composable
private fun MyPlace(board: TestBoard, measure: TestMeasure) {
    val r = board.myResult
    val rank = board.myRank
    if (r != null && rank != null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(12.dp))
                .background(TrackstarAccent.copy(alpha = 0.18f)).padding(horizontal = 12.dp)) {
            TestPlaceBadge(rank, 24.dp)
            RawText(trf("You · %1\$s of %2\$d", ordinal(rank), board.resultsCount), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = Color.White, modifier = Modifier.weight(1f))
            RawText(measure.format(r.value), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.06f)).padding(horizontal = 12.dp)) {
            Icon(Icons.Filled.AddCircle, null, tint = TrackstarAccent, modifier = Modifier.size(18.dp))
            Text("Log your result to get on the board", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.8f))
        }
    }
}

/** 1st, 2nd, 3rd, 4th… 11th, 12th, 13th, 21st. */
private fun ordinal(n: Int): String {
    val suffix = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
    return "$n$suffix"
}

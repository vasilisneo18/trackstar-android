package com.vasilisneo.trackstar.ui.screens.main.coach

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonAddAlt1
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vasilisneo.trackstar.data.api.ProfileResponse
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent

// What a coach with no athletes yet sees on the coach tab, instead of zeros and an empty roster:
// a welcome with the one thing to do first (invite an athlete), a Get started checklist, and what
// the team widgets will look like (sample data). It goes once the first athlete joins.

/** The top of the tab: what the tab is for, and Invite your first athlete. */
@Composable
internal fun CoachWelcomeIntro(onInvite: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Groups, null, tint = TrackstarAccent, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text("Build your team", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text("Invite athletes to plan their training, follow their sessions and see their progress.",
            fontSize = 15.sp, color = Color.White.copy(alpha = 0.6f), textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            modifier = Modifier.fillMaxWidth().height(52.dp).clip(CircleShape).background(Color.White).clickable(onClick = onInvite),
        ) {
            Icon(Icons.Filled.PersonAddAlt1, null, tint = Color.Black, modifier = Modifier.size(19.dp))
            Text("Invite your first athlete", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.Black)
        }
        Spacer(Modifier.height(8.dp))
        Text("Share a link, show a QR code or add them by email.", fontSize = 12.sp, color = Color.White.copy(alpha = 0.45f), textAlign = TextAlign.Center)
    }
}

internal data class GetStartedStep(val title: String, val detail: String?, val done: Boolean, val onClick: () -> Unit)

/** The first steps as a checklist; a done one gets a green tick. */
@Composable
internal fun GetStartedCard(steps: List<GetStartedStep>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.06f)).padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp)) {
            Text("Get started", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
            Text("${steps.count { it.done }} of ${steps.size}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.45f))
        }
        steps.forEach { step ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().clickable(enabled = !step.done, onClick = step.onClick)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                if (step.done) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(Color(0xFF34C759)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
                    }
                } else {
                    Box(Modifier.size(24.dp).border(1.5.dp, Color.White.copy(alpha = 0.3f), CircleShape))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(step.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = if (step.done) 0.45f else 1f))
                    step.detail?.let { Text(it, fontSize = 12.sp, color = Color.White.copy(alpha = 0.45f)) }
                }
                if (!step.done) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Needs attention and Team this week with sample data, faded: what the tab turns into. */
@Composable
internal fun CoachWidgetPreviews(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Once your team is training", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text("These fill in with your athletes' week. Sample data shown.", fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
        }
        Box(Modifier.alpha(0.55f)) {
            NeedsAttentionWidget(items = SampleAttention, onAthleteClick = {}, onShowAll = {})
            // Samples: nothing to open.
            Box(Modifier.matchParentSize().clickable(enabled = false) {})
        }
        Box(Modifier.alpha(0.55f)) {
            TeamWeekWidget(planned = listOf(3, 2, 4, 3, 2, 1, 0), done = listOf(3, 2, 3, 0, 0, 0, 0), today = 3)
        }
    }
}

private fun sampleAthlete(first: String, last: String) = ProfileResponse(
    id = null, email = null, firstName = first, lastName = last, age = null, role = null, gender = null,
    height = null, weight = null, targetWeight = null, country = null, coachName = null, coachingSince = null,
)

private val SampleAttention = listOf(
    AthleteAttention(sampleAthlete("Maria", "Kyriakou"), missed = 2),
    AthleteAttention(sampleAthlete("Nikos", "Pavlou"), missed = 1),
    AthleteAttention(sampleAthlete("Elena", "Savva"), missed = 0),
)

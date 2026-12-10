package com.vasilisneo.trackstar.ui.screens.main.coach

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
// a welcome with the one thing every coach needs (invite an athlete), then the widgets they choose
// (none at first: Add widget). The team widgets show sample data until there are athletes.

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

/** Under the welcome while no widget is on the tab: what widgets are and Add widget. */
@Composable
internal fun CoachAddWidgetsCard(onAdd: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.06f)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Make this tab yours", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text("Add only what you need: session booking, templates, check-ins, your team's week and tests.",
            fontSize = 14.sp, color = Color.White.copy(alpha = 0.6f))
        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.clip(CircleShape).background(TrackstarAccent).clickable(onClick = onAdd)
                .padding(horizontal = 18.dp, vertical = 11.dp),
        ) {
            Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Text("Add widget", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
    }
}

/** Needs attention / Team this week before there are athletes: sample data, faded, with a note. */
@Composable
internal fun CoachWidgetSample(widget: CoachWidget, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.alpha(0.5f)) {
            when (widget) {
                CoachWidget.TeamWeek -> TeamWeekWidget(planned = listOf(3, 2, 4, 3, 2, 1, 0), done = listOf(3, 2, 3, 0, 0, 0, 0), today = 3)
                else -> NeedsAttentionWidget(items = SampleAttention, onAthleteClick = {}, onShowAll = {})
            }
        }
        Text("Sample · fills in once your athletes train", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 10.dp, vertical = 5.dp))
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

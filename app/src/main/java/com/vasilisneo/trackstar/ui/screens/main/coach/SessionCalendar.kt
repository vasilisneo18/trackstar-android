package com.vasilisneo.trackstar.ui.screens.main.coach

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import com.vasilisneo.trackstar.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

// A month grid that shows each day's session count and highlights the selected day. Month navigation
// is self-contained; tapping a day calls onSelectDate (which opens that day). Shared by the coach and
// athlete booking screens.
@Composable
internal fun MonthCalendar(
    selectedDate: LocalDate,
    sessionCount: (LocalDate) -> Int,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    /** Days the coach is closed (holidays…), shown in orange. */
    isClosed: (LocalDate) -> Boolean = { false },
    /** Days before this are dimmed and can't be picked. */
    minDate: LocalDate? = null,
) {
    // Re-initialised from the selected date each time the calendar appears (it's only composed in
    // calendar mode); within that session, the arrows drive the visible month.
    var month by remember { mutableStateOf(YearMonth.from(selectedDate)) }
    val today = LocalDate.now()

    // Fixed-width cells spaced apart (SpaceBetween) — the first/last column sit flush at the 16dp
    // horizontal padding, matching the cards and title, instead of centered numbers being inset.
    val cell = 40.dp
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        // Month header — chevrons are cell-width boxes at the row's start/end, so they line up with
        // the first/last day column (and the left content edge); the title fills the middle.
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Box(Modifier.width(cell).height(40.dp).clip(CircleShape).clickable { month = month.minusMonths(1) }, contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous month", tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Text(
                "${month.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${month.year}",
                fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
            )
            Box(Modifier.width(cell).height(40.dp).clip(CircleShape).clickable { month = month.plusMonths(1) }, contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.ChevronRight, contentDescription = "Next month", tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }

        // Weekday labels (Monday-first) — same fixed cells + SpaceBetween as the grid, so labels sit
        // above their day columns.
        Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                Text(d, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.4f),
                    textAlign = TextAlign.Center, modifier = Modifier.width(cell))
            }
        }

        // Leading blanks so day 1 lands under its weekday, then the days, padded to full weeks.
        val lead = month.atDay(1).dayOfWeek.value - DayOfWeek.MONDAY.value // 0..6
        val cells = buildList<LocalDate?> {
            repeat(lead) { add(null) }
            for (d in 1..month.lengthOfMonth()) add(month.atDay(d))
            while (size % 7 != 0) add(null)
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                week.forEach { date ->
                    Box(Modifier.width(cell), contentAlignment = Alignment.Center) {
                        if (date != null) DayCell(
                            date = date,
                            selected = date == selectedDate,
                            isToday = date == today,
                            count = sessionCount(date),
                            closed = isClosed(date),
                            onClick = { onSelectDate(date) },
                            enabled = minDate == null || !date.isBefore(minDate),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, selected: Boolean, isToday: Boolean, count: Int, closed: Boolean, onClick: () -> Unit, enabled: Boolean = true) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.alpha(if (enabled) 1f else 0.3f).clip(CircleShape).clickable(enabled = enabled, onClick = onClick).padding(vertical = 2.dp),
    ) {
        Box(
            // Selected = solid accent fill; today (unselected) = a soft accent tint so it reads as
            // "today" without competing with the selection.
            modifier = Modifier.size(38.dp).clip(CircleShape).background(
                when {
                    selected -> TrackstarAccent
                    closed -> ClosedOrange.copy(alpha = 0.16f)
                    isToday -> TrackstarAccent.copy(alpha = 0.18f)
                    else -> Color.Transparent
                }
            ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "${date.dayOfMonth}",
                fontSize = 15.sp,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    selected -> Color.White
                    closed -> ClosedOrange
                    isToday -> TrackstarAccent
                    else -> Color.White.copy(alpha = 0.85f)
                },
            )
        }
        // Session dot — only on unselected days (the selected day's circle already stands out). Row
        // height is reserved either way so weeks stay aligned.
        Box(modifier = Modifier.height(10.dp), contentAlignment = Alignment.Center) {
            // A short orange bar for closed days instead.
            if (closed && !selected) {
                Box(modifier = Modifier.width(10.dp).height(3.dp).clip(CircleShape).background(ClosedOrange))
            } else if (count > 0 && !selected) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(TrackstarAccent))
            }
        }
    }
}

private val ClosedOrange = Color(0xFFFF9F0A)

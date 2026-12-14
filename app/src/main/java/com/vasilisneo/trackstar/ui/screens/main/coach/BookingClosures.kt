package com.vasilisneo.trackstar.ui.screens.main.coach

// Cancelled sessions and closed days.
// - Athlete: a session the coach cancelled shows (on Home and Book a session) with the coach's
//   reason, Rebook and Dismiss, until they do one or the other. A closed day says so instead of
//   "No sessions".
// - Coach: closed days (Christmas, holidays…), from the Session booking widget's long-press menu.
//   Nobody can book on them, and sessions already booked can be cancelled with the label as the reason.
// iOS: BookingClosures.swift.

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.MeetingRoom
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vasilisneo.trackstar.data.api.BookingClosure
import com.vasilisneo.trackstar.data.api.BookingClosureRequest
import com.vasilisneo.trackstar.data.api.SlotResponse
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.workout.BookingRepository
import com.vasilisneo.trackstar.ui.components.GlassCircleIconButton
import com.vasilisneo.trackstar.ui.components.TrackstarBottomSheet
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import kotlinx.coroutines.launch
import java.time.LocalDate
import androidx.compose.material3.Text as RawText

private val CancelRed = Color(0xFFFF6B61)
private val ClosedOrange = Color(0xFFFF9F0A)
private val Fill = Color.White.copy(alpha = 0.06f)

private fun bookingDay(iso: String): String = runCatching {
    LocalDate.parse(iso).format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM", java.util.Locale.ENGLISH))
}.getOrDefault(iso)

// MARK: - Athlete: a cancelled session

/** A session the coach cancelled: when it was, their reason, and Rebook / Dismiss. */
@Composable
fun CancelledSessionCard(slot: SlotResponse, onRebook: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val title = slot.title?.takeIf { it.isNotBlank() } ?: tr("Session")
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Fill).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(CancelRed.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.EventBusy, null, tint = CancelRed, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Session cancelled", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                RawText("${bookingDay(slot.date)} · ${displayTime(slot.startTime)} · $title", fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.6f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.size(28.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, tr("Dismiss"), tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(14.dp))
            }
        }
        slot.cancelReason?.takeIf { it.isNotBlank() }?.let { reason ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Fill).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                RawText(slot.coachName?.let { trf("From %s", it) } ?: tr("From your coach"), fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.45f))
                RawText(reason, fontSize = 14.sp, color = Color.White.copy(alpha = 0.9f))
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth().height(44.dp).clip(CircleShape).background(TrackstarAccent).clickable(onClick = onRebook),
        ) {
            Icon(Icons.Filled.EventAvailable, null, tint = Color.White, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text("Rebook", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
    }
}

// MARK: - Closed day

/** Shown for a day the coach is closed: the label and the closed range. */
@Composable
fun BookingClosedNotice(closure: BookingClosure, forCoach: Boolean = false, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ClosedOrange.copy(alpha = 0.08f)).padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(ClosedOrange.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.MeetingRoom, null, tint = ClosedOrange, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            RawText(trf("Closed · %s", closure.label), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            RawText(if (forCoach) trf("%s · athletes can't book these days", closure.rangeText) else closure.rangeText,
                fontSize = 12.sp, color = Color.White.copy(alpha = 0.55f))
        }
    }
}

/** A closed day, big, in the middle of the day's list: the label, the dates and when it's open
 *  again ("See you on …" for athletes, "Open again from …" on the coach's schedule). iOS: BookingClosedHero. */
@Composable
fun BookingClosedHero(closure: BookingClosure, forCoach: Boolean = false, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(ClosedOrange.copy(alpha = 0.08f))
            .padding(horizontal = 20.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.padding(bottom = 4.dp).size(72.dp).clip(CircleShape).background(ClosedOrange.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.MeetingRoom, null, tint = ClosedOrange, modifier = Modifier.size(32.dp))
        }
        RawText(tr("Closed").uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ClosedOrange, letterSpacing = 1.2.sp)
        RawText(closure.label, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        RawText(closure.rangeText, fontSize = 15.sp, color = Color.White.copy(alpha = 0.55f))
        Row(
            Modifier.padding(top = 6.dp).clip(RoundedCornerShape(50)).background(ClosedOrange.copy(alpha = 0.18f))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.CalendarMonth, null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            RawText(if (forCoach) trf("Open again from %s", closure.reopenText) else trf("See you on %s", closure.reopenText),
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        if (forCoach) RawText(tr("Athletes can't book these days."), fontSize = 13.sp, color = Color.White.copy(alpha = 0.4f))
    }
}

// MARK: - Coach: closed days

/** The coach's closed days, opened from the Session booking widget's long-press menu. iOS: ClosedDaysView. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ClosedDaysSheet(onClose: () -> Unit) {
    TrackstarBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = null, containerColor = com.vasilisneo.trackstar.ui.theme.TrackstarSurface) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.94f)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 72.dp, bottom = 24.dp)
                    .padding(horizontal = 20.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Closed days", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Holidays and days off. Athletes can't book sessions on them.", fontSize = 14.sp,
                    color = Color.White.copy(alpha = 0.55f))
                ClosedDaysSection()
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 8.dp)) {
                GlassCircleIconButton(onClick = onClose, contentDescription = tr("Close"), icon = Icons.Filled.Close)
            }
        }
    }
}

/** The coach's upcoming closed days, each removable, and Add closed days. */
@Composable
internal fun ClosedDaysSection() {
    val profile by BookingProfileStore.profile.collectAsState()
    val closures = profile?.closures.orEmpty()
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Fill)) {
            if (closures.isEmpty()) {
                Text("Add holidays and days off. Athletes can't book sessions on them.", fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.5f), modifier = Modifier.padding(16.dp))
            } else closures.forEachIndexed { i, c ->
                if (i > 0) Divider()
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(ClosedOrange.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.MeetingRoom, null, tint = ClosedOrange, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        RawText(c.label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        RawText(c.rangeText, fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
                    }
                    if (removing == c.id) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        Icon(Icons.Filled.DeleteOutline, tr("Open again on these days"), tint = Color.White.copy(alpha = 0.6f),
                            modifier = Modifier.size(36.dp).clip(CircleShape).clickable {
                                removing = c.id; error = null
                                scope.launch { error = BookingProfileStore.removeClosure(c.id); removing = null }
                            }.padding(8.dp))
                    }
                }
            }
            Divider()
            Text("+  Add closed days", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TrackstarAccent,
                modifier = Modifier.fillMaxWidth().clickable { adding = true }.padding(16.dp))
        }
        error?.let { RawText(it, fontSize = 13.sp, color = Color(0xFFFF6B6B)) }
    }

    if (adding) AddClosureSheet(onClose = { adding = false })
}

@Composable
private fun Divider() {
    Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(Color.White.copy(alpha = 0.08f)))
}

/** Add closed days: what they're for, the first and last day, and whether to cancel the sessions
 *  already booked on them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddClosureSheet(onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    var label by remember { mutableStateOf("") }
    var first by remember { mutableStateOf(today) }
    var last by remember { mutableStateOf(today) }
    var cancelBooked by remember { mutableStateOf(true) }
    var coachSlots by remember { mutableStateOf<List<SlotResponse>?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val suggestions = listOf("Christmas holidays", "Easter", "Public holiday", "Vacation")

    LaunchedEffect(Unit) {
        coachSlots = (BookingRepository().mySlots() as? ApiResult.Success)?.data ?: emptyList()
    }
    // Sessions with athletes booked on the chosen days (still to come).
    val bookedInRange = coachSlots.orEmpty().filter {
        it.date >= maxOf(first, today).toString() && it.date <= last.toString() && it.capacity - it.remaining > 0 && !it.isCancelled
    }
    val reasonLabel = label.trim().ifEmpty { tr("Closed") }

    // Which day's calendar is open (inside the card, under its row): "first", "last" or null.
    // Any tap in it picks that day — even the one already picked — and closes it.
    var picking by remember { mutableStateOf<String?>(null) }
    val closures = BookingProfileStore.profile.collectAsState().value?.closures.orEmpty()

    TrackstarBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = null, containerColor = com.vasilisneo.trackstar.ui.theme.TrackstarSurface) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.94f).imePadding()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 72.dp, bottom = 120.dp).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Text("Closed days", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    com.vasilisneo.trackstar.ui.components.AuthTextField(value = label, onValueChange = { label = it.take(60) },
                        placeholder = "e.g. Christmas holidays",
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        suggestions.forEach { s ->
                            val on = label == tr(s)
                            Text(s, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.Black else Color.White,
                                modifier = Modifier.clip(CircleShape).background(if (on) Color.White else Color.White.copy(alpha = 0.1f))
                                    .clickable { label = tr(s) }.padding(horizontal = 12.dp, vertical = 7.dp))
                        }
                    }
                }

                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Fill)) {
                    DateRow("First day", first, open = picking == "first") { picking = if (picking == "first") null else "first" }
                    androidx.compose.animation.AnimatedVisibility(picking == "first") {
                        MonthCalendar(selectedDate = first, sessionCount = { 0 }, minDate = today,
                            isClosed = { d -> closures.any { it.covers(d.toString()) } },
                            onSelectDate = { first = it; if (last < it) last = it; picking = null },
                            modifier = Modifier.padding(bottom = 8.dp))
                    }
                    Divider()
                    DateRow("Last day", last, open = picking == "last") { picking = if (picking == "last") null else "last" }
                    androidx.compose.animation.AnimatedVisibility(picking == "last") {
                        MonthCalendar(selectedDate = last, sessionCount = { 0 }, minDate = first,
                            isClosed = { d -> closures.any { it.covers(d.toString()) } },
                            onSelectDate = { last = it; picking = null },
                            modifier = Modifier.padding(bottom = 8.dp))
                    }
                }

                when {
                    coachSlots == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Checking your bookings…", fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
                    }
                    bookedInRange.isEmpty() -> Text("No sessions are booked on these days.", fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.5f))
                    else -> Row(verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Fill).padding(16.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            RawText(if (bookedInRange.size == 1) tr("Cancel the 1 booked session") else trf("Cancel the %s booked sessions", bookedInRange.size),
                                fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            RawText(trf("Athletes are told, with “%s” as the reason, and can rebook.", reasonLabel),
                                fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
                        }
                        Switch(checked = cancelBooked, onCheckedChange = { cancelBooked = it }, colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White, checkedTrackColor = TrackstarAccent, checkedBorderColor = Color.Transparent,
                            uncheckedThumbColor = Color.White.copy(alpha = 0.8f), uncheckedTrackColor = Color.White.copy(alpha = 0.12f),
                            uncheckedBorderColor = Color.Transparent))
                    }
                }
                error?.let { RawText(it, fontSize = 13.sp, color = Color(0xFFFF6B6B)) }
            }

            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 8.dp)) {
                GlassCircleIconButton(onClick = onClose, contentDescription = tr("Close"), icon = Icons.Filled.Close)
            }

            // The button floats over the form, which scrolls on underneath it.
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                .navigationBarsPadding().padding(horizontal = 20.dp).padding(top = 28.dp, bottom = 12.dp)) {
                com.vasilisneo.trackstar.ui.components.AuthCapsuleButton(
                    text = tr("Add closed days"),
                    isLoading = saving,
                    onClick = {
                        if (saving) return@AuthCapsuleButton
                        saving = true; error = null
                        scope.launch {
                            val err = BookingProfileStore.addClosure(BookingClosureRequest(first.toString(), last.toString(),
                                reasonLabel, cancelBooked && bookedInRange.isNotEmpty()))
                            saving = false
                            if (err == null) onClose() else error = err
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun DateRow(label: String, date: LocalDate, open: Boolean = false, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(label, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
        RawText(bookingDay(date.toString()), color = if (open) Color.White else TrackstarAccent, fontWeight = FontWeight.SemiBold)
    }
}

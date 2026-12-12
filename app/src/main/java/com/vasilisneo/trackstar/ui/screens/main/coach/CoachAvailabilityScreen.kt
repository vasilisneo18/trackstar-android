package com.vasilisneo.trackstar.ui.screens.main.coach

import com.vasilisneo.trackstar.ui.i18n.trf
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ViewWeek
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.vasilisneo.trackstar.ui.components.TrackstarBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.vasilisneo.trackstar.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import java.time.LocalDate
import com.vasilisneo.trackstar.ui.i18n.tr
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vasilisneo.trackstar.data.api.SlotResponse
import com.vasilisneo.trackstar.ui.components.GlassCircleIconButton
import com.vasilisneo.trackstar.ui.screens.main.plan.DayTabPill
import com.vasilisneo.trackstar.ui.screens.main.plan.WeekNavigationBar
import com.vasilisneo.trackstar.ui.screens.main.plan.formattedWeekRange
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.theme.trackstarBackground

private val CardFill = Color.White.copy(alpha = 0.06f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoachAvailabilityScreen(
    onBack: () -> Unit = {},
    initialDate: String? = null,
    viewModel: CoachAvailabilityViewModel = viewModel(),
) {
    // Opened from a booking notification (?date=yyyy-MM-dd): jump to that day so the booking shows.
    LaunchedEffect(initialDate) {
        initialDate?.let { iso -> runCatching { java.time.LocalDate.parse(iso) }.getOrNull()?.let(viewModel::selectDate) }
    }
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SlotResponse?>(null) }
    var cancelling by remember { mutableStateOf<SlotResponse?>(null) }
    var deletingSeries by remember { mutableStateOf<SlotResponse?>(null) }
    var calendarMode by remember { mutableStateOf(false) }
    var showDaySheet by remember { mutableStateOf(false) } // "show all" for the selected day in calendar mode

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel.errorMessage) {
        viewModel.errorMessage?.let { snackbarHostState.showSnackbar(it); viewModel.clearError() }
    }
    val skipFirstResume = remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        if (skipFirstResume.value) skipFirstResume.value = false else viewModel.fetch()
        onPauseOrDispose { }
    }

    Box(modifier = Modifier.fillMaxSize().trackstarBackground()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                GlassCircleIconButton(onClick = onBack, icon = Icons.Filled.Close, contentDescription = "Close")
                Spacer(Modifier.weight(1f))
                GlassCircleIconButton(
                    onClick = { calendarMode = !calendarMode },
                    icon = if (calendarMode) Icons.Filled.ViewWeek else Icons.Filled.CalendarMonth,
                    contentDescription = if (calendarMode) "Week view" else "Calendar view",
                )
                Spacer(Modifier.width(10.dp))
                GlassCircleIconButton(onClick = { showAdd = true }, icon = Icons.Filled.Add, contentDescription = "Add session")
            }
            Text("Schedule", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))

            val daySlots = viewModel.slotsForSelectedDay
            // Closed that day (Booking settings → Closed days): athletes can't book it.
            val bookingProfile by BookingProfileStore.profile.collectAsState()
            val closedToday = bookingProfile?.closureOn(viewModel.selectedDate.toString())
            if (calendarMode) {
                MonthCalendar(
                    selectedDate = viewModel.selectedDate,
                    sessionCount = viewModel::sessionCountOn,
                    onSelectDate = viewModel::selectDate,
                    modifier = Modifier.padding(vertical = 2.dp),
                    isClosed = { bookingProfile?.closureOn(it.toString()) != null },
                )
                // The selected day's first sessions below the calendar; scrolls if they don't all fit,
                // and "show all" opens the rest in a sheet.
                Column(
                    Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    closedToday?.let { BookingClosedNotice(it, forCoach = true) }
                    if (daySlots.isEmpty()) {
                        Text(trf("No sessions on %s.", prettyDate(viewModel.selectedDate.toString())),
                            fontSize = 13.sp, color = Color.White.copy(alpha = 0.4f), modifier = Modifier.padding(top = 12.dp))
                    } else {
                        daySlots.take(2).forEach { slot ->
                            CoachSessionRow(
                                slot = slot,
                                onEdit = { if (slot.isCancelled) viewModel.restoreSlot(slot.id) else editing = slot },
                                onCancel = { if (slot.isCancelled) viewModel.removeCancelled(slot.id) else cancelling = slot },
                                onDeletePermanently = { deletingSeries = slot },
                            )
                        }
                        if (daySlots.size > 2) {
                            ShowMoreButton(trf("Show all %s sessions", daySlots.size)) { showDaySheet = true }
                        }
                    }
                }
            } else {
                // Day tabs — same expand/collapse pills as the weekly plan; a dot marks days with slots.
                BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 8.dp)) {
                    val gap = 6.dp
                    val inactiveW = 34.dp
                    val activeW = (maxWidth - inactiveW * 6 - gap * 6).coerceAtLeast(72.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.fillMaxWidth()) {
                        viewModel.weekDays.forEach { day ->
                            DayTabPill(
                                day = day.dayOfWeek,
                                isActive = day.dayOfWeek == viewModel.selectedDay,
                                hasExercises = viewModel.hasSlots(day.dayOfWeek),
                                activeWidth = activeW,
                                inactiveWidth = inactiveW,
                                onClick = { viewModel.goToDay(day) },
                            )
                        }
                    }
                }
                // The open day's date, under the tabs: "Friday, 25 December".
                androidx.compose.material3.Text(
                    viewModel.selectedDate.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM", java.util.Locale.ENGLISH)),
                    fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.padding(start = 15.dp, end = 15.dp, bottom = 6.dp),
                )

                when {
                    viewModel.isLoading && viewModel.slots.isEmpty() ->
                        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) { CircularProgressIndicator(color = TrackstarAccent) }
                    else -> LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        // Big and in the middle when it's all the day has.
                        closedToday?.let { c -> item(key = "closed") {
                            if (daySlots.isEmpty()) Box(Modifier.fillParentMaxHeight(0.8f), contentAlignment = Alignment.Center) { BookingClosedHero(c, forCoach = true) }
                            else BookingClosedHero(c, forCoach = true)
                        } }
                        if (daySlots.isEmpty() && closedToday == null) {
                            item {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                                ) {
                                    Icon(Icons.Filled.EventBusy, contentDescription = null, tint = Color.White.copy(alpha = 0.2f), modifier = Modifier.size(46.dp))
                                    Text("No sessions", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.5f))
                                    Text("Add availability for this day.", fontSize = 13.sp, color = Color.White.copy(alpha = 0.3f))
                                }
                            }
                        }
                        items(daySlots, key = { it.id }) { slot ->
                            CoachSessionRow(
                                slot = slot,
                                onEdit = { if (slot.isCancelled) viewModel.restoreSlot(slot.id) else editing = slot },
                                onCancel = { if (slot.isCancelled) viewModel.removeCancelled(slot.id) else cancelling = slot },
                                onDeletePermanently = { deletingSeries = slot },
                            )
                        }
                    }
                }
            }

            if (!calendarMode) {
                WeekNavigationBar(
                    weekRange = formattedWeekRange(viewModel.weekStart),
                    onPrevious = viewModel::goToPreviousWeek,
                    onNext = viewModel::goToNextWeek,
                )
            }
        }
        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
    }

    if (showAdd) {
        SlotEditorSheet(
            slot = null,
            date = viewModel.selectedDate,
            existing = viewModel.slots,
            onDismiss = { showAdd = false },
            onSubmit = { start, end, capacity, title, repeatWeeks, days, done ->
                viewModel.addSlot(start, end, capacity, title, null, repeatWeeks, days) { ok -> done(ok); if (ok) showAdd = false }
            },
        )
    }

    editing?.let { slot ->
        SlotEditorSheet(
            slot = slot,
            date = runCatching { java.time.LocalDate.parse(slot.date) }.getOrDefault(viewModel.selectedDate),
            existing = viewModel.slots,
            onDismiss = { editing = null },
            onSubmit = { start, end, capacity, title, _, _, done ->
                viewModel.editSlot(slot.id, slot.date, start, end, capacity, title) { ok -> done(ok); if (ok) editing = null }
            },
        )
    }

    cancelling?.let { slot ->
        val hasBookings = slot.capacity - slot.remaining > 0
        // It stays on the schedules, marked cancelled with the reason; booked athletes are told and can rebook.
        ConfirmDialog(
            title = "Cancel this session?",
            message = "The session on ${prettyDate(slot.date)} at ${slot.startTime} will show as cancelled, with your reason" +
                if (hasBookings) ". Booked athletes are told and can rebook." else ".",
            confirmText = "Cancel session",
            askReason = true,
            onConfirm = { reason -> viewModel.deleteSlot(slot.id, reason); cancelling = null },
            onDismiss = { cancelling = null },
        )
    }

    deletingSeries?.let { slot ->
        ConfirmDialog(
            title = "Delete permanently?",
            message = "This session and all future weeks in its series will be removed. Booked athletes will see your reason and can rebook.",
            confirmText = "Delete all",
            askReason = true,
            onConfirm = { reason -> viewModel.deleteSlotSeries(slot.id, reason); deletingSeries = null },
            onDismiss = { deletingSeries = null },
        )
    }

    if (showDaySheet) {
        val slots = viewModel.slotsForSelectedDay
        DaySessionsSheet(
            title = prettyDate(viewModel.selectedDate.toString()),
            slots = slots,
            onEdit = { showDaySheet = false; if (it.isCancelled) viewModel.restoreSlot(it.id) else editing = it },
            onCancel = { showDaySheet = false; if (it.isCancelled) viewModel.removeCancelled(it.id) else cancelling = it },
            onDeletePermanently = { showDaySheet = false; deletingSeries = it },
            onDismiss = { showDaySheet = false },
        )
    }
}

// Time label + coach session card — one session block, reused in the week list, the calendar summary,
// and the "show all" day sheet.
@Composable
private fun CoachSessionRow(slot: SlotResponse, onEdit: () -> Unit, onCancel: () -> Unit, onDeletePermanently: () -> Unit) {
    Column {
        Text(
            "${displayTime(slot.startTime)} – ${displayTime(slot.endTime)}",
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = 0.55f),
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        if (slot.isCancelled) CancelledCoachSlotCard(slot, onRestore = onEdit, onRemove = onCancel) else CoachSlotCard(
            title = slot.title,
            booked = slot.bookedByCount(),
            capacity = slot.capacity,
            attendees = slot.attendees?.mapNotNull { it.name?.ifBlank { null } } ?: emptyList(),
            onEdit = onEdit,
            onCancel = onCancel,
            onDeletePermanently = onDeletePermanently,
        )
    }
}

@Composable
private fun ShowMoreButton(text: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
    ) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TrackstarAccent)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaySessionsSheet(
    title: String,
    slots: List<SlotResponse>,
    onEdit: (SlotResponse) -> Unit,
    onCancel: (SlotResponse) -> Unit,
    onDeletePermanently: (SlotResponse) -> Unit,
    onDismiss: () -> Unit,
) {
    // Locked: no swipe/scrim dismiss (confirmValueChange blocks Hidden, no drag handle) — the close
    // button is the only way out.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { it != SheetValue.Hidden })
    TrackstarBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, dragHandle = null, containerColor = com.vasilisneo.trackstar.ui.theme.TrackstarSurface) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.92f).padding(horizontal = 16.dp).padding(top = 14.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f).padding(start = 4.dp))
                GlassCircleIconButton(onClick = onDismiss, icon = Icons.Filled.Close, contentDescription = "Close")
            }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                items(slots, key = { it.id }) { slot ->
                    CoachSessionRow(
                        slot = slot,
                        onEdit = { onEdit(slot) },
                        onCancel = { onCancel(slot) },
                        onDeletePermanently = { onDeletePermanently(slot) },
                    )
                }
            }
        }
    }
}

// "2026-08-11" -> "Tue, 11 Aug"
private fun prettyDate(iso: String): String = runCatching {
    java.time.LocalDate.parse(iso).format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM"))
}.getOrDefault(iso)

@Composable
private fun ConfirmDialog(title: String, message: String, confirmText: String, askReason: Boolean = false,
                          onConfirm: (reason: String?) -> Unit, onDismiss: () -> Unit) {
    var reason by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1A26),
        title = { Text(title, color = Color.White) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(message, color = Color.White.copy(alpha = 0.75f))
                // What booked athletes are told (optional).
                if (askReason) androidx.compose.material3.OutlinedTextField(
                    value = reason, onValueChange = { reason = it.take(200) },
                    placeholder = { Text("Reason (optional)", color = Color.White.copy(alpha = 0.4f)) },
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedBorderColor = TrackstarAccent, unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                        cursorColor = TrackstarAccent),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(reason.trim().ifEmpty { null }) }) { Text(confirmText, color = Color(0xFFE5484D)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep", color = Color.White.copy(alpha = 0.8f)) } },
    )
}

private fun SlotResponse.bookedByCount(): Int = capacity - remaining

/** Cancelled: kept on the schedule, faded, with the reason; its menu restores it or takes it off.
 *  iOS: CoachSlotCard.cancelledBody. */
@Composable
private fun CancelledCoachSlotCard(slot: SlotResponse, onRestore: () -> Unit, onRemove: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    val red = Color(0xFFFF6B61)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.03f)).padding(16.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            androidx.compose.material3.Text(slot.title?.takeIf { it.isNotBlank() } ?: tr("Session"), fontSize = 19.sp,
                fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.5f),
                textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough)
            Text("Cancelled", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = red,
                modifier = Modifier.clip(CircleShape).background(red.copy(alpha = 0.15f)).padding(horizontal = 8.dp, vertical = 3.dp))
            slot.cancelReason?.takeIf { it.isNotBlank() }?.let {
                androidx.compose.material3.Text(it, fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(top = 4.dp))
            }
        }
        Box {
            Icon(Icons.Filled.MoreVert, contentDescription = "Session options", tint = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.size(24.dp).clip(CircleShape).clickable { menuOpen = true })
            com.vasilisneo.trackstar.ui.screens.main.community.TrackstarMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                com.vasilisneo.trackstar.ui.screens.main.community.MenuItem("Restore session", Icons.AutoMirrored.Filled.Undo) {
                    menuOpen = false; onRestore()
                }
                com.vasilisneo.trackstar.ui.screens.main.community.MenuItem("Remove from schedule", Icons.Filled.DeleteOutline, destructive = true) {
                    menuOpen = false; onRemove()
                }
            }
        }
    }
}

@Composable
private fun CoachSlotCard(
    title: String?,
    booked: Int,
    capacity: Int,
    attendees: List<String>,
    onEdit: () -> Unit,
    onCancel: () -> Unit,
    onDeletePermanently: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var showAttendees by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardFill).padding(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title?.takeIf { it.isNotBlank() } ?: "Session",
                fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White,
            )
            Text(
                if (capacity == 1) (if (booked > 0) "Booked" else "Open") else trf("%1\$s/%2\$s booked", booked, capacity),
                fontSize = 12.sp, color = TrackstarAccent, modifier = Modifier.padding(top = 4.dp),
            )

            // Who booked — a single summary line ("Kostas and 3 others"); tap to open the full list.
            Spacer(Modifier.height(12.dp))
            if (attendees.isEmpty()) {
                Text("No bookings yet", fontSize = 12.sp, color = Color.White.copy(alpha = 0.35f))
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { showAttendees = true }
                        .padding(vertical = 2.dp),
                ) {
                    Box(
                        modifier = Modifier.size(24.dp).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.9f)),
                        contentAlignment = Alignment.Center,
                    ) { Text(initials(attendees.first()), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                    Spacer(Modifier.width(8.dp))
                    Text(attendeesSummary(attendees), fontSize = 13.sp, color = Color.White.copy(alpha = 0.85f))
                    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Color.White.copy(alpha = 0.4f), modifier = Modifier.size(18.dp))
                }
            }
        }

        Spacer(Modifier.width(8.dp))
        Box {
            Icon(Icons.Filled.MoreVert, contentDescription = "Session options", tint = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.size(24.dp).clip(CircleShape).clickable { menuOpen = true })
            com.vasilisneo.trackstar.ui.screens.main.community.TrackstarMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                com.vasilisneo.trackstar.ui.screens.main.community.MenuItem("Edit session", Icons.Filled.Edit) { menuOpen = false; onEdit() }
                com.vasilisneo.trackstar.ui.screens.main.community.MenuItem("Cancel this session", Icons.Filled.EventBusy) { menuOpen = false; onCancel() }
                com.vasilisneo.trackstar.ui.screens.main.community.MenuItem("Delete permanently", Icons.Filled.DeleteOutline, destructive = true) { menuOpen = false; onDeletePermanently() }
            }
        }
    }

    if (showAttendees) AttendeesSheet(names = attendees, onDismiss = { showAttendees = false })
}

// ["Jane Doe", "Bob Fox", "Al Roy"] -> "Jane and 2 others"; single -> "Jane".
private fun attendeesSummary(names: List<String>): String {
    val first = names.first().trim().substringBefore(' ').ifBlank { names.first() }
    val rest = names.size - 1
    return if (rest <= 0) first else if (rest == 1) trf("%s and 1 other", first) else trf("%1\$s and %2\$s others", first, rest)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttendeesSheet(names: List<String>, onDismiss: () -> Unit) {
    TrackstarBottomSheet(onDismissRequest = onDismiss, containerColor = com.vasilisneo.trackstar.ui.theme.TrackstarSurface) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(trf("Booked · %s", names.size), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
            ) {
                items(names) { name ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(30.dp).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.9f)),
                            contentAlignment = Alignment.Center,
                        ) { Text(initials(name), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                        Spacer(Modifier.width(12.dp))
                        Text(name, fontSize = 15.sp, color = Color.White.copy(alpha = 0.9f))
                    }
                }
            }
        }
    }
}

// "Jane Doe" -> "JD", "madonna" -> "M".
private fun initials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(1).uppercase()
        else -> (parts.first().take(1) + parts.last().take(1)).uppercase()
    }
}

/** How long a weekly session repeats. The backend makes at most 52. iOS: SlotEditorSheet.RepeatChoice. */
private sealed class RepeatChoice {
    data class Weeks(val n: Int) : RepeatChoice()
    data object SixMonths : RepeatChoice()
    data object OneYear : RepeatChoice()

    /** How many sessions it makes, counting the first, from `date`. */
    fun count(date: LocalDate): Int = when (this) {
        is Weeks -> n
        SixMonths -> 26
        OneYear -> 52
    }

    val label: String get() = when (this) {
        is Weeks -> trf("%s weeks", n)
        SixMonths -> tr("6 months")
        OneYear -> tr("1 year")
    }

    /** The last session: the last picked day's first one, `count` weeks on. */
    fun lastDate(lastFirst: LocalDate, date: LocalDate): LocalDate = lastFirst.plusWeeks((count(date) - 1).toLong())

    /** "Thu, 4 Feb" — with the year once it runs into another one. */
    fun lastDateText(lastFirst: LocalDate, date: LocalDate): String =
        lastDate(lastFirst, date).let { slotDate(it, if (it.year == date.year) "EEE, d MMM" else "EEE, d MMM yyyy") }

    companion object {
        val all = listOf(Weeks(4), Weeks(8), Weeks(12), SixMonths, OneYear)
    }
}

private fun slotDate(date: LocalDate, pattern: String): String =
    date.format(java.time.format.DateTimeFormatter.ofPattern(pattern, java.util.Locale.ENGLISH))

/** Add or edit a coaching session: title, start / end, capacity and (new only) the days it's on and
 *  repeat weekly — for 4 / 8 / 12 weeks, 6 months or a year. The usual large title with an X; the
 *  day sits under it and becomes "Every Thursday · until …" (or "Mon, Wed, Fri · until …") once it
 *  repeats. iOS: SlotEditorSheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SlotEditorSheet(
    slot: SlotResponse?,
    date: LocalDate,
    onDismiss: () -> Unit,
    // The coach's sessions, to warn (not stop) when this one is at the same time as another.
    existing: List<SlotResponse> = emptyList(),
    // done(ok) once the server answers: the button shows it's saving until then, and comes back if it failed.
    // days: ISO weekdays (1 = Monday) it's on.
    onSubmit: (start: String, end: String, capacity: Int, title: String, repeatWeeks: Int, days: List<Int>, done: (Boolean) -> Unit) -> Unit,
) {
    var saving by remember { mutableStateOf(false) }
    var askClash by remember { mutableStateOf(false) }
    val isEditing = slot != null
    var start by remember { mutableStateOf(slot?.startTime ?: "09:00") }
    var end by remember { mutableStateOf(slot?.endTime ?: "10:00") }
    // An existing session keeps its end unless the start change would pass it.
    var endEdited by remember { mutableStateOf(isEditing) }
    var capacity by remember { mutableIntStateOf(slot?.capacity ?: 1) }
    var title by remember { mutableStateOf(slot?.title ?: "") }
    var recurring by remember { mutableStateOf(false) }
    var repeatChoice by remember { mutableStateOf<RepeatChoice>(RepeatChoice.Weeks(8)) }
    // ISO weekdays it's on; starts as the day picked on the schedule.
    var days by remember { mutableStateOf(setOf(date.dayOfWeek.value)) }
    // Each picked day's first session: the 7 days from the schedule's date, in order.
    val firstDates = (0L until 7L).map { date.plusDays(it) }.filter { it.dayOfWeek.value in days }
    val onlyOwnDay = days == setOf(date.dayOfWeek.value)
    val lastFirst = firstDates.lastOrNull() ?: date
    val dayNames = firstDates.sortedBy { it.dayOfWeek.value }.joinToString(", ") { slotDate(it, "EEE") }
    var pickStart by remember { mutableStateOf(false) }
    var pickEnd by remember { mutableStateOf(false) }
    // Capacity can't drop below the number of athletes already booked on this session.
    val minCapacity = maxOf(1, slot?.bookedByCount() ?: 0)
    val valid = start < end
    val repeatWeeks = if (recurring) repeatChoice.count(date) else 1
    val sessionCount = repeatWeeks * days.size.coerceAtLeast(1)
    val navTitle = tr(if (isEditing) "Edit session" else "New session")
    val subtitle = when {
        recurring -> trf("%1\$s · until %2\$s", if (onlyOwnDay) trf("Every %s", slotDate(date, "EEEE")) else dayNames,
            repeatChoice.lastDateText(lastFirst, date))
        onlyOwnDay -> slotDate(date, "EEEE, d MMMM")
        else -> firstDates.joinToString(" · ") { slotDate(it, "EEE d MMM") }
    }

    // The days this would put a session on, as the server makes them, and the coach's other
    // sessions it would overlap — a mild warning, since two groups at once can be on purpose.
    val targetDates: Set<String> = when {
        isEditing -> setOf(date.toString())
        onlyOwnDay -> (0 until repeatWeeks).map { date.plusWeeks(it.toLong()).toString() }.toSet()
        else -> (0L until 7L * repeatWeeks).map { date.plusDays(it) }.filter { it.dayOfWeek.value in days }.map { it.toString() }.toSet()
    }
    val clashes = existing.filter { !it.isCancelled && it.id != slot?.id && it.date in targetDates && it.startTime < end && start < it.endTime }
        .sortedBy { it.date + it.startTime }
    val submit = { saving = true; onSubmit(start, end, capacity, title, repeatWeeks, days.sorted()) { saving = false } }

    val scroll = rememberScrollState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val progress = (scroll.value / with(density) { 60.dp.toPx() }).coerceIn(0f, 1f)

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    TrackstarBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, dragHandle = null,
        containerColor = com.vasilisneo.trackstar.ui.theme.TrackstarSurface) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.94f).imePadding()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll).padding(top = 72.dp, bottom = 120.dp).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Collapses into the top bar as the form scrolls.
                Column(Modifier.alpha(1 - progress).padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    androidx.compose.material3.Text(navTitle, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    androidx.compose.material3.Text(subtitle, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                        color = if (recurring) TrackstarAccent else Color.White.copy(alpha = 0.55f))
                }

                com.vasilisneo.trackstar.ui.components.AuthTextField(value = title, onValueChange = { title = it }, placeholder = "Session title, e.g. PT session")

                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardFill)) {
                    FieldRow(label = "Start", value = displayTime(start), onClick = { pickStart = true })
                    SheetDivider()
                    FieldRow(label = "End", value = displayTime(end), onClick = { pickEnd = true })
                    SheetDivider()
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Capacity", color = Color.White.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
                            StepperButton("−") { if (capacity > minCapacity) capacity-- }
                            Text("$capacity", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(36.dp), textAlign = TextAlign.Center)
                            StepperButton("+") { if (capacity < 50) capacity++ }
                        }
                        Text(
                            if (minCapacity > 1) trf("%s already booked", minCapacity) else if (capacity == 1) "One-on-one session" else trf("Group session (%s spots)", capacity),
                            fontSize = 12.sp, color = Color.White.copy(alpha = 0.45f),
                        )
                    }
                }

                // M T W T F S S, Monday first; at least one stays on. Days earlier in the week than the
                // schedule's day need Repeat weekly (they'd only start next week).
                if (!isEditing) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardFill)
                    .padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Days", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        java.time.DayOfWeek.entries.forEach { day ->
                            val on = day.value in days
                            val earlier = !recurring && day.value < date.dayOfWeek.value
                            Box(
                                Modifier.weight(1f).height(40.dp).alpha(if (earlier) 0.3f else 1f).clip(CircleShape)
                                    .background(if (on) TrackstarAccent else Color.White.copy(alpha = 0.08f))
                                    .clickable(enabled = !earlier) { days = if (on) (if (days.size > 1) days - day.value else days) else days + day.value }
                                    .semantics { contentDescription = day.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH); selected = on },
                                contentAlignment = Alignment.Center,
                            ) {
                                androidx.compose.material3.Text(day.getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale.ENGLISH),
                                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else Color.White.copy(alpha = 0.6f))
                            }
                        }
                    }
                    Text(when {
                            !onlyOwnDay -> "One session on each day you picked"
                            !recurring && date.dayOfWeek.value > 1 -> "Pick later days, or turn on Repeat weekly for any day"
                            else -> "Pick more days to add it on each of them"
                        },
                        fontSize = 12.sp, color = Color.White.copy(alpha = 0.45f))
                }

                if (!isEditing) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardFill)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Repeat weekly", color = Color.White, fontWeight = FontWeight.SemiBold)
                            androidx.compose.material3.Text(if (onlyOwnDay) trf("Every %s at the same time", slotDate(date, "EEEE")) else tr("Every week on the days you picked"),
                                fontSize = 12.sp, color = Color.White.copy(alpha = 0.45f))
                        }
                        Switch(
                            checked = recurring, onCheckedChange = { on ->
                                recurring = on
                                // Earlier days only exist as repeats.
                                if (!on) days = days.filter { it >= date.dayOfWeek.value }.toSet().ifEmpty { setOf(date.dayOfWeek.value) }
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = TrackstarAccent),
                        )
                    }
                    androidx.compose.animation.AnimatedVisibility(recurring) {
                        Column {
                            RepeatChoice.all.forEach { choice ->
                                val on = choice == repeatChoice
                                SheetDivider()
                                Row(verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth().clickable { repeatChoice = choice }.padding(horizontal = 16.dp, vertical = 11.dp)) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        androidx.compose.material3.Text(choice.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                        androidx.compose.material3.Text(trf("%1\$s sessions · last on %2\$s", choice.count(date) * days.size.coerceAtLeast(1), choice.lastDateText(lastFirst, date)),
                                            fontSize = 12.sp, color = Color.White.copy(alpha = 0.45f))
                                    }
                                    Icon(if (on) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null,
                                        tint = if (on) TrackstarAccent else Color.White.copy(alpha = 0.25f), modifier = Modifier.size(22.dp))
                                }
                            }
                        }
                    }
                }

                if (!valid) Text("End time must be after start time", fontSize = 12.sp, color = Color(0xFFE5484D))
            }

            // The usual top bar: X on the left, the title fading in once the large one scrolls away.
            Box(Modifier.fillMaxWidth().background(com.vasilisneo.trackstar.ui.theme.TrackstarSurface.copy(alpha = progress))
                .padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 8.dp)) {
                GlassCircleIconButton(onClick = onDismiss, contentDescription = tr("Close"), icon = Icons.Filled.Close)
                androidx.compose.material3.Text(navTitle, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                    modifier = Modifier.align(Alignment.Center).alpha(progress))
            }

            // The button floats over the form, which scrolls on underneath it.
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                .navigationBarsPadding().padding(horizontal = 20.dp).padding(top = 28.dp, bottom = 12.dp)) {
                com.vasilisneo.trackstar.ui.components.AuthCapsuleButton(
                    text = if (isEditing) tr("Save changes") else if (sessionCount > 1) trf("Add %s sessions", sessionCount) else tr("Add session"),
                    onClick = { if (!saving) { if (clashes.isEmpty()) submit() else askClash = true } },
                    enabled = valid,
                    isLoading = saving,
                )
            }
        }
    }

    if (askClash) {
        val first = clashes.firstOrNull()
        val message = when {
            first == null -> ""
            clashes.size == 1 -> trf("%1\$s %2\$s on %3\$s is at the same time.", first.title?.ifBlank { null } ?: tr("Session"),
                "${displayTime(first.startTime)}–${displayTime(first.endTime)}",
                runCatching { LocalDate.parse(first.date).format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.ENGLISH)) }.getOrDefault(first.date))
            else -> trf("%s of your sessions are at the same time.", clashes.size)
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { askClash = false },
            containerColor = Color(0xFF1A1A26),
            title = { Text("You have another session at the same time", color = Color.White) },
            text = { androidx.compose.material3.Text(message, color = Color.White.copy(alpha = 0.75f)) },
            confirmButton = { TextButton(onClick = { askClash = false; submit() }) {
                Text(if (isEditing) "Save anyway" else "Add anyway", color = TrackstarAccent) } },
            dismissButton = { TextButton(onClick = { askClash = false }) { Text("Cancel", color = Color.White.copy(alpha = 0.8f)) } },
        )
    }

    if (pickStart) TimePickerSheet(initial = start, onDismiss = { pickStart = false },
        onPick = { start = it; end = nextEnd(it, end, endEdited); pickStart = false })
    if (pickEnd) TimePickerSheet(initial = end, minExclusive = start, onDismiss = { pickEnd = false },
        onPick = { end = it; endEdited = true; pickEnd = false })
}

@Composable
private fun SheetDivider() {
    Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(Color.White.copy(alpha = 0.08f)))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerSheet(initial: String, minExclusive: String? = null, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val parts = initial.split(":")
    // 12-hour dial with an AM/PM toggle; state.hour is still 0–23 so we store "HH:mm".
    val state = rememberTimePickerState(initialHour = parts.getOrNull(0)?.toIntOrNull() ?: 9, initialMinute = parts.getOrNull(1)?.toIntOrNull() ?: 0, is24Hour = false)
    val selected = "%02d:%02d".format(state.hour, state.minute)
    // "Disable times before the start" — the dial can't grey out slots, so OK is disabled until the
    // selection is after the start time, which prevents committing an invalid end.
    val valid = minExclusive == null || selected > minExclusive
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(enabled = valid, onClick = { onPick(selected) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        text = {
            Column {
                TimePicker(state = state)
                if (!valid && minExclusive != null) {
                    Text(trf("Must be after %s", displayTime(minExclusive)), color = Color(0xFFE5484D), fontSize = 12.sp)
                }
            }
        },
    )
}

// "09:00" -> "9:00 AM" for display; storage stays "HH:mm". Shared with the athlete booking screen.
internal fun displayTime(hhmm: String): String = runCatching {
    java.time.LocalTime.parse(hhmm).format(java.time.format.DateTimeFormatter.ofPattern("h:mm a"))
}.getOrDefault(hhmm)

// "09:30" -> "10:30" (keeps minutes; no midnight-crossing sessions expected).
private fun plusOneHour(hhmm: String): String = runCatching {
    java.time.LocalTime.parse(hhmm).plusHours(1).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
}.getOrDefault(hhmm)

// End time when the start changes: default to start+1h until the coach edits the end themselves,
// and always bump it back to start+1h if a start change would leave the end at/before start.
private fun nextEnd(newStart: String, end: String, endEdited: Boolean): String =
    if (!endEdited || end <= newStart) plusOneHour(newStart) else end

@Composable
private fun FieldRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(label, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.weight(1f))
        Text(value, color = Color.White, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun StepperButton(symbol: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.1f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(symbol, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
}

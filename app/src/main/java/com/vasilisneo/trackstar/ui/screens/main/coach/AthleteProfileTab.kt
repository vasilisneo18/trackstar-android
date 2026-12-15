package com.vasilisneo.trackstar.ui.screens.main.coach

// The coach's athlete-detail Profile tab — ports iOS's profileContent: the athlete's bio (from
// their profile), an editable training profile + goals / injuries / coach notes (persisted to
// /coach/athletes/{id}/notes), and a Remove Athlete action.

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.heightIn
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.vasilisneo.trackstar.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vasilisneo.trackstar.data.api.AthleteNotesDto
import com.vasilisneo.trackstar.data.api.ProfileResponse
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val FitnessLevels = listOf("Beginner", "Intermediate", "Advanced", "Elite")

@Composable
fun AthleteProfileTab(viewModel: AthleteDetailViewModel, modifier: Modifier = Modifier) {
    val athlete = viewModel.athlete
    val notes = viewModel.notes
    Column(
        verticalArrangement = Arrangement.spacedBy(22.dp),
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 40.dp),
    ) {
        AthleteHeader(athlete, notes)

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader("Training")
            Card {
                StartDateRow(notes.startDate) { viewModel.updateNotes(notes.copy(startDate = it)) }
                Divider()
                FitnessLevelRow(notes.fitnessLevel) { viewModel.updateNotes(notes.copy(fitnessLevel = it)) }
                Divider()
                ProfileRow(Icons.Filled.Repeat, "Sessions per week") {
                    Stepper(
                        value = notes.trainingDaysPerWeek,
                        onDecrement = { if (notes.trainingDaysPerWeek > 1) viewModel.updateNotes(notes.copy(trainingDaysPerWeek = notes.trainingDaysPerWeek - 1)) },
                        onIncrement = { if (notes.trainingDaysPerWeek < 7) viewModel.updateNotes(notes.copy(trainingDaysPerWeek = notes.trainingDaysPerWeek + 1)) },
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader("Notes")
            NoteCard(Icons.Filled.TrackChanges, "Goals", notes.goals, "What are they working towards?") { viewModel.updateNotes(notes.copy(goals = it)) }
            NoteCard(Icons.Filled.Healing, "Injuries & limitations", notes.injuries, "Anything to work around?") { viewModel.updateNotes(notes.copy(injuries = it)) }
            NoteCard(Icons.AutoMirrored.Filled.Notes, "Coach notes", notes.notes, "Anything else to remember") { viewModel.updateNotes(notes.copy(notes = it)) }
            Text("Only you see these.", fontSize = 12.sp, color = Color.White.copy(alpha = 0.35f), modifier = Modifier.padding(start = 4.dp))
        }
    }
}

// Avatar, name, email and coaching-since, then the athlete's own details when they share them.
@Composable
private fun AthleteHeader(athlete: com.vasilisneo.trackstar.data.api.ProfileResponse?, notes: com.vasilisneo.trackstar.data.api.AthleteNotesDto) {
    val name = listOfNotNull(athlete?.firstName?.ifBlank { null }, athlete?.lastName?.ifBlank { null }).joinToString(" ").ifBlank { "Athlete" }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(16.dp)) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(56.dp).background(TrackstarAccent.copy(alpha = 0.22f), CircleShape)) {
                Text(com.vasilisneo.trackstar.ui.components.initialsFrom(name), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TrackstarAccent)
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(name, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                athlete?.email?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f), maxLines = 1) }
                Text(sinceLine(notes), fontSize = 12.sp, color = Color.White.copy(alpha = 0.4f), maxLines = 1)
            }
        }
        Divider()
        if (athlete?.sharesProfile == true) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 14.dp)) {
                Stat(athlete.age?.toString(), null, "Age", Modifier.weight(1f))
                StatDivider()
                Stat(athlete.height?.toInt()?.toString(), "cm", "Height", Modifier.weight(1f))
                StatDivider()
                Stat(athlete.weight?.let(::kg), "kg", "Weight", Modifier.weight(1f), note = athlete.targetWeight?.let { trf("Goal %s kg", kg(it)) })
                StatDivider()
                Stat(athlete.gender?.replaceFirstChar { it.uppercase() }, null, "Gender", Modifier.weight(1f))
            }
        } else {
            // Age, gender, height and weight are the athlete's to share (the notes below aren't).
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(16.dp)) {
                Icon(Icons.Filled.Lock, null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(13.dp))
                Text(trf("%s keeps their age, gender, height and weight private", athlete?.firstName?.ifBlank { null } ?: tr("This athlete")),
                    fontSize = 13.sp, color = Color.White.copy(alpha = 0.45f))
            }
        }
    }
}

private fun kg(v: Double): String = if (v % 1.0 == 0.0) "%.0f".format(Locale.ENGLISH, v) else "%.1f".format(Locale.ENGLISH, v)

private fun sinceLine(notes: com.vasilisneo.trackstar.data.api.AthleteNotesDto): String {
    // No start date yet = today, like the Started row below.
    val date = runCatching { LocalDate.parse(notes.startDate) }.getOrNull() ?: LocalDate.now()
    return trf("Coaching since %s", date.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH))) + " · " + tr(notes.fitnessLevel)
}

@Composable
private fun Stat(value: String?, unit: String?, label: String, modifier: Modifier = Modifier, note: String? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp), modifier = modifier) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(value ?: "—", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
            if (unit != null && value != null) Text(unit, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.5f), modifier = Modifier.padding(bottom = 2.dp))
        }
        Text(label, fontSize = 12.sp, color = Color.White.copy(alpha = 0.45f))
        if (note != null) Text(note, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = TrackstarAccent, maxLines = 1)
    }
}

@Composable
private fun StatDivider() {
    Box(modifier = Modifier.width(1.dp).height(32.dp).background(Color.White.copy(alpha = 0.08f)))
}

@Composable
private fun SectionHeader(title: String) {
    Text(title.uppercase(Locale.ENGLISH), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp,
        color = Color.White.copy(alpha = 0.4f), modifier = Modifier.padding(start = 4.dp))
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.06f)), content = content)
}

private typealias ColumnScope = androidx.compose.foundation.layout.ColumnScope

@Composable
private fun ProfileRow(icon: ImageVector, label: String, trailing: @Composable () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 16.dp),
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color.White, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun NoteCard(icon: ImageVector, title: String, initial: String, placeholder: String, onCommit: (String) -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.06f)).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, tint = TrackstarAccent, modifier = Modifier.size(15.dp))
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
        NotesField(initial, placeholder, minLines = 1, maxLines = 6, onCommit = onCommit)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartDateRow(dateStr: String, onChange: (String) -> Unit) {
    val date = remember(dateStr) { runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: LocalDate.now() }
    var showPicker by remember { mutableStateOf(false) }
    ProfileRow(Icons.Filled.CalendarMonth, "Started") {
        Text(
            date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color.White,
            modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).clickable { showPicker = true }.padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
    if (showPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneId.of("UTC")).toLocalDate().toString()) }
                    showPicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun FitnessLevelRow(current: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ProfileRow(Icons.Filled.BarChart, "Fitness level") {
        Box {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.clip(CircleShape).clickable { expanded = true }.padding(horizontal = 6.dp, vertical = 6.dp),
            ) {
                Text(tr(current.ifBlank { "Beginner" }), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.75f))
                Icon(Icons.Filled.UnfoldMore, contentDescription = null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(15.dp))
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                shape = RoundedCornerShape(14.dp),
                containerColor = Color(0xFF20202C),
                shadowElevation = 14.dp,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
            ) {
                FitnessLevels.forEach { level ->
                    val selected = level.equals(current.ifBlank { "Beginner" }, ignoreCase = true)
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.width(150.dp)) {
                                Text(level, fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = Color.White)
                                Spacer(modifier = Modifier.weight(1f))
                                if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = Color(0xFF34C759), modifier = Modifier.size(16.dp))
                            }
                        },
                        onClick = { onSelect(level); expanded = false },
                    )
                }
            }
        }
    }
}

// − value + in one capsule, like iOS.
@Composable
private fun Stepper(value: Int, onDecrement: () -> Unit, onIncrement: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(32.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxHeight().width(36.dp).clickable(enabled = value > 1, onClick = onDecrement)) {
            Icon(Icons.Filled.Remove, contentDescription = "Decrease", tint = Color.White.copy(alpha = if (value > 1) 1f else 0.3f), modifier = Modifier.size(15.dp))
        }
        Text("$value", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.width(22.dp))
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxHeight().width(36.dp).clickable(enabled = value < 7, onClick = onIncrement)) {
            Icon(Icons.Filled.Add, contentDescription = "Increase", tint = Color.White.copy(alpha = if (value < 7) 1f else 0.3f), modifier = Modifier.size(15.dp))
        }
    }
}

@Composable
private fun Divider() {
    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
}

// Commits on focus loss (avoids a POST per keystroke), like the plan's session-title field.
// minLines gives the multi-line min height iOS uses (goals/notes 3, injuries 2).
@Composable
private fun NotesField(initial: String, placeholder: String, minLines: Int, maxLines: Int, onCommit: (String) -> Unit) {
    var text by remember(initial) { mutableStateOf(initial) }
    BasicTextField(
        value = text,
        onValueChange = { text = it },
        textStyle = TextStyle(color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp),
        cursorBrush = SolidColor(TrackstarAccent),
        minLines = minLines,
        maxLines = maxLines,
        modifier = Modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused && text != initial) onCommit(text) },
        decorationBox = { inner ->
            Box {
                if (text.isEmpty()) Text(placeholder, color = Color.White.copy(alpha = 0.35f), fontSize = 15.sp)
                inner()
            }
        },
    )
}

/** Debug only: the coach's view of a sample athlete, for screenshots (MainActivity activityDemo=athleteProfile). */
@Composable
fun AthleteProfileDemo(shared: Boolean) {
    val vm = androidx.lifecycle.viewmodel.compose.viewModel { AthleteDetailViewModel("demo-athlete") }
    androidx.compose.runtime.LaunchedEffect(shared) {
        vm.showDemo(com.vasilisneo.trackstar.data.api.ProfileResponse(
            id = "demo-athlete", email = "anna.k@example.com", firstName = "Anna", lastName = "Kyriakou", age = 29,
            role = "athlete", gender = "female", height = 168.0, weight = 61.5, targetWeight = 58.0, country = "Cyprus",
            coachName = null, coachingSince = "2026-03-02", shareProfileWithCoach = shared,
        ))
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF0D0D17)).statusBarsPadding()) {
        AthleteProfileTab(viewModel = vm)
    }
}


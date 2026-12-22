package com.vasilisneo.trackstar.ui.screens.main.workout

// Bottom sheet to log a set's actual performance. Mirrors iOS's LogSetSheet.swift closely: the
// theme background, a big reps stepper (circular -/+ buttons either side of a large monospaced
// count), a labeled weight/duration/distance row, and a green "Log Set" pill + "Cancel" text
// button. Native Android bottom sheet container (ModalBottomSheet), not a literal SwiftUI sheet.

import com.vasilisneo.trackstar.ui.i18n.trf
import androidx.compose.animation.animateContentSize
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
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.vasilisneo.trackstar.ui.components.TrackstarBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.layout.widthIn
import com.vasilisneo.trackstar.ui.i18n.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vasilisneo.trackstar.data.api.ExerciseSet
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.theme.trackstarBackground
import com.vasilisneo.trackstar.ui.components.EndCursorTextField
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding

private val RowBackground = Color.White.copy(alpha = 0.07f)
private val CompletedGreen = Color(0xFF34C759)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogSetSheet(
    exerciseName: String,
    set: ExerciseSet,
    /** What was logged, when correcting a logged set; null logs the planned values. */
    initial: LoggedSet? = null,
    /** The set's note so far, when correcting a logged set. */
    initialNote: String = "",
    onLog: (reps: Int?, weight: String?, durationText: String?, distanceText: String?, note: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    val isDuration = set.frequencyValue?.duration != null
    val isDistance = set.frequencyValue?.distance != null

    val freq = initial?.frequencyValue ?: set.frequencyValue
    val res = initial?.resistanceValue ?: set.resistanceValue
    var repCount by remember { mutableStateOf(freq?.reps ?: 0) }
    var weightText by remember { mutableStateOf(res?.weight ?: "") }
    var durationText by remember { mutableStateOf(freq?.duration ?: "") }
    var distanceText by remember { mutableStateOf(freq?.distance ?: "") }
    var note by remember { mutableStateOf(initialNote) }

    TrackstarBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // The theme's background, like the session screen behind it.
        containerColor = Color.Transparent,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .trackstarBackground()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
        ) {
            Box(
                modifier = Modifier.padding(top = 12.dp, bottom = 20.dp).size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.2f)).align(Alignment.CenterHorizontally)
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(bottom = 28.dp)) {
                Text("Set", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(modifier = Modifier.padding(top = 4.dp))
                Text(trf("Planned: %s", set.repsOrDurationText()), fontSize = 13.sp, color = Color.White.copy(alpha = 0.4f))
            }

            Column(horizontalAlignment = Alignment.Start, modifier = Modifier.fillMaxWidth()) {
                when {
                    isDuration -> LabeledTextField("Duration", durationText, { durationText = it }, "e.g. 30s")
                    isDistance -> LabeledTextField("Distance", distanceText, { distanceText = it }, "e.g. 400m")
                    else -> RepStepper(repCount, onDecrement = { if (repCount > 0) repCount-- }, onIncrement = { repCount++ })
                }

                Spacer(modifier = Modifier.padding(top = 12.dp))

                if (!isDuration && !isDistance) {
                    LabeledTextField("Weight (kg)", weightText, { weightText = it }, "0", KeyboardType.Decimal)
                    Spacer(modifier = Modifier.padding(top = 12.dp))
                }

                LogNoteField(note) { note = it }
            }

            Spacer(modifier = Modifier.padding(top = 24.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(50))
                    .background(CompletedGreen)
                    .clickable {
                        when {
                            isDuration -> onLog(null, null, durationText, null, note)
                            isDistance -> onLog(null, null, null, distanceText, note)
                            else -> onLog(repCount, weightText.ifBlank { null }, null, null, note)
                        }
                    }
            ) {
                Text("Log Set", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            }

            Spacer(modifier = Modifier.padding(top = 12.dp))

            Text(
                "Cancel",
                fontSize = 15.sp,
                color = Color.White.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth().clickable(onClick = onDismiss).padding(vertical = 4.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )

            Spacer(modifier = Modifier.padding(bottom = 24.dp))
        }
    }
}

@Composable
private fun RepStepper(count: Int, onDecrement: () -> Unit, onIncrement: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(RowBackground)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Text("Reps", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.55f))
        Spacer(modifier = Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(
                modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).clickable(onClick = onDecrement),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Remove, contentDescription = "Decrease", tint = Color.White, modifier = Modifier.size(17.dp))
            }
            Text(
                "$count",
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Box(
                modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).clickable(onClick = onIncrement),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Increase", tint = Color.White, modifier = Modifier.size(17.dp))
            }
        }
    }
}

/** "Note" row — an optional free-text note saved with the set, with the "Share with coach" tick
 *  once something's typed (iOS: LogSetSheet.noteField). */
@Composable
internal fun LogNoteField(note: String, onNoteChange: (String) -> Unit) {
    val canShare = com.vasilisneo.trackstar.ui.screens.main.chat.canShareWithCoach()
    Column(
        horizontalAlignment = Alignment.End,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(RowBackground)
            .padding(start = 20.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .animateContentSize()
    ) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("Note", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.55f))
        Spacer(modifier = Modifier.weight(1f))
        OutlinedTextField(
            value = note,
            onValueChange = onNoteChange,
            placeholder = {
                Text("Optional note…", color = Color.White.copy(alpha = 0.3f), fontSize = 15.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.fillMaxWidth())
            },
            maxLines = 3,
            textStyle = androidx.compose.ui.text.TextStyle(
                fontSize = 15.sp, color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.End,
            ),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences,
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent,
                cursorColor = TrackstarAccent,
            ),
            modifier = Modifier.widthIn(max = 240.dp),
        )
    }
    // Ticked when logged: the note goes to the coach chat when the workout is saved.
    if (canShare && note.isNotBlank()) {
        com.vasilisneo.trackstar.ui.screens.main.chat.ShareWithCoachCheckbox(
            Modifier.padding(end = 16.dp, top = 2.dp, bottom = 10.dp))
    }
    }
}

@Composable
private fun LabeledTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(RowBackground)
            .padding(horizontal = 20.dp, vertical = 4.dp)
    ) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.55f))
        Spacer(modifier = Modifier.weight(1f))
        EndCursorTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, color = Color.White.copy(alpha = 0.3f)) },
            textStyle = androidx.compose.ui.text.TextStyle(
                fontSize = 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace,
                color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.End,
            ),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = keyboardType),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent,
                cursorColor = TrackstarAccent,
            ),
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }
}

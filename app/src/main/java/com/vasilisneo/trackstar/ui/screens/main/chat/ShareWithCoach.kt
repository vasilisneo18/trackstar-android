package com.vasilisneo.trackstar.ui.screens.main.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vasilisneo.trackstar.data.chat.ChatStore
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.util.rememberBooleanPref

/**
 * The "Share with coach" tick under a set note or an exercise comment: ticked, the note is copied
 * into the coach chat (the server does it when the comment is sent or the workout saved). One tick
 * per note; it's remembered, so the next note starts the way the last one was left. iOS: NoteSharing.
 */
object NoteSharing {
    const val KEY = "notes.shareWithCoach"
    /** The tick as last left — what a note logged now is shared as. Kept in step by the checkbox. */
    @Volatile var isOn: Boolean = false
}

/** Only an athlete with a coach has anyone to share with. */
@Composable
fun canShareWithCoach(): Boolean {
    val threads by ChatStore.threads.collectAsState()
    return ChatStore.coachThread(threads) != null
}

@Composable
fun ShareWithCoachCheckbox(modifier: Modifier = Modifier) {
    val pref = rememberBooleanPref(NoteSharing.KEY, false)
    SideEffect { NoteSharing.isOn = pref.value }
    val on = pref.value
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null,
        ) { pref.value = !on; NoteSharing.isOn = !on },
    ) {
        Icon(
            if (on) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank, contentDescription = null,
            tint = if (on) Color.White else Color.White.copy(alpha = 0.45f), modifier = Modifier.size(20.dp),
        )
        Text("Share with coach", fontSize = 14.sp, fontWeight = FontWeight.Medium,
            color = Color.White.copy(alpha = if (on) 0.9f else 0.55f))
    }
}

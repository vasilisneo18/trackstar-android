package com.vasilisneo.trackstar.wear.ui

// A question with a few answers over the screen (watchOS's confirmationDialog): a title, an
// optional message, and a button per choice; Back or Cancel closes it.

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Text

data class Choice(val title: String, val destructive: Boolean = false, val action: () -> Unit)

@Composable
fun ChoiceDialog(visible: Boolean, title: String, message: String? = null, choices: List<Choice>, onDismiss: () -> Unit) {
    if (!visible) return
    BackHandler(onBack = onDismiss)
    Box(Modifier.fillMaxSize().background(Color(0xF2000000)).clickable(enabled = true, onClick = {})) {
        ScalingLazyColumn(
            state = rememberScalingLazyListState(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 30.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp))
            }
            if (message != null) item {
                Text(message, fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f), textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp))
            }
            choices.forEach { choice ->
                item {
                    DialogButton(choice.title, if (choice.destructive) Color(0xFFFF453A) else Color.White) {
                        onDismiss(); choice.action()
                    }
                }
            }
            item { DialogButton("Cancel", Color.White.copy(alpha = 0.8f), onClick = onDismiss) }
        }
    }
}

@Composable
private fun DialogButton(title: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).height(44.dp).clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(title, color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
}

package com.vasilisneo.trackstar.data.auth

// Before a log-in that would log out another device (an account keeps up to three logged in), ask
// which one. Asked from AuthRepository, so every way of logging in (email, Google) gets it; Host
// shows it above everything. iOS: DeviceLimitPrompt.

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PhoneIphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vasilisneo.trackstar.data.api.SignedInDevice
import com.vasilisneo.trackstar.ui.components.TrackstarBottomSheet
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import kotlinx.coroutines.CompletableDeferred

object DeviceLimitPrompt {
    /** What was chosen: a device to log out, or (an older server sends no list) the oldest. */
    sealed interface Choice {
        data class Device(val sessionId: String) : Choice
        data object Oldest : Choice
    }

    private class Pending(val devices: List<SignedInDevice>, val answer: CompletableDeferred<Choice?>)
    private var pending by mutableStateOf<Pending?>(null)

    /** The device to log out, or null when they cancel. */
    suspend fun choose(devices: List<SignedInDevice>): Choice? {
        val deferred = CompletableDeferred<Choice?>()
        pending = Pending(devices, deferred)
        return try { deferred.await() } finally { pending = null }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun Host() {
        val p = pending ?: return
        if (p.devices.isEmpty()) {
            AlertDialog(
                onDismissRequest = { p.answer.complete(null) },
                containerColor = Color(0xFF1A1A26),
                title = { Text(tr("Log out another device?"), color = Color.White) },
                text = {
                    Text(tr("You're logged in on 3 devices. Logging in here logs out the one you logged in on longest ago."),
                        color = Color.White.copy(alpha = 0.7f))
                },
                confirmButton = { TextButton(onClick = { p.answer.complete(Choice.Oldest) }) { Text(tr("Log In"), color = Color.White) } },
                dismissButton = { TextButton(onClick = { p.answer.complete(null) }) { Text(tr("Cancel"), color = Color.White.copy(alpha = 0.7f)) } },
            )
            return
        }
        // "You're logged in on 3 devices": the devices, each with Log out; choosing one logs in here.
        TrackstarBottomSheet(onDismissRequest = { p.answer.complete(null) },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color(0xFF12121C)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp)
                .navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(tr("Log out a device"), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(tr("You're logged in on 3 devices. Choose one to log out to log in here."), fontSize = 14.sp,
                    color = Color.White.copy(alpha = 0.6f))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                    p.devices.forEach { d ->
                        SignedInDeviceRow(d) {
                            Text(tr("Log out"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                                modifier = Modifier.clip(CircleShape).background(Color(0xFFFF453A).copy(alpha = 0.8f))
                                    .clickable { p.answer.complete(Choice.Device(d.id)) }.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { p.answer.complete(null) }.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center) {
                    Text(tr("Cancel"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.7f))
                }
            }
        }
    }
}

/** A logged-in device: its name, and when it was last used. */
@Composable
fun SignedInDeviceRow(device: SignedInDevice, trailing: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.06f)).padding(12.dp)) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
            Icon(device.icon, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(device.displayName, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Text(if (device.current == true) tr("This device")
                else trf("Last active %1\$s", android.text.format.DateUtils.getRelativeTimeSpanString(
                    device.lastActiveAt, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS).toString()),
                fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
        }
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}

private val SignedInDevice.icon: ImageVector
    get() = when (platform) {
        "ios" -> Icons.Filled.PhoneIphone
        "android" -> Icons.Filled.PhoneAndroid
        else -> Icons.Filled.Computer
    }

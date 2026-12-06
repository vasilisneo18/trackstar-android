package com.vasilisneo.trackstar.ui.screens.main.settings

// Settings › Devices: where this account is logged in (up to three devices), with Log out on each of
// the others. iOS: DevicesView.swift.

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text as RawText
import com.vasilisneo.trackstar.data.api.NetworkClient
import com.vasilisneo.trackstar.data.api.SignedInDevice
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.auth.DeviceIdentity
import com.vasilisneo.trackstar.data.auth.SignedInDeviceRow
import com.vasilisneo.trackstar.data.auth.apiCall
import com.vasilisneo.trackstar.ui.components.SettingsScaffold
import com.vasilisneo.trackstar.ui.components.loadingShimmer
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.trf
import kotlinx.coroutines.launch

@Composable
fun DevicesScreen(onBackClick: () -> Unit = {}) {
    var devices by remember { mutableStateOf<List<SignedInDevice>?>(null) }
    var loggingOut by remember { mutableStateOf<SignedInDevice?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    suspend fun load() {
        when (val r = apiCall { NetworkClient.profileApi.devices(DeviceIdentity.id) }) {
            is ApiResult.Success -> devices = r.data
            is ApiResult.Error -> { if (devices == null) devices = emptyList(); error = r.message }
        }
    }
    LaunchedEffect(Unit) { load() }

    com.vasilisneo.trackstar.ui.components.LogoPullToRefreshBox(isRefreshing = refreshing, onRefresh = {
        refreshing = true
        scope.launch { load(); refreshing = false }
    }) {
    SettingsScaffold(title = "Devices", subtitle = "You can be logged in on up to 3 devices.", onBack = onBackClick) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val list = devices
            if (list == null) repeat(2) { Box(Modifier.fillMaxWidth().height(64.dp).loadingShimmer(true, 16.dp)) }
            else list.forEach { d ->
                SignedInDeviceRow(d) {
                    if (d.current != true) Text("Log out", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFFF453A),
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { loggingOut = d }.padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
        }
    }
    }

    loggingOut?.let { d ->
        AlertDialog(
            onDismissRequest = { loggingOut = null },
            containerColor = Color(0xFF1A1A26),
            title = { RawText(trf("Log out %1\$s?", d.displayName), color = Color.White) },
            text = { Text("It will need to log in again.", color = Color.White.copy(alpha = 0.7f)) },
            confirmButton = {
                TextButton(onClick = {
                    loggingOut = null
                    scope.launch {
                        when (val r = apiCall { NetworkClient.profileApi.signOutDevice(d.id) }) {
                            is ApiResult.Success -> devices = devices?.filterNot { it.id == d.id }
                            is ApiResult.Error -> error = r.message
                        }
                    }
                }) { Text("Log out", color = Color(0xFFFF453A)) }
            },
            dismissButton = { TextButton(onClick = { loggingOut = null }) { Text("Cancel", color = Color.White) } },
        )
    }
    error?.let { message ->
        AlertDialog(
            onDismissRequest = { error = null },
            containerColor = Color(0xFF1A1A26),
            title = { Text("Something went wrong", color = Color.White) },
            text = { RawText(message, color = Color.White.copy(alpha = 0.7f)) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK", color = Color.White) } },
        )
    }
}

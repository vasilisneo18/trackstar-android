package com.vasilisneo.trackstar.ui.screens.main.coach

// Session booking for coaches: the widget on the coach tab, the setup it opens (your business,
// booking rules, client notifications), and the same settings afterwards. iOS: BookingSetupView.

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.vasilisneo.trackstar.data.api.BookingProfile
import com.vasilisneo.trackstar.data.api.BookingProfileUpdate
import com.vasilisneo.trackstar.data.api.SlotResponse
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.community.CommunityStore
import com.vasilisneo.trackstar.data.workout.BookingRepository
import com.vasilisneo.trackstar.ui.components.AuthTextField
import com.vasilisneo.trackstar.ui.components.GlassCircleIconButton
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.screens.main.community.MenuItem
import com.vasilisneo.trackstar.ui.screens.main.community.TrackstarMenu
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.theme.trackstarBackground
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import androidx.compose.material3.Text as RawText

// MARK: - Store

/** The signed-in coach's booking setup, shared by the widget, the setup and the settings. */
object BookingProfileStore {
    private val repo = BookingRepository()
    private val _profile = MutableStateFlow<BookingProfile?>(null)
    val profile: StateFlow<BookingProfile?> = _profile
    private val _loadFailed = MutableStateFlow(false)
    val loadFailed: StateFlow<Boolean> = _loadFailed

    suspend fun load() {
        when (val r = repo.bookingProfile()) {
            is ApiResult.Success -> { _profile.value = r.data; _loadFailed.value = false }
            is ApiResult.Error -> _loadFailed.value = _profile.value == null
        }
    }

    /** Saves a change; returns an error message, or null when it saved. */
    suspend fun save(update: BookingProfileUpdate): String? =
        when (val r = repo.saveBookingProfile(update)) {
            is ApiResult.Success -> { _profile.value = r.data; null }
            is ApiResult.Error -> r.message.ifBlank { tr("Couldn't save. Try again.") }
        }

    fun reset() { _profile.value = null; _loadFailed.value = false }
}

/** The choices the setup offers (the server rounds anything else to these). */
internal object BookingRules {
    val bookAheadDays = listOf(7, 14, 28, 56, 0)
    val cancelCutoffHours = listOf(0, 2, 6, 12, 24, 48)

    fun aheadLabel(days: Int): String = when (days) {
        0 -> tr("No limit")
        7 -> tr("1 week")
        else -> com.vasilisneo.trackstar.ui.i18n.trf("%s weeks", days / 7)
    }

    fun cutoffLabel(hours: Int): String =
        if (hours == 0) tr("Any time") else com.vasilisneo.trackstar.ui.i18n.trf("%s hours before", hours)
}

// MARK: - Draft

/** What the setup and the settings edit before saving. */
internal data class BookingDraft(
    val businessName: String = "",
    val gymName: String = "",
    val address: String = "",
    val logo: Uri? = null,
    val logoUrl: String? = null,
    val removeLogo: Boolean = false,
    val bookAheadDays: Int = 28,
    val cancelCutoffHours: Int = 0,
    val notifyNewSlots: Boolean = true,
    val notifySpotOpen: Boolean = true,
) {
    val hasName: Boolean get() = businessName.isNotBlank()
    val showsLogo: Boolean get() = logo != null || (logoUrl != null && !removeLogo)

    /** The update to send, uploading a new logo first. */
    suspend fun update(): BookingProfileUpdate {
        val logoId = logo?.let { CommunityStore.upload(it, maxSide = 800).id }
        return BookingProfileUpdate(
            businessName = businessName, gymName = gymName, address = address,
            logoId = logoId, removeLogo = if (logoId == null && removeLogo) true else null,
            bookAheadDays = bookAheadDays, cancelCutoffHours = cancelCutoffHours,
            notifyNewSlots = notifyNewSlots, notifySpotOpen = notifySpotOpen,
        )
    }

    companion object {
        fun from(p: BookingProfile?) = BookingDraft(
            businessName = p?.businessName.orEmpty(), gymName = p?.gymName.orEmpty(), address = p?.address.orEmpty(),
            logoUrl = p?.logoUrl, bookAheadDays = p?.bookAheadDays ?: 28, cancelCutoffHours = p?.cancelCutoffHours ?: 0,
            notifyNewSlots = p?.notifyNewSlots ?: true, notifySpotOpen = p?.notifySpotOpen ?: true,
        )
    }
}

// MARK: - Widget

/** Not set up: an invitation to set it up. Set up: the business, the next booked session and
 *  this week's numbers; tapping opens the schedule. Off: a way back on. Long-press: schedule /
 *  settings. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SessionBookingWidget(
    profile: BookingProfile?,
    loadFailed: Boolean,
    next: SlotResponse?,
    bookedToday: Int,
    openSpotsThisWeek: Int,
    onSetUp: () -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.06f))
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() }, indication = null,
                    onClick = {
                        when {
                            profile?.setUp != true -> onSetUp()
                            profile.enabled == false -> onOpenSettings()
                            else -> onOpenSchedule()
                        }
                    },
                    onLongClick = if (profile?.setUp == true) ({ haptic.performHapticFeedback(HapticFeedbackType.LongPress); menu = true }) else null,
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when {
                profile == null && !loadFailed -> WidgetSkeleton()
                profile?.setUp != true -> SetUpCard()
                else -> LiveCard(profile, next, bookedToday, openSpotsThisWeek)
            }
        }
        TrackstarMenu(expanded = menu, onDismissRequest = { menu = false }) {
            MenuItem("Open schedule", Icons.Filled.CalendarMonth) { menu = false; onOpenSchedule() }
            MenuItem("Booking settings", Icons.Filled.Settings) { menu = false; onOpenSettings() }
        }
    }
}

@Composable
private fun WidgetSkeleton() {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(60.dp)) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.07f)))
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(140.dp, 14.dp).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.07f)))
            Box(Modifier.size(200.dp, 11.dp).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.05f)))
        }
    }
}

@Composable
private fun SetUpCard() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.EventAvailable, null, tint = TrackstarAccent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Session booking", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Let your clients book sessions and classes with you.", fontSize = 13.sp, color = Color.White.copy(alpha = 0.55f))
        }
    }
    Box(Modifier.fillMaxWidth().height(44.dp).clip(CircleShape).background(TrackstarAccent), contentAlignment = Alignment.Center) {
        Text("Set up", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

@Composable
private fun LiveCard(p: BookingProfile, next: SlotResponse?, bookedToday: Int, openSpots: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BookingLogo(p.logoUrl, 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            RawText(p.displayName.ifEmpty { tr("Session booking") }, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            val gym = p.gymName.orEmpty()
            if (gym.isNotEmpty()) RawText(gym, fontSize = 13.sp, color = Color.White.copy(alpha = 0.55f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            else Text("Session booking", fontSize = 13.sp, color = Color.White.copy(alpha = 0.55f))
        }
        Spacer(Modifier.width(8.dp))
        if (p.enabled == false) {
            Text("Off", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).padding(horizontal = 10.dp, vertical = 5.dp))
        } else {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(20.dp))
        }
    }
    if (p.enabled == false) {
        Text("Booking is off. Your clients can't see or book your sessions. Tap to turn it back on.",
            fontSize = 13.sp, color = Color.White.copy(alpha = 0.55f))
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("NEXT BOOKED", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, color = Color.White.copy(alpha = 0.4f))
        if (next != null) {
            RawText("${relativeDay(next.date)} · ${next.startTime}", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            val who = next.attendees.orEmpty().mapNotNull { it.name?.takeIf { n -> n.isNotBlank() } }
            val parts = listOfNotNull(next.title?.takeIf { it.isNotBlank() } ?: tr("Session"),
                when (who.size) { 0 -> null; 1 -> com.vasilisneo.trackstar.ui.i18n.trf("with %s", who[0]); else -> com.vasilisneo.trackstar.ui.i18n.trf("%s booked", who.size) })
            RawText(parts.joinToString(" · "), fontSize = 13.sp, color = Color.White.copy(alpha = 0.55f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            Text("Nothing booked yet", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.8f))
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stat("$bookedToday", "booked today", Modifier.weight(1f))
        Stat("$openSpots", "open spots this week", Modifier.weight(1f))
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.05f)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        RawText(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(label, fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
    }
}

private fun relativeDay(iso: String): String {
    val d = runCatching { java.time.LocalDate.parse(iso) }.getOrNull() ?: return iso
    val today = java.time.LocalDate.now()
    return when (d) {
        today -> tr("Today")
        today.plusDays(1) -> tr("Tomorrow")
        else -> d.format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM", java.util.Locale.getDefault()))
    }
}

/** The coach's logo in a circle, or a calendar mark when there isn't one. */
@Composable
fun BookingLogo(url: String?, size: Dp, local: Uri? = null) {
    Box(Modifier.size(size).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.EventAvailable, null, tint = TrackstarAccent, modifier = Modifier.size(size * 0.45f))
        val model: Any? = local ?: url?.takeIf { it.isNotBlank() }
        if (model != null) AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

// MARK: - Setup

/** Three steps after a short intro; finishing switches booking on, then the coach goes on to add sessions. */
@Composable
fun BookingSetupScreen(coachName: String, onClose: () -> Unit, onFinished: () -> Unit) {
    val profile by BookingProfileStore.profile.collectAsState()
    var step by remember { mutableIntStateOf(0) }
    var draft by remember {
        mutableStateOf(BookingDraft.from(profile).let { if (it.hasName) it else it.copy(businessName = coachName) })
    }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val steps = 3

    Dialog(onDismissRequest = { if (!saving) { if (step == 0) onClose() else step-- } },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().trackstarBackground()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 16.dp)) {
                    GlassCircleIconButton(onClick = { if (step == 0) onClose() else step-- },
                        icon = if (step == 0) Icons.Filled.Close else Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = if (step == 0) "Close" else "Back")
                    if (step > 0) {
                        Spacer(Modifier.width(12.dp))
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            (1..steps).forEach { i ->
                                val c by animateColorAsState(if (i <= step) TrackstarAccent else Color.White.copy(alpha = 0.15f), label = "step")
                                Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(c))
                            }
                        }
                    }
                }
                AnimatedContent(targetState = step, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "setup",
                    modifier = Modifier.weight(1f)) { s ->
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        when (s) {
                            0 -> Intro()
                            1 -> { StepTitle("Your business", "This is what your clients see when they book.")
                                   BusinessFields(draft) { draft = it } }
                            2 -> { StepTitle("Booking rules", "You can change these any time.")
                                   RulesFields(draft) { draft = it } }
                            else -> { StepTitle("Notify your clients", "Clients can still turn these off for themselves.")
                                      NotifyFields(draft) { draft = it }
                                      error?.let { RawText(it, fontSize = 13.sp, color = Color(0xFFFF6B6B)) } }
                        }
                    }
                }
                val enabled = (step != 1 || draft.hasName) && !saving
                Box(
                    Modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp).fillMaxWidth().height(54.dp).clip(CircleShape)
                        .background(Color.White).alpha(if (step != 1 || draft.hasName) 1f else 0.4f)
                        .clickable(enabled = enabled) {
                            if (step < steps) step++ else {
                                saving = true; error = null
                                scope.launch {
                                    val err = runCatching { BookingProfileStore.save(draft.update().copy(setUp = true)) }
                                        .getOrElse { it.message ?: tr("Couldn't save. Try again.") }
                                    saving = false
                                    if (err == null) onFinished() else error = err
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (saving) CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    else Text(when { step == 0 -> "Set it up"; step < steps -> "Next"; else -> "Start taking bookings" },
                        fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.Black)
                }
            }
        }
    }
}

@Composable
private fun Intro() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.EventAvailable, null, tint = TrackstarAccent, modifier = Modifier.size(28.dp))
        }
        Text("Session booking", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text("Let your clients book one-on-one sessions and group classes with you, right in the app.",
            fontSize = 16.sp, color = Color.White.copy(alpha = 0.6f))
    }
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        IntroStep(Icons.Filled.Storefront, "Your business", "Your name, gym and logo, so clients know who they're booking with.")
        IntroStep(Icons.Filled.Schedule, "Your rules", "How far ahead clients can book, and how late they can cancel.")
        IntroStep(Icons.Filled.NotificationsActive, "Your clients hear about it", "They're told when you add sessions and when a full one frees a spot.")
        IntroStep(Icons.Filled.CalendarMonth, "Then add your sessions", "Open times in your schedule: 1 place for one-on-one, more for a class.")
    }
}

@Composable
private fun IntroStep(icon: ImageVector, title: String, detail: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = TrackstarAccent, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(detail, fontSize = 13.sp, color = Color.White.copy(alpha = 0.55f))
        }
    }
}

@Composable
private fun StepTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(subtitle, fontSize = 15.sp, color = Color.White.copy(alpha = 0.55f))
    }
}

// MARK: - Settings

/** The same choices as the setup in one page, plus switching booking off. */
@Composable
fun BookingSettingsScreen(onClose: () -> Unit) {
    val profile by BookingProfileStore.profile.collectAsState()
    val original = remember { BookingDraft.from(profile) }
    var draft by remember { mutableStateOf(original) }
    var enabled by remember { mutableStateOf(profile?.enabled != false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val canSave = draft != original && draft.hasName && !saving

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().trackstarBackground()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 16.dp)) {
                    GlassCircleIconButton(onClick = onClose, icon = Icons.Filled.Close, contentDescription = "Close")
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.height(38.dp).clip(CircleShape).background(TrackstarAccent).alpha(if (canSave || saving) 1f else 0.4f)
                        .clickable(enabled = canSave) {
                            saving = true; error = null
                            scope.launch {
                                val err = runCatching { BookingProfileStore.save(draft.update()) }.getOrElse { it.message ?: tr("Couldn't save. Try again.") }
                                saving = false
                                if (err == null) onClose() else error = err
                            }
                        }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                        if (saving) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        else Text("Save", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(28.dp)) {
                    Text("Booking settings", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Row(verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.06f)).padding(16.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Session booking", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            Text(if (enabled) "Your clients can book your sessions." else "Off: clients can't see or book your sessions.",
                                fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
                        }
                        AccentSwitch(enabled) { on ->
                            enabled = on
                            scope.launch { BookingProfileStore.save(BookingProfileUpdate(enabled = on))?.let { enabled = !on; error = it } }
                        }
                    }
                    Section("Your business") { BusinessFields(draft) { draft = it } }
                    Section("Booking rules") { RulesFields(draft) { draft = it } }
                    Section("Notify your clients") { NotifyFields(draft) { draft = it } }
                    error?.let { RawText(it, fontSize = 13.sp, color = Color(0xFFFF6B6B)) }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
        content()
    }
}

// MARK: - Fields

/** Logo, business name, gym and address. */
@Composable
private fun BusinessFields(draft: BookingDraft, onChange: (BookingDraft) -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onChange(draft.copy(logo = uri, removeLogo = false))
    }
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(84.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f))
                .clickable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                contentAlignment = Alignment.Center) {
                if (draft.showsLogo) {
                    AsyncImage(model = draft.logo ?: draft.logoUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(Icons.Filled.AddPhotoAlternate, null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(26.dp))
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Logo or photo", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Text("Your gym's logo, or a photo of you.", fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
                if (draft.showsLogo) {
                    Text("Remove", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFFF6B6B),
                        modifier = Modifier.clickable { onChange(draft.copy(logo = null, removeLogo = true)) })
                }
            }
        }
        Field("Business name", "e.g. Maria Fitness Coaching", draft.businessName) { onChange(draft.copy(businessName = it)) }
        Field("Gym or studio (optional)", "e.g. Iron Gym Nicosia", draft.gymName) { onChange(draft.copy(gymName = it)) }
        Field("Address (optional)", "Where your sessions happen", draft.address) { onChange(draft.copy(address = it)) }
    }
}

@Composable
private fun Field(label: String, placeholder: String, value: String, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.6f))
        AuthTextField(value = value, onValueChange = onChange, placeholder = tr(placeholder),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next))
    }
}

/** How far ahead clients can book, and how late they can cancel. */
@Composable
private fun RulesFields(draft: BookingDraft, onChange: (BookingDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Choice("How far ahead can clients book?", "Sessions further out stay hidden until then.",
            BookingRules.bookAheadDays, draft.bookAheadDays, BookingRules::aheadLabel) { onChange(draft.copy(bookAheadDays = it)) }
        Choice("Until when can clients cancel?", "Closer to the start, they'll need to message you.",
            BookingRules.cancelCutoffHours, draft.cancelCutoffHours, BookingRules::cutoffLabel) { onChange(draft.copy(cancelCutoffHours = it)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choice(title: String, detail: String, options: List<Int>, selected: Int, label: (Int) -> String, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(detail, fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { o ->
                val on = o == selected
                RawText(label(o), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    color = if (on) Color.White else Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.clip(CircleShape).background(if (on) TrackstarAccent else Color.White.copy(alpha = 0.08f))
                        .clickable { onSelect(o) }.padding(horizontal = 14.dp, vertical = 9.dp))
            }
        }
    }
}

/** The two client alerts. */
@Composable
private fun NotifyFields(draft: BookingDraft, onChange: (BookingDraft) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.06f))) {
        ToggleRow("New sessions", "When you add sessions they can book.", draft.notifyNewSlots) { onChange(draft.copy(notifyNewSlots = it)) }
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(start = 16.dp))
        ToggleRow("A spot opens up", "When someone cancels a full session.", draft.notifySpotOpen) { onChange(draft.copy(notifySpotOpen = it)) }
    }
}

@Composable
private fun ToggleRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(detail, fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
        }
        AccentSwitch(checked, onChange)
    }
}

@Composable
private fun AccentSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(
        checkedThumbColor = Color.White, checkedTrackColor = TrackstarAccent, checkedBorderColor = Color.Transparent,
        uncheckedThumbColor = Color.White.copy(alpha = 0.8f), uncheckedTrackColor = Color.White.copy(alpha = 0.12f),
        uncheckedBorderColor = Color.Transparent,
    ))
}

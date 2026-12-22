package com.vasilisneo.trackstar.ui.screens.main.chat

// The coach chat. ChatInboxScreen lists my conversations (a coach's athletes; my coach); ChatScreen
// is one conversation. Copied exercise comments and set notes show the exercise or set they're
// about on top of the bubble; an exercise opens its comments. iOS: Chat/ChatViews.swift.

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text as RawText
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.auth.AuthTokenHolder
import com.vasilisneo.trackstar.data.auth.TokenStore
import com.vasilisneo.trackstar.data.chat.ChatMessage
import com.vasilisneo.trackstar.data.chat.ChatRef
import com.vasilisneo.trackstar.data.chat.ChatStore
import com.vasilisneo.trackstar.data.chat.ChatThread
import com.vasilisneo.trackstar.ui.components.GlassCircleIconButton
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.screens.main.activity.FullScreenDialog
import com.vasilisneo.trackstar.ui.screens.main.activity.LocalBarInsets
import com.vasilisneo.trackstar.ui.screens.main.community.UserAvatar
import com.vasilisneo.trackstar.ui.screens.main.plan.ExerciseCommentsSheet
import com.vasilisneo.trackstar.ui.screens.main.tests.TestTopBar
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.theme.trackstarBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

private val CardFill = Color.White.copy(alpha = 0.06f)

// MARK: - Nav-bar button

/** The nav-bar chat button: a glass bubble with the unread count on its corner. */
@Composable
fun ChatNavButton(unread: Int, onClick: () -> Unit) {
    Box {
        GlassCircleIconButton(onClick = onClick, icon = Icons.Filled.Forum, contentDescription = tr("Messages"))
        if (unread > 0) UnreadBadge(unread, Color(0xFFFF3B30), Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-4).dp))
    }
}

@Composable
private fun UnreadBadge(count: Int, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.heightIn(min = 20.dp).widthIn(min = 20.dp).clip(CircleShape).background(color).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center) {
        RawText(if (count > 99) "99+" else "$count", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

// MARK: - Inbox

@Composable
fun ChatInboxScreen(onClose: () -> Unit) {
    val threads by ChatStore.threads.collectAsState()
    val loaded by ChatStore.loaded.collectAsState()
    var open by remember { mutableStateOf<ChatThread?>(null) }
    LaunchedEffect(open) { if (open == null) ChatStore.refresh() }
    val scroll = rememberScrollState()
    val progress = (scroll.value / with(LocalDensity.current) { 60.dp.toPx() }).coerceIn(0f, 1f)

    FullScreenDialog(onDismissRequest = onClose) {
        Box(Modifier.fillMaxSize().trackstarBackground()) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(top = LocalBarInsets.current.top + 60.dp, bottom = 40.dp)) {
                Column(Modifier.padding(horizontal = 16.dp).alpha(1 - progress)) {
                    Text("Messages", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("Chat with your athletes. Notes they share from workouts show here too.",
                        fontSize = 14.sp, color = Color.White.copy(alpha = 0.45f), modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
                }
                when {
                    threads.isEmpty() && !loaded ->
                        Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color.White.copy(alpha = 0.6f))
                        }
                    threads.isEmpty() ->
                        Column(Modifier.fillMaxWidth().padding(top = 50.dp, start = 32.dp, end = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Filled.Forum, null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(44.dp))
                            Text("No conversations yet", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.7f))
                            Text("Add athletes to your team to chat with them.", fontSize = 13.sp,
                                color = Color.White.copy(alpha = 0.45f), textAlign = TextAlign.Center)
                        }
                    else ->
                        // A plain list: a hairline under the name, none under the picture.
                        Column(Modifier.fillMaxWidth()) {
                            threads.forEachIndexed { i, t ->
                                ThreadRow(t) { open = t }
                                if (i < threads.lastIndex) Box(Modifier.padding(start = 74.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                            }
                        }
                }
            }
            TestTopBar("Messages", progress, onBack = onClose)
        }
    }
    open?.let { t -> ChatScreen(t.userId, t.name, t.avatarUrl, t.isCoach, onClose = { open = null }) }
}

@Composable
private fun ThreadRow(thread: ChatThread, onClick: () -> Unit) {
    val me = AuthTokenHolder.userId
    val last = thread.lastMessage
    val preview = when {
        last == null -> tr("Say hello")
        else -> {
            val text = last.ref?.exerciseName?.let { "$it: ${last.text}" } ?: last.text
            if (last.senderId == me) trf("You: %s", text) else text
        }
    }
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        UserAvatar(thread.avatarUrl, thread.initials, size = 46.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RawText(thread.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (thread.isCoach) {
                    Text("Coach", color = TrackstarAccent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.15f)).padding(horizontal = 6.dp, vertical = 2.dp))
                }
                Spacer(Modifier.weight(1f))
                if (last != null) RawText(ChatFormat.listTime(last.createdAt), fontSize = 12.sp,
                    color = Color.White.copy(alpha = if (thread.unread > 0) 0.8f else 0.4f))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RawText(preview, fontSize = 14.sp, color = Color.White.copy(alpha = if (thread.unread > 0) 0.85f else 0.5f),
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (thread.unread > 0) UnreadBadge(thread.unread, TrackstarAccent)
            }
        }
    }
}

// MARK: - Conversation

/** One conversation. [otherIsCoach]: the other person is my coach (so I'm the athlete). */
@Composable
fun ChatScreen(otherId: String, name: String, avatarUrl: String?, otherIsCoach: Boolean, close: Boolean = false, onClose: () -> Unit) {
    val me = AuthTokenHolder.userId ?: ""
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var hasEarlier by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var sendError by remember { mutableStateOf<String?>(null) }
    var openExercise by remember { mutableStateOf<ChatRef?>(null) }
    var openReport by remember { mutableStateOf<com.vasilisneo.trackstar.data.api.WorkoutSessionResponse?>(null) }
    var reportError by remember { mutableStateOf<String?>(null) }
    var openingReport by remember { mutableStateOf(false) }
    val list = rememberLazyListState()

    /** An exercise comment opens its comments; a set note opens the workout's report — mine, or my
     *  athlete's if they share their history with me. iOS: ChatView.open. */
    fun open(ref: ChatRef) {
        if (!ref.isSet) { openExercise = ref; return }
        val sessionId = ref.sessionId ?: return
        if (openingReport) return
        openingReport = true
        scope.launch {
            val result = if (otherIsCoach) com.vasilisneo.trackstar.data.workout.SessionRepository().getSessions()
                         else com.vasilisneo.trackstar.data.workout.AthleteRepository().getAthleteSessions(otherId)
            when (result) {
                is ApiResult.Success -> {
                    val session = result.data.firstOrNull { it.clientId == sessionId }
                    if (session != null) openReport = session else reportError = tr("This workout was deleted.")
                }
                is ApiResult.Error -> reportError = if (otherIsCoach) tr("Couldn't load the workout. Try again.")
                                                    else trf("%s doesn't share their workout history with you.", name)
            }
            openingReport = false
        }
    }

    suspend fun fetchNew() {
        val since = messages.lastOrNull()?.createdAt ?: 0L
        val r = ChatStore.messages(otherId, after = since) as? ApiResult.Success ?: return
        val fresh = r.data.filter { m -> messages.none { it.id == m.id } }
        if (fresh.isEmpty()) {
            // Read receipts on my own messages change without new ones arriving.
            if (messages.any { it.senderId == me && it.readAt == null }) {
                (ChatStore.messages(otherId) as? ApiResult.Success)?.data?.let { page ->
                    val byId = page.associateBy { it.id }
                    messages = messages.map { byId[it.id] ?: it }
                }
            }
            return
        }
        messages = messages + fresh
        if (fresh.any { it.senderId != me }) ChatStore.markRead(otherId)
    }

    LaunchedEffect(otherId) {
        when (val r = ChatStore.messages(otherId)) {
            is ApiResult.Success -> {
                messages = r.data; hasEarlier = r.data.size >= 50; loaded = true
                ChatStore.markRead(otherId)
            }
            is ApiResult.Error -> loadError = r.message
        }
    }
    // While open, picks up new messages every few seconds; a push fetches at once.
    LaunchedEffect(loaded) {
        if (!loaded) return@LaunchedEffect
        launch { ChatStore.arrived.collect { if (it == otherId) fetchNew() } }
        while (true) { delay(5_000); fetchNew() }
    }
    DisposableEffect(otherId) {
        ChatStore.openConversation = otherId
        onDispose { if (ChatStore.openConversation == otherId) ChatStore.openConversation = null }
    }
    LaunchedEffect(messages.lastOrNull()?.id) {
        if (messages.isNotEmpty()) list.animateScrollToItem(messages.size + 1)
    }

    fun send() {
        val text = draft.trim()
        if (text.isEmpty() || sending) return
        sending = true; sendError = null
        scope.launch {
            when (val r = ChatStore.send(otherId, text)) {
                is ApiResult.Success -> { draft = ""; if (messages.none { it.id == r.data.id }) messages = messages + r.data }
                is ApiResult.Error -> sendError = r.message
            }
            sending = false
        }
    }

    FullScreenDialog(onDismissRequest = onClose) {
        Column(Modifier.fillMaxSize().trackstarBackground().imePadding()) {
            TestTopBar(name, 1f, close = close, onBack = onClose) {
                UserAvatar(avatarUrl, initialsOf(name), size = 36.dp)
            }
            LazyColumn(state = list, modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                item {
                    when {
                        hasEarlier -> Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                            Text("Earlier messages", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.6f),
                                modifier = Modifier.clickable {
                                    val first = messages.firstOrNull() ?: return@clickable
                                    scope.launch {
                                        (ChatStore.messages(otherId, before = first.createdAt) as? ApiResult.Success)?.data?.let { page ->
                                            messages = page.filter { m -> messages.none { it.id == m.id } } + messages
                                            hasEarlier = page.size >= 50
                                        }
                                    }
                                })
                        }
                        !loaded && loadError != null -> RawText(loadError!!, fontSize = 14.sp, color = Color.White.copy(alpha = 0.5f),
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 60.dp))
                        !loaded -> Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color.White.copy(alpha = 0.6f))
                        }
                        messages.isEmpty() -> EmptyConversation(name, avatarUrl, otherIsCoach)
                    }
                }
                val lastMine = messages.lastOrNull { it.senderId == me }?.id
                itemsIndexed(messages, key = { _, m -> m.id }) { i, m ->
                    val prev = messages.getOrNull(i - 1)
                    if (prev == null || ChatFormat.day(prev.createdAt) != ChatFormat.day(m.createdAt)) {
                        RawText(ChatFormat.dayLabel(m.createdAt), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.4f), textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp))
                    }
                    val grouped = prev != null && prev.senderId == m.senderId && m.createdAt - prev.createdAt < 120_000
                    // Their picture beside the last message of a run, like iOS.
                    val next = messages.getOrNull(i + 1)
                    val lastOfRun = next == null || next.senderId != m.senderId || next.createdAt - m.createdAt >= 120_000
                    MessageBubble(m, mine = m.senderId == me, showRead = m.id == lastMine && m.readAt != null,
                        avatarUrl = avatarUrl, initials = initialsOf(name), showAvatar = lastOfRun,
                        modifier = Modifier.padding(top = if (grouped) 3.dp else 10.dp),
                        onOpenRef = { open(it) },
                        onDelete = {
                            messages = messages.filterNot { it.id == m.id }
                            scope.launch { ChatStore.delete(m.id) }
                        })
                }
                item { Spacer(Modifier.height(1.dp)) }
            }
            Composer(draft, onDraft = { draft = it }, sending = sending, error = sendError, onSend = ::send)
        }
    }
    openReport?.let { s ->
        com.vasilisneo.trackstar.ui.screens.main.activity.AppSheet(onDismissRequest = { openReport = null }) {
            com.vasilisneo.trackstar.ui.screens.main.stats.SessionReportScreen(session = s, onClose = { openReport = null })
        }
    }
    reportError?.let { message ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { reportError = null },
            containerColor = Color(0xFF1A1A26),
            text = { RawText(message, color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { reportError = null }) { Text("OK", color = Color.White) }
            },
        )
    }
    openExercise?.let { ref ->
        val tokens = remember { TokenStore(context) }
        ExerciseCommentsSheet(
            exerciseName = ref.exerciseName ?: tr("Exercise"),
            exerciseId = ref.exerciseId ?: "",
            weekIdentifier = ref.weekIdentifier ?: "",
            authorName = listOfNotNull(tokens.firstName, tokens.lastName).joinToString(" "),
            authorRole = if (otherIsCoach) "athlete" else "coach",
            athleteId = if (otherIsCoach) null else otherId,
            onCommentsUpdated = {},
            onDismiss = { openExercise = null },
        )
    }
}

@Composable
private fun EmptyConversation(name: String, avatarUrl: String?, otherIsCoach: Boolean) {
    Column(Modifier.fillMaxWidth().padding(top = 60.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        UserAvatar(avatarUrl, initialsOf(name), size = 64.dp)
        RawText(name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Text(if (otherIsCoach) "Message your coach. Exercise comments and set notes you tick Share with coach on show up here too."
             else "Start the conversation. Exercise comments and the notes they share from workouts show up here too.",
            fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f), textAlign = TextAlign.Center)
    }
}

@Composable
private fun Composer(draft: String, onDraft: (String) -> Unit, sending: Boolean, error: String?, onSend: () -> Unit) {
    val canSend = draft.isNotBlank() && !sending
    Column(Modifier.fillMaxWidth().background(Color(0xFF15151F).copy(alpha = 0.92f)).navigationBarsPadding()
        .padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (error != null) RawText(error, fontSize = 12.sp, color = Color(0xFFFF6B6B), modifier = Modifier.padding(horizontal = 4.dp))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.08f))
                .padding(horizontal = 16.dp, vertical = 12.dp)) {
                if (draft.isEmpty()) Text("Message", fontSize = 16.sp, color = Color.White.copy(alpha = 0.4f))
                BasicTextField(draft, onDraft, textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                    cursorBrush = SolidColor(Color.White), maxLines = 5, modifier = Modifier.fillMaxWidth())
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(if (canSend) TrackstarAccent else Color.White.copy(alpha = 0.08f))
                .clickable(enabled = canSend, onClick = onSend), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.ArrowUpward, tr("Send"), tint = Color.White.copy(alpha = if (canSend) 1f else 0.35f), modifier = Modifier.size(20.dp))
            }
        }
    }
}

// MARK: - A message

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(message: ChatMessage, mine: Boolean, showRead: Boolean, modifier: Modifier = Modifier,
                          avatarUrl: String? = null, initials: String = "", showAvatar: Boolean = false,
                          onOpenRef: (ChatRef) -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom) {
        if (mine) Spacer(Modifier.size(48.dp))
        if (!mine) {
            // Level with the bubble, above the time under it.
            Box(Modifier.padding(bottom = 20.dp).size(30.dp)) {
                if (showAvatar) UserAvatar(avatarUrl, initials, size = 30.dp)
            }
        }
        Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start, modifier = Modifier.weight(1f, fill = false)) {
            Box {
                Column(Modifier.clip(RoundedCornerShape(20.dp))
                    .background(if (mine) TrackstarAccent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.1f))
                    .combinedClickable(onClick = {}, onLongClick = { menu = true })
                    .padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    message.ref?.let { RefCard(it, onOpenRef) }
                    RawText(message.text, color = Color.White, fontSize = 16.sp)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Copy") }, onClick = { clipboard.setText(AnnotatedString(message.text)); menu = false })
                    if (mine) DropdownMenuItem(text = { Text("Delete", color = Color(0xFFFF3B30)) }, onClick = { menu = false; onDelete() })
                }
            }
            Row(Modifier.padding(horizontal = 6.dp, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                RawText(ChatFormat.time(message.createdAt), fontSize = 11.sp, color = Color.White.copy(alpha = 0.35f))
                if (showRead) RawText("· " + tr("Read"), fontSize = 11.sp, color = Color.White.copy(alpha = 0.35f))
            }
        }
        if (!mine) Spacer(Modifier.size(48.dp))
    }
}

/** What a copied comment or set note is about: the exercise, or the set and what was logged. */
@Composable
private fun RefCard(ref: ChatRef, onOpen: (ChatRef) -> Unit) {
    // An exercise comment opens its comments; a set note opens the workout's report.
    val opens = if (ref.isSet) ref.sessionId != null else ref.exerciseId != null && ref.weekIdentifier != null
    val subtitle = if (!ref.isSet) tr("Exercise comment") else listOfNotNull(
        ref.setIndex?.let { trf("Set %s", it) },
        ref.detail?.ifBlank { null },
    ).joinToString(" · ").ifEmpty { tr("Set note") }
    // The session and its day: "Push day · Tue 22 Dec".
    val sessionLine = listOfNotNull(
        ref.sessionTitle?.ifBlank { null },
        ref.date?.let { runCatching { LocalDate.parse(it).format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())) }.getOrNull() },
    ).joinToString(" · ").ifEmpty { null }
    Row(Modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.2f))
        .let { if (opens) it.clickable { onOpen(ref) } else it }.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(if (ref.isSet) Icons.Filled.CheckCircle else Icons.Filled.FitnessCenter, null, tint = Color.White, modifier = Modifier.size(16.dp))
        }
        Column(Modifier.weight(1f, fill = false)) {
            RawText(ref.exerciseName ?: tr("Exercise"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            RawText(subtitle, color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            sessionLine?.let {
                RawText(it, color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (opens) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(16.dp))
    }
}

private fun initialsOf(name: String) =
    name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }.uppercase()

// MARK: - Formatting

private object ChatFormat {
    private fun local(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())

    fun day(ms: Long): LocalDate = local(ms).toLocalDate()

    fun time(ms: Long): String = local(ms).toLocalTime().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

    /** "14:05" today, "Yesterday", the weekday within a week, else "12 Dec". */
    fun listTime(ms: Long): String {
        val d = day(ms); val today = LocalDate.now()
        return when {
            d == today -> time(ms)
            d == today.minusDays(1) -> tr("Yesterday")
            ChronoUnit.DAYS.between(d, today) < 7 -> d.format(DateTimeFormatter.ofPattern("EEEE", Locale.getDefault()))
            else -> d.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))
        }
    }

    /** The divider between days: "Today", "Yesterday", "Monday 15 December". */
    fun dayLabel(ms: Long): String {
        val d = day(ms); val today = LocalDate.now()
        return when (d) {
            today -> tr("Today")
            today.minusDays(1) -> tr("Yesterday")
            else -> d.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()))
        }
    }
}

package com.vasilisneo.trackstar.ui.screens.main.coach

// Ports iOS's AthletesView: the coach's roster (the MyTeam tab). Collapsing frosted header (same
// pattern as DietScreen — fixed nav bar above a list, frost fades in only once the large title has
// scrolled off, opaque so content doesn't bleed through), a large "MyTeam" title with an active
// count, and athlete cards showing a colored avatar, name/email and this week's planned/done pills.
// The + (add athlete) and templates buttons are wired to callbacks (Phase 2/4); tapping a card
// opens the athlete detail (Phase 3).

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.MilitaryTech
import com.vasilisneo.trackstar.ui.screens.main.workout.homeCell
import com.vasilisneo.trackstar.ui.screens.main.workout.homeDragContainer
import com.vasilisneo.trackstar.ui.screens.main.workout.homeJiggle
import com.vasilisneo.trackstar.ui.screens.main.workout.homeRearrangeGestures
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.OverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.PersonAddAlt1
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import com.vasilisneo.trackstar.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vasilisneo.trackstar.data.api.ProfileResponse
import com.vasilisneo.trackstar.data.api.SlotResponse
import com.vasilisneo.trackstar.ui.components.GlassCircleIconButton
import androidx.compose.material.icons.filled.QrCodeScanner
import com.vasilisneo.trackstar.ui.components.ProfileAvatarButton
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.theme.currentAppTheme
import com.vasilisneo.trackstar.ui.theme.trackstarBackground

private val HeaderTint = Color(0xFF3B3B46)
private val CardFill = Color.White.copy(alpha = 0.10f)
internal val AvatarPalette = listOf(
    Color(0xFF0A84FF), Color(0xFFAF52DE), Color(0xFF34C759), Color(0xFFFF9F0A),
    Color(0xFFFF375F), Color(0xFF30B0C7), Color(0xFF5E5CE6), Color(0xFF64D2FF),
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AthletesScreen(
    onProfileClick: () -> Unit = {},
    onAthleteClick: (ProfileResponse) -> Unit = {},
    onAddAthlete: () -> Unit = {},
    onShowTemplates: () -> Unit = {},
    onShowAvailability: () -> Unit = {},
    onSeeAll: () -> Unit = {},
    onOpenCheckIns: () -> Unit = {},
    viewModel: AthletesViewModel = viewModel(),
) {
    val coachTests by com.vasilisneo.trackstar.data.tests.TestStore.coachTests.collectAsState()
    val extras: (ProfileResponse) -> AthleteExtras = { athleteExtras(viewModel, coachTests, it) }
    val bookingProfile by BookingProfileStore.profile.collectAsState(null)
    val bookingLoadFailed by BookingProfileStore.loadFailed.collectAsState(false)
    /** Set up and on: clients can book (the "coming up" page and the widget's numbers show). */
    val showAvailability = bookingProfile?.isLive == true
    var bookingSetup by remember { mutableStateOf(false) }
    var bookingSettings by remember { mutableStateOf(false) }
    var closedDays by remember { mutableStateOf(false) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val collapse by remember {
        derivedStateOf {
            val info = listState.layoutInfo.visibleItemsInfo
            val title = info.firstOrNull { it.index == 0 }
                // No item 0 visible: if the list has laid out (non-empty) the title has scrolled off
                // → fully collapsed; if it's empty we haven't laid out yet → treat as expanded so the
                // frosted header doesn't flash in for a frame on (re)composition.
                ?: return@derivedStateOf if (info.isEmpty()) 0f else 1f
            val h = title.size.toFloat()
            if (h <= 0f) 0f else ((-title.offset).toFloat() / h).coerceIn(0f, 1f)
        }
    }
    val pinned = collapse > 0.9f
    val frostProgress by animateFloatAsState(targetValue = if (pinned) 1f else 0f, animationSpec = tween(200), label = "frost")
    val headerFill = HeaderTint.copy(alpha = 0.82f).compositeOver(currentAppTheme.gradientTop.compositeOver(Color.Black))

    val athletes = viewModel.athletes
    /** No athletes yet (and the roster has loaded): the welcome and Get started instead of the team. */
    val newCoach = athletes.isEmpty() && !viewModel.isLoading
    /** First load with nothing cached: the roster isn't in yet. */
    val rosterLoading = viewModel.isLoading && athletes.isEmpty()
    // They fade in rather than pop.
    val appear: androidx.compose.foundation.lazy.LazyItemScope.() -> Modifier = {
        Modifier.animateItem(fadeInSpec = tween(250), placementSpec = null, fadeOutSpec = null)
    }
    var athleteToRemove by remember { mutableStateOf<ProfileResponse?>(null) }
    // Quick info occupies a fixed slice of the screen height regardless of how little it contains.
    val quickInfoHeight = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.28f).dp

    // Re-fetch when returning to the roster (e.g. after adding an athlete), so a new athlete shows.
    val testsScope = rememberCoroutineScope()
    // Widgets: their order and which are removed, kept on the phone (see CoachWidget).
    val prefs = androidx.compose.ui.platform.LocalContext.current.let { ctx ->
        remember { ctx.getSharedPreferences("trackstar_prefs", android.content.Context.MODE_PRIVATE) }
    }
    var layoutRaw by remember { mutableStateOf(prefs.getString("coachLayout", null) ?: "") }
    val widgetLayout = remember(layoutRaw) { CoachWidget.parse(layoutRaw) }
    var hiddenRaw by remember { mutableStateOf(prefs.getString("coachHiddenWidgets", null) ?: "") }
    val hidden = remember(hiddenRaw) { hiddenRaw.split(",").mapNotNull { k -> CoachWidget.entries.firstOrNull { it.key == k } }.toSet() }
    /** The widgets wait for the roster and the booking setup, so they paint once, in their place and
     *  with the coach's own booking card — not the plain one below a spinner that then moves down. */
    val widgetsReady = !rosterLoading &&
        (bookingProfile != null || bookingLoadFailed || CoachWidget.Booking in hidden)
    fun setHidden(w: CoachWidget, hide: Boolean) {
        val set = if (hide) hidden + w else hidden - w
        hiddenRaw = CoachWidget.entries.filter { it in set }.joinToString(",") { it.key }
        prefs.edit().putString("coachHiddenWidgets", hiddenRaw).apply()
    }
    // A coach who starts out here with no athletes gets no widgets: they add the ones for how they
    // coach (booking, templates…). Decided once; anyone with athletes keeps the full set.
    androidx.compose.runtime.LaunchedEffect(newCoach, athletes.isNotEmpty()) {
        if (prefs.contains("coachHiddenWidgets")) return@LaunchedEffect
        if (athletes.isNotEmpty()) prefs.edit().putString("coachHiddenWidgets", "").apply()
        else if (newCoach) {
            // Already using booking: keep that one.
            val keep = setOfNotNull(CoachWidget.Booking.takeIf { bookingProfile?.setUp == true })
            hiddenRaw = CoachWidget.entries.filter { it !in keep }.joinToString(",") { it.key }
            prefs.edit().putString("coachHiddenWidgets", hiddenRaw).apply()
        }
    }
    var rearranging by remember { mutableStateOf(false) }
    var showWidgetGallery by remember { mutableStateOf(false) }
    val drag = remember { com.vasilisneo.trackstar.ui.screens.main.workout.WidgetDragState<CoachWidget>() }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.activity.compose.BackHandler(enabled = rearranging) { rearranging = false; drag.end() }

    /** On screen: not removed, and has something to show (the team widgets need athletes; while
     *  rearranging they show anyway, so they can be moved). */
    fun isShown(w: CoachWidget): Boolean = when {
        w in hidden -> false
        rearranging -> true
        // No athletes yet: sample data (see CoachWidgetSample). With athletes: once their week is in.
        w == CoachWidget.Attention || w == CoachWidget.TeamWeek -> athletes.isEmpty() || viewModel.weeklySummaries.isNotEmpty()
        else -> true
    }

    // Templates (the tile's line) and tests.
    val templatesVm: TemplatesViewModel = viewModel()
    var showNewTest by remember { mutableStateOf(false) }
    var showTests by remember { mutableStateOf(false) }
    var showBoards by remember { mutableStateOf(false) }
    var openTest by remember { mutableStateOf<String?>(null) }
    // Chat: the inbox, or one athlete's conversation (a tapped push).
    val chatThreads by com.vasilisneo.trackstar.data.chat.ChatStore.threads.collectAsState()
    var showChats by remember { mutableStateOf(false) }
    var openChat by remember { mutableStateOf<com.vasilisneo.trackstar.data.chat.ChatThread?>(null) }
    val pendingChat by com.vasilisneo.trackstar.data.chat.ChatStore.pendingCoachChat.collectAsState()
    androidx.compose.runtime.LaunchedEffect(pendingChat) {
        val id = pendingChat ?: return@LaunchedEffect
        com.vasilisneo.trackstar.data.chat.ChatStore.pendingCoachChat.value = null
        com.vasilisneo.trackstar.data.chat.ChatStore.refresh()
        com.vasilisneo.trackstar.data.chat.ChatStore.threads.value.firstOrNull { it.userId == id }?.let { showChats = false; openChat = it }
    }
    // Unread counts: on arrival and whenever a conversation closes.
    androidx.compose.runtime.LaunchedEffect(openChat, showChats) {
        if (openChat == null && !showChats) com.vasilisneo.trackstar.data.chat.ChatStore.refresh()
    }
    val pendingTest by com.vasilisneo.trackstar.data.tests.TestStore.pendingCoachTest.collectAsState()
    androidx.compose.runtime.LaunchedEffect(pendingTest) {
        pendingTest?.let { showTests = false; openTest = it; com.vasilisneo.trackstar.data.tests.TestStore.pendingCoachTest.value = null }
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { com.vasilisneo.trackstar.data.tests.TestStore.loadCoach() }

    var skipFirstResume by remember { mutableStateOf(true) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        if (skipFirstResume) skipFirstResume = false else {
            viewModel.fetch()
            templatesVm.fetch()
            testsScope.launch { com.vasilisneo.trackstar.data.tests.TestStore.loadCoach() }
        }
        onPauseOrDispose { }
    }

    /** The Templates tile's line: how many, and the newest. */
    val templatesDetail = templatesVm.templates.let { list ->
        list.firstOrNull()?.let { (if (list.size == 1) tr("1 template") else trf("%d templates", list.size)) + " · " + it.name }
            ?: tr("Plans to apply to athletes in seconds")
    }

    val coachWidgetContent: @Composable (CoachWidget, () -> Unit) -> Unit = { w, openMenu ->
        when (w) {
            CoachWidget.Templates -> CoachToolTile(tr("Templates"), Icons.Filled.ContentCopy, templatesDetail, onClick = onShowTemplates, onLongPress = openMenu)
            CoachWidget.CheckIns -> CoachToolTile(tr("Check-ins"), Icons.Filled.QrCode2, tr("Session code, attendance and gyms"), onClick = onOpenCheckIns, onLongPress = openMenu, colors = CheckInsColors)
            CoachWidget.Booking -> SessionBookingWidget(
                profile = bookingProfile,
                loadFailed = bookingLoadFailed,
                next = viewModel.nextUpcomingSession,
                bookedToday = viewModel.bookedToday,
                openSpotsThisWeek = viewModel.openSpotsThisWeek,
                today = viewModel.todaySlots,
                onSetUp = { bookingSetup = true },
                onOpenSchedule = onShowAvailability,
                onOpenSettings = { bookingSettings = true },
                onLongPress = openMenu,
            )
            CoachWidget.Attention ->
                if (athletes.isEmpty()) CoachWidgetSample(w)
                else NeedsAttentionWidget(items = viewModel.needsAttention, onAthleteClick = onAthleteClick, onShowAll = onSeeAll)
            CoachWidget.TeamWeek ->
                if (athletes.isEmpty()) CoachWidgetSample(w)
                else TeamWeekWidget(planned = viewModel.teamPlannedByDay, done = viewModel.teamCompletedByDay, today = viewModel.todayIndex)
            CoachWidget.Tests -> com.vasilisneo.trackstar.ui.screens.main.tests.TestsWidget(
                onOpen = { openTest = it.id }, onNew = { showNewTest = true }, onShowAll = { showTests = true },
                onLeaderboards = { showBoards = true })
        }
    }

    /** A widget: long-press for Rearrange / Remove; while rearranging it wobbles and can be dragged. */
    val coachWidgetCell: @Composable (CoachWidget, Int, Modifier) -> Unit = { w, seed, modifier ->
        androidx.compose.runtime.DisposableEffect(w) { onDispose { drag.rects.remove(w) } }
        if (rearranging) {
            Box(modifier.homeCell(drag, w).homeJiggle(drag.dragging == null, seed)
                .graphicsLayer { alpha = if (drag.dragging == w) 0.3f else 1f }) {
                coachWidgetContent(w) {}
                // Taps don't reach the card while rearranging.
                Box(Modifier.matchParentSize().clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null) {})
                com.vasilisneo.trackstar.ui.screens.main.workout.HomeDropIndicator(drag.hint?.takeIf { it.first == w }?.second, Modifier.matchParentSize())
            }
        } else {
            com.vasilisneo.trackstar.ui.components.IosContextMenu(
                actions = buildList {
                    if (w == CoachWidget.Booking && bookingProfile?.setUp == true) {
                        add(com.vasilisneo.trackstar.ui.components.ContextMenuAction("Closed days", Icons.Filled.MeetingRoom, onClick = { closedDays = true }))
                        add(com.vasilisneo.trackstar.ui.components.ContextMenuAction("Booking settings", Icons.Filled.Settings, onClick = { bookingSettings = true }))
                    }
                    add(com.vasilisneo.trackstar.ui.components.ContextMenuAction("Rearrange", Icons.Filled.OpenWith, onClick = {
                        rearranging = true
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    }))
                    add(com.vasilisneo.trackstar.ui.components.ContextMenuAction(
                        "Remove widget", Icons.Filled.RemoveCircleOutline, destructive = true, onClick = { setHidden(w, true) }))
                },
                modifier = modifier.homeCell(drag, w),
            ) { openMenu -> coachWidgetContent(w, openMenu) }
        }
    }

    Box(modifier = Modifier.fillMaxSize().trackstarBackground()) {

        Column(modifier = Modifier.fillMaxSize()) {
            // Fixed nav bar above the list; frost fades in once the title has scrolled off.
            Column(modifier = Modifier.fillMaxWidth().background(headerFill.copy(alpha = frostProgress)).statusBarsPadding()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp)) {
                    ProfileAvatarButton(initials = viewModel.userInitials, onClick = onProfileClick)
                    Spacer(modifier = Modifier.size(12.dp))
                    Text("Team", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.alpha(frostProgress))
                    Spacer(modifier = Modifier.weight(1f))
                    if (rearranging) {
                        Box(Modifier.height(44.dp).clip(CircleShape).background(TrackstarAccent)
                            .clickable { rearranging = false; drag.end() }.padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                            Text("Done", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        }
                    } else {
                        com.vasilisneo.trackstar.ui.screens.main.chat.ChatNavButton(
                            com.vasilisneo.trackstar.data.chat.ChatStore.unreadFromAthletes(chatThreads)) { showChats = true }
                        Spacer(modifier = Modifier.size(10.dp))
                        GlassCircleIconButton(onClick = onAddAthlete, icon = Icons.Filled.PersonAddAlt1, contentDescription = "Add athlete")
                    }
                }
            }

            CompositionLocalProvider(LocalOverscrollConfiguration provides OverscrollConfiguration()) {
                Box(Modifier.fillMaxWidth().weight(1f)) {
                LazyColumn(
                    state = listState,
                    userScrollEnabled = drag.dragging == null,
                    contentPadding = PaddingValues(bottom = com.vasilisneo.trackstar.ui.components.tabBarContentBottomPadding()),
                    // As on iOS: 12 between widgets.
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                        .homeDragContainer(drag)
                        .homeRearrangeGestures(drag, rearranging,
                            onPickUp = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress) },
                            canPair = { d, t -> widgetLayout.canPair(d, t, ::isShown) },
                            onDrop = { w, target, zone ->
                                val updated = widgetLayout.move(w, target, zone, ::isShown)
                                layoutRaw = updated.raw
                                prefs.edit().putString("coachLayout", updated.raw).apply()
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            }),
                ) {
                    // Top block: the "coming up" booking card when booking is on, otherwise a two-line
                    // team-stats summary. Extra vertical space is baked into these composables.
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth()
                                .then(if (newCoach) Modifier.padding(top = 28.dp, bottom = 8.dp) else Modifier.height(quickInfoHeight))
                                // A soft light behind it, like the one behind the initials on Profile — a
                                // stretched radial gradient, since Modifier.blur needs API 31.
                                .drawBehind {
                                    val r = 130.dp.toPx()
                                    scale(scaleX = 1f, scaleY = 0.6f) {
                                        drawCircle(
                                            Brush.radialGradient(
                                                listOf(TrackstarAccent.copy(alpha = 0.3f), TrackstarAccent.copy(alpha = 0.1f), Color.Transparent),
                                                center = center, radius = r,
                                            ),
                                            radius = r,
                                        )
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (newCoach) {
                                CoachWelcomeIntro(onInvite = onAddAthlete)
                            } else if (rosterLoading) {
                                // Nothing cached yet: keep the space, the roster fills it.
                            } else if (athletes.isEmpty()) {
                                if (showAvailability) {
                                    CoachQuickInfoCard(
                                        next = viewModel.nextUpcomingSession,
                                        finishedCount = viewModel.finishedSessionsCount,
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                } else {
                                    CoachTeamStatsBlock(
                                        athletesToday = viewModel.athletesWithSessionTodayCount,
                                        planned = viewModel.plannedSessionsCount,
                                        done = viewModel.finishedSessionsCount,
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                }
                            } else {
                                // Most useful first: athletes with a finished session, then those with
                                // a session planned today, then everyone else (stable within groups).
                                val summaries = viewModel.weeklySummaries
                                val pagerAthletes = athletes.sortedBy { a ->
                                    val s = a.id?.let { summaries[it] }
                                    when {
                                        (s?.completedCount ?: 0) > 0 -> 0
                                        s?.hasSessionToday == true -> 1
                                        else -> 2
                                    }
                                }
                                CoachAthletePager(
                                    leadingComingUp = if (showAvailability) {
                                        {
                                            CoachQuickInfoCard(
                                                next = viewModel.nextUpcomingSession,
                                                finishedCount = viewModel.finishedSessionsCount,
                                            )
                                        }
                                    } else null,
                                    athletes = pagerAthletes,
                                    summaries = summaries,
                                    extras = extras,
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                                )
                            }
                        }
                    }


                    if (rosterLoading) {
                        // No spinner: the page appears once, below.
                    } else if (athletes.isEmpty()) {
                        item { com.vasilisneo.trackstar.ui.components.OfflineBanner() }
                        // No widgets yet: say what they're for and how to add them.
                        if (CoachWidget.entries.none(::isShown) && !rearranging) item(key = "add-widgets") {
                            CoachAddWidgetsCard(onAdd = { showWidgetGallery = true }, modifier = Modifier.padding(horizontal = 16.dp).then(appear()))
                        }
                    } else {
                        item {
                            Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp)) {
                                com.vasilisneo.trackstar.ui.components.OfflineBanner()
                            }
                        }
                        item(key = "team") {
                            TeamCard(
                                athletes = athletes,
                                summaries = viewModel.weeklySummaries,
                                extras = extras,
                                onSeeAll = onSeeAll,
                                onAthleteClick = onAthleteClick,
                                onAthleteLongClick = { athleteToRemove = it },
                                modifier = Modifier.padding(horizontal = 16.dp).then(appear()),
                            )
                        }
                    }

                    // Widgets, below the team, in the coach's order (long-press → Rearrange / Remove).
                    if (rearranging) item(key = "rearrange-hint") {
                        com.vasilisneo.trackstar.ui.screens.main.workout.RearrangeHint(Modifier.padding(horizontal = 16.dp))
                    }
                    if (widgetsReady) widgetLayout.rows.forEachIndexed { index, row ->
                        val shown = row.filter(::isShown)
                        if (shown.size == 2) item(key = "w-${shown[0].key}-${shown[1].key}") {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).then(appear())) {
                                shown.forEachIndexed { i, w -> coachWidgetCell(w, index * 2 + i, Modifier.weight(1f)) }
                            }
                        } else if (shown.size == 1) item(key = "w-${shown[0].key}") {
                            coachWidgetCell(shown[0], index * 2, Modifier.padding(horizontal = 16.dp).then(appear()))
                        }
                    }
                    if (widgetsReady && hidden.isNotEmpty() && !rearranging && CoachWidget.entries.any(::isShown)) item(key = "add-widget") {
                        Box(Modifier.fillMaxWidth().padding(top = 6.dp).then(appear()), contentAlignment = Alignment.Center) {
                            com.vasilisneo.trackstar.ui.screens.main.workout.AddWidgetButton(onClick = { showWidgetGallery = true })
                        }
                    }
                }
                // The widget being dragged follows the finger (the one in the list fades meanwhile).
                val dragged = drag.dragging
                if (dragged != null && drag.size.width > 0f) {
                    Box(Modifier
                        .offset { androidx.compose.ui.unit.IntOffset((drag.finger.x - drag.grab.x).toInt(), (drag.finger.y - drag.grab.y).toInt()) }
                        .size(with(density) { drag.size.width.toDp() }, with(density) { drag.size.height.toDp() })
                        .graphicsLayer { scaleX = 1.04f; scaleY = 1.04f; alpha = 0.95f; shadowElevation = 24.dp.toPx(); shape = RoundedCornerShape(20.dp) }
                    ) { coachWidgetContent(dragged) {} }
                }
                // Near the top or bottom while dragging, the page scrolls.
                androidx.compose.runtime.LaunchedEffect(dragged) {
                    if (dragged == null) return@LaunchedEffect
                    val edge = with(density) { 90.dp.toPx() }
                    while (drag.dragging != null) {
                        val h = listState.layoutInfo.viewportSize.height
                        val step = when {
                            drag.finger.y < edge -> -18f
                            drag.finger.y > h - edge -> 18f
                            else -> 0f
                        }
                        if (step != 0f) {
                            listState.scrollBy(step)
                            drag.hint = drag.zoneAt(drag.finger) { d, t -> widgetLayout.canPair(d, t, ::isShown) }
                        }
                        kotlinx.coroutines.delay(16)
                    }
                }
                }
            }
        }

    }

    athleteToRemove?.let { athlete ->
        AlertDialog(
            onDismissRequest = { athleteToRemove = null },
            containerColor = Color(0xFF1A1A26),
            title = { Text("Remove Athlete?", color = Color.White) },
            text = { Text("${athlete.fullName} will be removed from your team.", color = Color.White.copy(alpha = 0.7f)) },
            confirmButton = {
                TextButton(onClick = { athlete.id?.let { viewModel.removeAthlete(it) }; athleteToRemove = null }) {
                    Text("Remove", color = Color(0xFFFF453A))
                }
            },
            dismissButton = { TextButton(onClick = { athleteToRemove = null }) { Text("Cancel", color = Color.White) } },
        )
    }

    if (bookingSetup) {
        BookingSetupScreen(
            coachName = viewModel.coachName,
            onClose = { bookingSetup = false },
            // On to adding sessions.
            onFinished = { bookingSetup = false; onShowAvailability() },
        )
    }
    if (bookingSettings) BookingSettingsScreen(onClose = { bookingSettings = false })
    if (closedDays) ClosedDaysSheet(onClose = { closedDays = false })

    if (showWidgetGallery) {
        com.vasilisneo.trackstar.ui.screens.main.workout.WidgetGallerySheet(
            hidden = CoachWidget.entries.filter { it in hidden }.map { w ->
                com.vasilisneo.trackstar.ui.screens.main.workout.AddableWidget(w.key, half = w.resizable) {
                    setHidden(w, false)
                    if (hidden.size <= 1) showWidgetGallery = false
                }
            },
            onDismiss = { showWidgetGallery = false },
        ) { key ->
            CoachWidget.entries.firstOrNull { it.key == key }?.let { w ->
                // No athletes yet: the team cards as intros (what they're for, with an example).
                if (athletes.isEmpty() && (w == CoachWidget.Attention || w == CoachWidget.TeamWeek)) CoachWidgetIntro(w)
                else coachWidgetContent(w) {}
            }
        }
    }
    if (showNewTest) com.vasilisneo.trackstar.ui.screens.main.tests.NewTestScreen(athletes, onClose = { showNewTest = false }, onSaved = { openTest = it.id })
    if (showTests) com.vasilisneo.trackstar.ui.screens.main.tests.CoachTestsListScreen(athletes, onClose = { showTests = false })
    if (showBoards) com.vasilisneo.trackstar.ui.screens.main.tests.LeaderboardsScreen(asCoach = true, athletes = athletes, onClose = { showBoards = false })
    if (showChats) com.vasilisneo.trackstar.ui.screens.main.chat.ChatInboxScreen(onClose = { showChats = false })
    openChat?.let { t ->
        com.vasilisneo.trackstar.ui.screens.main.chat.ChatScreen(t.userId, t.name, t.avatarUrl, t.isCoach, onClose = { openChat = null })
    }
    openTest?.let { com.vasilisneo.trackstar.ui.screens.main.tests.CoachTestDetailScreen(it, athletes, onClose = { openTest = null }) }
}

// Full roster, pushed from the MyTeam "Show all" button — every athlete in one scrolling card.
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AllAthletesScreen(
    onBack: () -> Unit = {},
    onAthleteClick: (ProfileResponse) -> Unit = {},
    viewModel: AthletesViewModel = viewModel(),
) {
    val athletes = viewModel.athletes
    val coachTests by com.vasilisneo.trackstar.data.tests.TestStore.coachTests.collectAsState()
    var athleteToRemove by remember { mutableStateOf<ProfileResponse?>(null) }

    Box(modifier = Modifier.fillMaxSize().trackstarBackground()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp)) {
                    GlassCircleIconButton(onClick = onBack, contentDescription = "Back", icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft)
                    Spacer(modifier = Modifier.size(12.dp))
                    Text("Team", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(modifier = Modifier.weight(1f))
                }
            }

            CompositionLocalProvider(LocalOverscrollConfiguration provides OverscrollConfiguration()) {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item {
                        Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill)) {
                            athletes.forEach { athlete ->
                                AthleteRow(
                                    athlete = athlete,
                                    summary = athlete.id?.let { viewModel.weeklySummaries[it] },
                                    extras = athleteExtras(viewModel, coachTests, athlete),
                                    onClick = { onAthleteClick(athlete) },
                                    onLongClick = { athleteToRemove = athlete },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    athleteToRemove?.let { athlete ->
        AlertDialog(
            onDismissRequest = { athleteToRemove = null },
            containerColor = Color(0xFF1A1A26),
            title = { Text("Remove athlete?", color = Color.White) },
            text = { Text("${athlete.fullName} will be removed from your team.", color = Color.White.copy(alpha = 0.7f)) },
            confirmButton = {
                TextButton(onClick = { athlete.id?.let { viewModel.removeAthlete(it) }; athleteToRemove = null }) {
                    Text("Remove", color = Color(0xFFFF453A))
                }
            },
            dismissButton = { TextButton(onClick = { athleteToRemove = null }) { Text("Cancel", color = Color.White) } },
        )
    }
}

@Composable
private fun InfoStep(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, detail: String) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            modifier = Modifier.size(36.dp).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = TrackstarAccent, modifier = Modifier.size(16.dp)) }
        androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(detail, fontSize = 13.sp, color = Color.White.copy(alpha = 0.55f), lineHeight = 18.sp)
        }
    }
}

// Coach "at a glance": next booked session + finished-sessions count.
// Card-less, centred "at a glance": the next booked session on top, finished-sessions count below.
@Composable
private fun CoachQuickInfoCard(next: SlotResponse?, finishedCount: Int, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("COMING UP", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = Color.White.copy(alpha = 0.45f))
        if (next != null) {
            Text(
                "${relativeDay(next.date)} · ${displayTime(next.startTime)}",
                fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center,
            )
            val who = next.attendees?.mapNotNull { it.name?.ifBlank { null } }?.firstOrNull()
            Text(
                listOfNotNull(next.title?.ifBlank { null } ?: "Session", who?.let { trf("with %s", it) }).joinToString(" · "),
                fontSize = 14.sp, color = Color.White.copy(alpha = 0.55f), textAlign = TextAlign.Center,
            )
        } else {
            Text("No upcoming booked sessions", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
            Icon(Icons.Filled.CheckCircle, null, tint = Color(0xFF34C759), modifier = Modifier.size(15.dp))
            Text(
                if (finishedCount == 1) tr("1 finished session this week") else trf("%s finished sessions this week", finishedCount),
                fontSize = 14.sp, color = Color.White.copy(alpha = 0.7f),
            )
        }
    }
}

// Shown instead of the "coming up" card when the coach has booking disabled — two centred lines: how
// many athletes train today, then the week's planned/done totals.
@Composable
private fun CoachTeamStatsBlock(athletesToday: Int, planned: Int, done: Int, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            if (athletesToday == 1) "1 athlete has a session today" else "$athletesToday athletes have sessions today",
            fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(trf("Planned %s", planned), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.6f))
            Text("|", fontSize = 14.sp, color = Color.White.copy(alpha = 0.25f))
            Text(trf("Done %s", done), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.6f))
        }
    }
}

// Swipeable carousel in the quick-info area: an optional leading "coming up" page (shown when booking
// is on) followed by one page per athlete (avatar, name, today indicator, week's planned/done), with
// a dot indicator below.
@Composable
private fun CoachAthletePager(
    leadingComingUp: (@Composable () -> Unit)?,
    athletes: List<ProfileResponse>,
    summaries: Map<String, AthleteWeeklySummary>,
    extras: (ProfileResponse) -> AthleteExtras,
    modifier: Modifier = Modifier,
) {
    val hasLead = leadingComingUp != null
    val leadCount = if (hasLead) 1 else 0
    val realCount = athletes.size + leadCount
    // Loop past the last page back to the first: with >1 page, run a huge virtual count and map each
    // virtual page to a real one by modulo, starting in the middle so it wraps both directions.
    val infinite = realCount > 1
    val startPage = remember(realCount) { if (infinite) (Int.MAX_VALUE / 2).let { it - it % realCount } else 0 }
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(
        initialPage = startPage,
        pageCount = { if (infinite) Int.MAX_VALUE else realCount },
    )
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        androidx.compose.foundation.pager.HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) { page ->
            val real = page % realCount
            if (hasLead && real == 0) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { leadingComingUp!!() }
            } else {
                val athlete = athletes[real - leadCount]
                AthletePagerPage(athlete, athlete.id?.let { summaries[it] }, extras(athlete))
            }
        }
        Spacer(Modifier.height(14.dp))
        val current = pagerState.currentPage % realCount
        // Lifted off the bottom, so the dots sit nearer the page than the team card.
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 30.dp)) {
            repeat(realCount) { i ->
                val selected = i == current
                Box(
                    Modifier.size(if (selected) 7.dp else 6.dp).clip(CircleShape)
                        .background(if (selected) Color.White else Color.White.copy(alpha = 0.3f))
                )
            }
        }
    }
}

@Composable
private fun AthletePagerPage(athlete: ProfileResponse, summary: AthleteWeeklySummary?, extras: AthleteExtras) {
    val name = athlete.fullName
    val color = remember(name) { AvatarPalette[(name.sumOf { it.code }).mod(AvatarPalette.size)] }
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(color.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
            Text(athlete.athleteInitials, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = color)
        }
        Spacer(Modifier.height(10.dp))
        Text(name, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
        // A planned session today, or one they're booked on.
        if (summary?.hasSessionToday == true || extras.next?.date == java.time.LocalDate.now().toString()) {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Filled.EventAvailable, null, tint = Color(0xFF34C759), modifier = Modifier.size(13.dp))
                Text("Session today", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF34C759))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(athleteWeekLine(summary, extras), fontSize = 14.sp, color = Color.White.copy(alpha = 0.6f))
        extras.next?.let { next ->
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Filled.Schedule, null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(13.dp))
                Text(trf("Next session %1\$s · %2\$s", relativeDay(next.date), displayTime(next.startTime)), fontSize = 13.sp,
                    fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.5f))
            }
        }
    }
}

/** What the Team rows and pages show besides the plan: bookings this week, tests to do, next booking. */
internal data class AthleteExtras(val booked: Int = 0, val openTests: Int = 0, val next: SlotResponse? = null)

internal fun athleteExtras(
    vm: AthletesViewModel,
    tests: List<com.vasilisneo.trackstar.data.tests.CoachTestView>,
    athlete: ProfileResponse,
): AthleteExtras {
    val id = athlete.id ?: return AthleteExtras()
    return AthleteExtras(vm.bookedThisWeek(id), com.vasilisneo.trackstar.data.tests.TestStore.openCount(tests, id), vm.nextBooking(id))
}

/** "2 planned · 1 done · 2 booked · 1 test" — only the parts the coach uses. */
private fun athleteWeekLine(summary: AthleteWeeklySummary?, extras: AthleteExtras): String {
    val planned = summary?.plannedCount ?: 0
    val done = summary?.completedCount ?: 0
    val parts = buildList {
        if (planned > 0 || done > 0) add(trf("%1\$s planned · %2\$s done", planned, done))
        if (extras.booked > 0) add(if (extras.booked == 1) tr("1 booked") else trf("%s booked", extras.booked))
        if (extras.openTests > 0) add(if (extras.openTests == 1) tr("1 test") else trf("%s tests", extras.openTests))
    }
    return if (parts.isEmpty()) tr("Nothing this week") else parts.joinToString(" · ")
}

private fun relativeDay(iso: String): String {
    val d = runCatching { java.time.LocalDate.parse(iso) }.getOrNull() ?: return iso
    val today = java.time.LocalDate.now()
    return when (d) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> d.format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM"))
    }
}


// The whole roster in one rounded card (Revolut-style list): up to 3 rows visible, the rest behind
// a "Show all" toggle at the bottom. Tap a row to open the athlete; long-press to remove.
// "Show all" toggle at the bottom. Tap a row to open the athlete; long-press to remove.
@Composable
private fun TeamCard(
    athletes: List<ProfileResponse>,
    summaries: Map<String, AthleteWeeklySummary>,
    extras: (ProfileResponse) -> AthleteExtras,
    onSeeAll: () -> Unit,
    onAthleteClick: (ProfileResponse) -> Unit,
    onAthleteLongClick: (ProfileResponse) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Framed like the widgets: "Team · 3 active" on the frame, the roster on the inner panel. iOS: teamCard.
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.06f)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 4.dp)) {
            Text("Team", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(com.vasilisneo.trackstar.ui.i18n.trf("%s active", athletes.size), fontSize = 15.sp, fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.5f))
        }
        Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.06f))) {
            athletes.take(3).forEach { athlete ->
                AthleteRow(
                    athlete = athlete,
                    summary = athlete.id?.let { summaries[it] },
                    extras = extras(athlete),
                    onClick = { onAthleteClick(athlete) },
                    onLongClick = { onAthleteLongClick(athlete) },
                )
            }
            if (athletes.size > 3) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onSeeAll).padding(vertical = 15.dp),
                ) {
                    Text(
                        "Show all",
                        fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                    )
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AthleteRow(
    athlete: ProfileResponse,
    summary: AthleteWeeklySummary?,
    extras: AthleteExtras,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val name = athlete.fullName
    val color = remember(name) { AvatarPalette[(name.sumOf { it.code }).mod(AvatarPalette.size)] }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(46.dp).clip(CircleShape).background(color.copy(alpha = 0.25f))) {
            Text(athlete.athleteInitials, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = color)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
            if (summary != null) {
                // Only what the coach uses: the plan's numbers when there's a plan, bookings, tests.
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val hasPlan = summary.plannedCount > 0 || summary.completedCount > 0
                    if (hasPlan) {
                        SummaryStat(Icons.Filled.CalendarMonth, "${summary.plannedCount} planned", Color.White.copy(alpha = 0.55f))
                        SummaryStat(
                            Icons.Filled.CheckCircle, "${summary.completedCount} done",
                            if (summary.completedCount > 0) Color(0xFF34C759) else Color.White.copy(alpha = 0.35f),
                        )
                    }
                    if (extras.booked > 0) SummaryStat(Icons.Filled.Schedule,
                        if (extras.booked == 1) tr("1 booked") else trf("%s booked", extras.booked), Color.White.copy(alpha = 0.55f))
                    if (extras.openTests > 0) SummaryStat(Icons.Filled.MilitaryTech,
                        if (extras.openTests == 1) tr("1 test") else trf("%s tests", extras.openTests), Color(0xFFFF9500))
                    if (!hasPlan && extras.booked == 0 && extras.openTests == 0)
                        Text(tr("Nothing this week"), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.35f))
                }
            } else {
                // Reserve the pills' height while summaries load, so the row doesn't grow (and shove
                // everything below it) when the counts arrive.
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(width = 64.dp, height = 15.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.06f)))
                    Box(Modifier.size(width = 48.dp, height = 15.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.06f)))
                }
            }
        }
    }
}

// Plain inline stat (icon + text) — no chip background.
@Composable
private fun SummaryStat(icon: ImageVector, value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = color)
    }
}



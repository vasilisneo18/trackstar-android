package com.vasilisneo.trackstar.ui.screens.main.workout

// Wires the Workout tab to real backend data: fetches the selected day's plan (GET /api/plan)
// and completed sessions (GET /api/sessions) via WorkoutViewModel, replacing the previous
// always-empty placeholder. The day strip and rest-day empty state are unchanged from before
// (already pixel-matched MyWorkoutView.swift's rest-day state) — only the content below them
// now branches on viewModel.displaySessions. Session cards here are plain native Compose
// content (not a pixel copy of iOS), matching this project's "iOS visuals, Android mechanics"
// principle for new interaction surfaces.

import com.vasilisneo.trackstar.ui.screens.main.tests.doneOn
import com.vasilisneo.trackstar.ui.screens.main.tests.openForMe
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.composed
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.ui.res.painterResource
import com.vasilisneo.trackstar.R
import androidx.compose.material3.Icon
import com.vasilisneo.trackstar.ui.i18n.Text
import androidx.compose.runtime.Composable
import kotlinx.coroutines.launch
import com.vasilisneo.trackstar.ui.components.loadingShimmer
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.foundation.gestures.scrollBy
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vasilisneo.trackstar.data.api.ExerciseData
import com.vasilisneo.trackstar.data.api.PlannedSessionResponse
import com.vasilisneo.trackstar.data.api.WorkoutSessionResponse
import com.vasilisneo.trackstar.data.api.ExerciseComment
import com.vasilisneo.trackstar.data.workout.ExerciseDisplayUnit
import com.vasilisneo.trackstar.data.workout.groupedForDisplay
import com.vasilisneo.trackstar.ui.screens.main.plan.ExerciseCommentsSheet
import com.vasilisneo.trackstar.ui.screens.main.plan.ExerciseNoteButton
import com.vasilisneo.trackstar.ui.components.ProfileAvatarButton
import com.vasilisneo.trackstar.ui.theme.TrackstarBackground
import com.vasilisneo.trackstar.ui.theme.trackstarBackground
import com.vasilisneo.trackstar.ui.components.GlassCircleIconButton
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.PaddingValues
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(
    onProfileClick: () -> Unit = {},
    onScheduleWorkout: () -> Unit = {},
    onBookSession: () -> Unit = {},
    // Coach: open the schedule on the selected day (yyyy-MM-dd).
    onOpenCoachSchedule: (String) -> Unit = {},
    showBookSession: Boolean = false,
    onStartSession: (date: LocalDate, sessionId: String) -> Unit = { _, _ -> },
    onQuickLog: (date: LocalDate, sessionId: String) -> Unit = { _, _ -> },
    /** A finished workout picked back up from its report: live (true) or quick log (false). */
    onContinueWorkout: (session: com.vasilisneo.trackstar.data.api.WorkoutSessionResponse, live: Boolean) -> Unit = { _, _ -> },
    activeSession: ActiveSessionViewModel? = null,
    onResumeSession: () -> Unit = {},
    // A workout left over 12 hours: saved as it was, or discarded, from its card.
    onStaleSessionSaved: () -> Unit = {},
    onDiscardSession: () -> Unit = {},
    refreshKey: Int = 0,
    onUpgrade: () -> Unit = {},
    onOpenDiet: () -> Unit = {},
) {
    // The paid feature being offered (its own screen, then the plans).
    var paidFeature by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.vasilisneo.trackstar.ui.screens.subscription.PaidFeature?>(null) }
    paidFeature?.let { f ->
        com.vasilisneo.trackstar.ui.screens.subscription.PaidFeatureSheet(f, onClose = { paidFeature = null }, onOpenPlans = { paidFeature = null; onUpgrade() })
    }
    val viewModel: WorkoutViewModel = viewModel()
    // Re-fetch completed sessions when a session finishes elsewhere (active session / quick log
    // both live above this screen in MainAppScreen and bump refreshKey on save).
    // Coach: their own sessions for the "Your sessions" card. Re-runs on every return to Home.
    val plan by com.vasilisneo.trackstar.data.billing.BillingManager.currentPlan.collectAsState()
    val isCoach = com.vasilisneo.trackstar.data.billing.FeatureGate.canCoach(plan)
    androidx.compose.runtime.LaunchedEffect(isCoach) { if (isCoach) viewModel.loadCoachSlots() }
    androidx.compose.runtime.LaunchedEffect(refreshKey) {
        if (refreshKey > 0) viewModel.fetch()
    }
    // A workout saved from the watch shows straight away.
    androidx.compose.runtime.DisposableEffect(Unit) {
        com.vasilisneo.trackstar.data.wear.WearBridge.sessionSaved = { viewModel.fetch() }
        onDispose { com.vasilisneo.trackstar.data.wear.WearBridge.sessionSaved = null }
    }
    val testScope = androidx.compose.runtime.rememberCoroutineScope()
    // Refresh the plan whenever the app returns to the foreground, so a coach's plan change made
    // while the athlete was away shows up without a manual reopen (mirrors iOS's refresh-on-appear).
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        viewModel.catchUpWithToday()
        viewModel.fetch()
        viewModel.loadBookings()
        testScope.launch { com.vasilisneo.trackstar.data.tests.TestStore.loadMine() }
    }
    val selectedDate = viewModel.selectedDate
    val today = LocalDate.now()
    val isPast = selectedDate.isBefore(today)
    // Tests from the coach: waiting on a result (today on), and results logged on the day shown.
    val myTests by com.vasilisneo.trackstar.data.tests.TestStore.myTests.collectAsState()
    val openTests = myTests.openForMe()
    val myChallenges by com.vasilisneo.trackstar.data.tests.TestStore.myChallenges.collectAsState()
    val doneChallenges = com.vasilisneo.trackstar.data.tests.TestStore.doneChallenges(myChallenges)
    val testsDoneOnDay = myTests.doneOn(selectedDate)
    var openMyTest by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    val pendingTest by com.vasilisneo.trackstar.data.tests.TestStore.pendingMyTest.collectAsState()
    LaunchedEffect(pendingTest) {
        pendingTest?.let { openMyTest = it to false; com.vasilisneo.trackstar.data.tests.TestStore.pendingMyTest.value = null }
    }
    openMyTest?.let { (id, log) ->
        com.vasilisneo.trackstar.ui.screens.main.tests.MyTestDetailScreen(id, startLogging = log, onClose = { openMyTest = null })
    }
    // Chat with my coach: the nav-bar bubble, or a tapped push.
    val chatThreads by com.vasilisneo.trackstar.data.chat.ChatStore.threads.collectAsState()
    val coachThread = com.vasilisneo.trackstar.data.chat.ChatStore.coachThread(chatThreads)
    var openCoachChat by remember { mutableStateOf(false) }
    val pendingChat by com.vasilisneo.trackstar.data.chat.ChatStore.pendingAthleteChat.collectAsState()
    LaunchedEffect(openCoachChat) { if (!openCoachChat) com.vasilisneo.trackstar.data.chat.ChatStore.refresh() }
    LaunchedEffect(pendingChat) {
        if (pendingChat == null) return@LaunchedEffect
        com.vasilisneo.trackstar.data.chat.ChatStore.pendingAthleteChat.value = null
        com.vasilisneo.trackstar.data.chat.ChatStore.refresh()
        if (com.vasilisneo.trackstar.data.chat.ChatStore.coachThread(com.vasilisneo.trackstar.data.chat.ChatStore.threads.value) != null) openCoachChat = true
    }
    if (openCoachChat) coachThread?.let { t ->
        com.vasilisneo.trackstar.ui.screens.main.chat.ChatScreen(t.userId, t.name, t.avatarUrl, otherIsCoach = true, onClose = {
            openCoachChat = false
        })
    }
    // Per-widget visibility — users add/remove dashboard widgets via the gallery + long-press menu.
    val showStepsWidget = com.vasilisneo.trackstar.ui.util.rememberBooleanPref("widgetShowSteps", true)
    val showDietWidget = com.vasilisneo.trackstar.ui.util.rememberBooleanPref("widgetShowDiet", true)
    val showBookWidget = com.vasilisneo.trackstar.ui.util.rememberBooleanPref("widgetShowBook", true)
    // The first time this account can book with its coach, Book goes on Home (once: removed after
    // that, it stays removed).
    val bookContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(showBookSession) {
        if (!showBookSession) return@LaunchedEffect
        val prefs = bookContext.getSharedPreferences("trackstar_prefs", android.content.Context.MODE_PRIVATE)
        val key = "homeBookShown." + (com.vasilisneo.trackstar.data.auth.TokenStore(bookContext).userId ?: "anon")
        if (!prefs.getBoolean(key, false)) {
            prefs.edit().putBoolean(key, true).apply()
            showBookWidget.value = true
        }
    }
    // The workout (planned sessions / Plan session prompt) is a widget too — booking-only users can
    // hide it; pinned, it moves above every other card (mirrors iOS).
    val showWorkoutWidget = com.vasilisneo.trackstar.ui.util.rememberBooleanPref("widgetShowWorkout", true)
    // GPS activities (run / walk / ride): the Activity card records; the day's activities follow.
    val showActivityWidget = com.vasilisneo.trackstar.ui.util.rememberBooleanPref("widgetShowActivity", true)
    // Weight & BMI progress: the card opens the progress page, + logs a weigh-in.
    val showWeightWidget = com.vasilisneo.trackstar.ui.util.rememberBooleanPref("widgetShowWeight", true)
    var showWeightDetail by remember { mutableStateOf(false) }
    // Last night's sleep from Health Connect — starts off Home (it asks for Health Connect access)
    // and is added from the gallery.
    val showSleepWidget = com.vasilisneo.trackstar.ui.util.rememberBooleanPref("widgetShowSleep", false)
    var showSleepDetail by remember { mutableStateOf(false) }
    var showStepsDetail by remember { mutableStateOf(false) }
    var showLogWeight by remember { mutableStateOf(false) }
    var recordActivityType by remember { mutableStateOf<com.vasilisneo.trackstar.data.activity.ActivityType?>(null) }
    // A minimised recording ended from the watch: nothing to show it in (the recorder isn't open).
    val endedFromWatch = com.vasilisneo.trackstar.data.wear.LiveMirror.endedFromWatch
    androidx.compose.runtime.LaunchedEffect(endedFromWatch, recordActivityType) {
        if (endedFromWatch != null && recordActivityType == null) com.vasilisneo.trackstar.data.wear.LiveMirror.endedFromWatch = null
    }
    // Cardio: the recorder is for a machine indoors (no GPS).
    var recordIndoor by remember { mutableStateOf(false) }
    // Cardio: the machine list (the card opens it; the recorder opens for the one picked).
    var showCardioPicker by remember { mutableStateOf(false) }
    val showCardioWidget = com.vasilisneo.trackstar.ui.util.rememberBooleanPref("widgetShowCardio", true)
    // A recording minimised to Home shows as the live card at the top; one the app was closed in the
    // middle of (brought back paused) opens the recorder on it.
    val recorderSnapshot by com.vasilisneo.trackstar.data.activity.ActivityRecorder.snapshot.collectAsState()
    val recordingMinimised = recordActivityType == null &&
        (recorderSnapshot.state == com.vasilisneo.trackstar.data.activity.ActivityRecorder.State.Recording ||
            recorderSnapshot.state == com.vasilisneo.trackstar.data.activity.ActivityRecorder.State.Paused)
    val recorderContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        if (recordActivityType != null) return@LaunchedEffect
        val recorder = com.vasilisneo.trackstar.data.activity.ActivityRecorder
        val live = recorder.snapshot.value
        if (live.state == com.vasilisneo.trackstar.data.activity.ActivityRecorder.State.Idle) {
            recorder.savedDraft()?.let { draft ->
                // Outdoors it needs location to carry on; a machine session doesn't.
                val indoor = draft.indoor == true || com.vasilisneo.trackstar.data.activity.ActivityType.of(draft.type).isMachine
                if (!indoor && androidx.core.content.ContextCompat.checkSelfPermission(recorderContext, android.Manifest.permission.ACCESS_FINE_LOCATION) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED) return@let
                recorder.restore(recorderContext, draft)
                recordIndoor = indoor
                recordActivityType = recorder.snapshot.value.type
            }
        }
    }
    var openedActivity by remember { mutableStateOf<com.vasilisneo.trackstar.data.api.RecordedActivity?>(null) }
    var reportSession by remember { mutableStateOf<com.vasilisneo.trackstar.data.api.WorkoutSessionResponse?>(null) }
    /** Continue live was tapped with another workout going. */
    var continueBusy by remember { mutableStateOf(false) }
    val allActivities by com.vasilisneo.trackstar.data.activity.ActivityStore.activities.collectAsState()
    val activityPrefs = androidx.compose.ui.platform.LocalContext.current.let { ctx ->
        remember { ctx.getSharedPreferences("trackstar_prefs", android.content.Context.MODE_PRIVATE) }
    }
    // Ski / snowboard days: the Slopes card records; its map button opens the ski resorts browser.
    val showSlopesWidget = com.vasilisneo.trackstar.ui.util.rememberBooleanPref("widgetShowSlopes", true)
    var showResorts by remember { mutableStateOf(false) }
    var showGroups by remember { mutableStateOf(false) }
    var showRoutes by remember { mutableStateOf(false) }
    // Hiking: the card records a hike; its map button opens the trail browser ("Hike this" → guide).
    val showHikingWidget = com.vasilisneo.trackstar.ui.util.rememberBooleanPref("widgetShowHiking", true)
    var showTrails by remember { mutableStateOf(false) }
    var hikeGuide by remember { mutableStateOf<com.vasilisneo.trackstar.data.activity.Trail?>(null) }
    // Remote switch for trails (trackstar.fitness/trails/config.json) — hides the card's trail browser while off.
    val trailsEnabled by com.vasilisneo.trackstar.data.activity.TrailCatalog.enabled.collectAsState()
    LaunchedEffect(Unit) { com.vasilisneo.trackstar.data.activity.TrailCatalog.refreshEnabled() }
    val hikingVisible = showHikingWidget.value
    val lastSlopeType = { com.vasilisneo.trackstar.data.activity.ActivityType.of(activityPrefs.getString("slopesLastType", "ski")) }
    // Opens the recorder — or brings back the recording already going, whichever card it's from.
    val record: (com.vasilisneo.trackstar.data.activity.ActivityType, Boolean) -> Unit = { type, indoor ->
        val live = com.vasilisneo.trackstar.data.activity.ActivityRecorder.snapshot.value
        if (live.state == com.vasilisneo.trackstar.data.activity.ActivityRecorder.State.Recording ||
            live.state == com.vasilisneo.trackstar.data.activity.ActivityRecorder.State.Paused) {
            recordIndoor = live.indoor; recordActivityType = live.type
        } else {
            recordIndoor = indoor; recordActivityType = type
        }
    }
    val recordActivity = {
        hikeGuide = null
        // Hikes start from the Hiking card; the Activity card falls back to Run.
        val last = com.vasilisneo.trackstar.data.activity.ActivityType.of(activityPrefs.getString("activityLastType", "run"))
        record(if (last == com.vasilisneo.trackstar.data.activity.ActivityType.Hike)
            com.vasilisneo.trackstar.data.activity.ActivityType.Run else last, false)
    }
    val openCardio = {
        val live = com.vasilisneo.trackstar.data.activity.ActivityRecorder.snapshot.value.state
        if (live == com.vasilisneo.trackstar.data.activity.ActivityRecorder.State.Recording ||
            live == com.vasilisneo.trackstar.data.activity.ActivityRecorder.State.Paused) record(com.vasilisneo.trackstar.data.activity.ActivityType.Run, true)
        else showCardioPicker = true
    }
    // Widget order: long-press → Rearrange, then drag (HomeLayout.kt). Pins from before Rearrange
    // only seed the first layout.
    var layoutRaw by remember { mutableStateOf(activityPrefs.getString("homeLayout", null) ?: migratedHomeLayout(activityPrefs)) }
    val layout = remember(layoutRaw) { HomeLayout.parse(layoutRaw) }
    var rearranging by remember { mutableStateOf(false) }
    val drag = remember { HomeDragState() }
    // A past day's steps: the workout shows "No data" only when there were none either.
    val stepsContext = androidx.compose.ui.platform.LocalContext.current
    val health = remember { com.vasilisneo.trackstar.data.health.HealthConnectManager(stepsContext) }
    var pastSteps by remember(selectedDate) { mutableStateOf<Int?>(null) }
    LaunchedEffect(selectedDate, isPast) {
        pastSteps = if (!isPast) null else if (health.isAvailable && health.hasStepsPermission()) health.steps(selectedDate) else 0
    }
    // Month shown in the Today pill while the week wheel moves (null = show "Today").
    var monthPill by remember { mutableStateOf<String?>(null) }
    var showWidgetGallery by remember { mutableStateOf(false) }
    val hasHiddenWidgets = !showWorkoutWidget.value || !showStepsWidget.value || !showActivityWidget.value || !showSlopesWidget.value || !showHikingWidget.value || !showDietWidget.value || !showWeightWidget.value || !showSleepWidget.value || !showCardioWidget.value || (showBookSession && !showBookWidget.value)

    val displaySessions = viewModel.displaySessions
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Collapse progresses 0→1 over the first ~56dp of scroll (or instantly once past the first item).
    val thresholdPx = with(density) { 56.dp.toPx() }
    val collapse by androidx.compose.runtime.remember {
        androidx.compose.runtime.derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / thresholdPx).coerceIn(0f, 1f)
        }
    }
    // Full header height (measured at rest) → the scroll content's top padding, so content scrolls
    // UNDER the header rather than bleeding out below the day strip.
    var headerHeightPx by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(0) }
    val headerHeightDp = with(density) { headerHeightPx.toDp() }
    // The header's live height (it shrinks as it collapses) — the Today pill hangs just below it.
    var headerNowPx by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(0) }
    // "Today" pill under the day strip when viewing another day (the month while the week wheel
    // moves). It overlays the content, but at rest the content moves down by its height so the pill
    // never sits on a card.
    val showTodayPill = selectedDate != today || monthPill != null
    val todaySpace by androidx.compose.animation.core.animateDpAsState(if (showTodayPill) 44.dp else 0.dp, label = "todaySpace")
    // Backdrop-blur source (the list) + child (the header) — real frosted glass like iOS.
    val hazeState = androidx.compose.runtime.remember { HazeState() }
    var commentingExercise by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<ExerciseData?>(null) }
    // The missed session whose detail sheet is open (null = closed), mirroring MyWorkoutView's
    // `missedSession` @State on iOS.
    var missedSession by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<PlannedSessionResponse?>(null) }
    // Which upcoming session cards are expanded to show their exercises (mirrors iOS's
    // expandedSessionIds).
    val expandedSessionIds = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateListOf<String>() }

    val monthFmt = java.time.format.DateTimeFormatter.ofPattern("MMM", Locale.getDefault())
    val dayLabel = if (selectedDate == today) "Today" else selectedDate.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    val dateLabel = "${selectedDate.dayOfMonth} ${selectedDate.format(monthFmt)}"

    // Horizontal swipe changes the day (left = next, right = previous), matching iOS's MyWorkoutView.
    // detectHorizontalDragGestures waits for horizontal slop, so vertical list scrolling still works.
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // No day-swipe on the content any more (it fought with taps on the cards) — weeks are paged by
    // swiping the day strip instead (CollapsingDayStrip).
    val dayActivities = com.vasilisneo.trackstar.data.activity.ActivityStore.activitiesOn(selectedDate, allActivities)
    // The day card shows recordings whether or not the Activity widget (which used to load them) is on Home.
    LaunchedEffect(Unit) { com.vasilisneo.trackstar.data.activity.ActivityStore.refresh() }

    // A past day shows what happened: the workout, steps, the activities recorded, diet and weight.
    // Recording and booking are for today on (while rearranging everything shows, so it can move).
    val recordable = !isPast || rearranging

    // What was done on the day — logged workouts and recorded activities — for the card at the top.
    val dayDoneItems = viewModel.completedOnSelectedDay.map { DayDoneItem.Workout(it) } +
        dayActivities.map { DayDoneItem.Activity(it) }
    // The planned sessions that still get a card in the workout section (logged ones are in the day card).
    val workoutCards = displaySessions.filter { it !is SessionDisplay.Completed }
    // Everything on the day is logged (shown in the day card at the top) — no Plan / Copy prompt.
    val dayWorkoutDone = workoutCards.isEmpty() && viewModel.completedOnSelectedDay.isNotEmpty()

    // A past day with no steps (once known), tests, coaching sessions or anything done.
    fun pastDayQuiet(): Boolean = isPast && pastSteps != null && testsDoneOnDay.isEmpty() && dayDoneItems.isEmpty() &&
        !(isCoach && viewModel.coachDaySlots.isNotEmpty())

    // Days the Plan session card was closed on (yyyy-MM-dd, comma-separated) — hidden for that day only.
    var hiddenPlanDays by remember { mutableStateOf(activityPrefs.getString("hiddenPlanPromptDays", "").orEmpty()) }
    val planPromptHidden = selectedDate.toString() in hiddenPlanDays.split(",")

    /** Whether a widget shows on Home right now (added, and something to show for the day). */
    fun isShown(w: HomeWidget): Boolean = when (w) {
        // A past day without a workout: only to say "No data" when nothing else shows.
        HomeWidget.Workout -> showWorkoutWidget.value && (workoutCards.isNotEmpty() || (!isPast && !dayWorkoutDone && !planPromptHidden) || rearranging ||
            (pastDayQuiet() && HomeWidget.entries.all { it == HomeWidget.Workout || !isShown(it) }))
        HomeWidget.Steps -> showStepsWidget.value && (!isPast || (pastSteps ?: 0) > 0)
        HomeWidget.Activity -> showActivityWidget.value && recordable
        // The day's activities show in the day card at the top of Home now.
        HomeWidget.Activities -> false
        HomeWidget.Slopes -> showSlopesWidget.value && recordable
        HomeWidget.Hiking -> hikingVisible && recordable
        HomeWidget.Book -> showBookSession && !isPast && showBookWidget.value
        HomeWidget.Diet -> showDietWidget.value
        HomeWidget.Weight -> showWeightWidget.value
        // The night before the day shown — nothing yet for a day still to come.
        HomeWidget.Sleep -> showSleepWidget.value && (rearranging || !selectedDate.isAfter(today))
        // Not on Android yet.
        HomeWidget.Cardio -> showCardioWidget.value && recordable
    }

    /** A past day with nothing to show: no steps (once known), tests, coaching sessions or widgets. */
    fun pastDayIsEmpty(): Boolean = pastDayQuiet() && HomeWidget.entries.all { it == HomeWidget.Workout || !isShown(it) }

    fun remove(w: HomeWidget) = when (w) {
        HomeWidget.Workout -> showWorkoutWidget.value = false
        HomeWidget.Steps -> showStepsWidget.value = false
        HomeWidget.Activity -> showActivityWidget.value = false
        HomeWidget.Slopes -> showSlopesWidget.value = false
        HomeWidget.Hiking -> showHikingWidget.value = false
        HomeWidget.Book -> showBookWidget.value = false
        HomeWidget.Diet -> showDietWidget.value = false
        HomeWidget.Weight -> showWeightWidget.value = false
        HomeWidget.Sleep -> showSleepWidget.value = false
        HomeWidget.Cardio -> showCardioWidget.value = false
        HomeWidget.Activities -> Unit
    }

    val hidePlanPrompt = {
        val todayKey = LocalDate.now().toString()
        val days = hiddenPlanDays.split(",").filter { it.isNotEmpty() && it >= todayKey } + selectedDate.toString()
        hiddenPlanDays = days.joinToString(",")
        activityPrefs.edit().putString("hiddenPlanPromptDays", hiddenPlanDays).apply()
    }

    // The day's workout — planned / completed / missed sessions, or the Plan session prompt.
    val workoutSection: @Composable (openMenu: () -> Unit) -> Unit = { openMenu ->
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (workoutCards.isEmpty()) {
                if (isPast) { if (pastDayIsEmpty()) NoDataForDay() }
                else if (!dayWorkoutDone && !planPromptHidden) Box {
                    PlanSessionCard(
                        lastWeek = viewModel.lastWeekSessions,
                        weekdayName = selectedDate.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH),
                        onPlan = onScheduleWorkout,
                        onCopyLastWeek = { viewModel.copyLastWeekPlan() },
                        onLongPress = openMenu,
                    )
                    // Close: hides the card for this day only.
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(10.dp).size(28.dp).clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.35f)).clickable(onClick = hidePlanPrompt),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = tr("Hide"), tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(15.dp))
                    }
                }
            } else workoutCards.forEach { display ->
                when (display) {
                    is SessionDisplay.Upcoming -> androidx.compose.runtime.key("session-${display.planned.id}") {
                        // The session in progress shows as the live card at the top instead.
                        if (activeSession == null || activeSession.planSessionId != display.planned.id) {
                            val sid = display.planned.id ?: ""
                            SessionDashboardCard(
                                session = display.planned,
                                expanded = expandedSessionIds.contains(sid),
                                onToggleExpand = {
                                    if (expandedSessionIds.contains(sid)) expandedSessionIds.remove(sid)
                                    else expandedSessionIds.add(sid)
                                },
                                comments = viewModel.exerciseComments,
                                onCommentsTap = { commentingExercise = it },
                                // Free tier: 3 logged sessions/week (FeatureGate). At the
                                // cap, starting/quick-logging opens the paywall instead.
                                onStart = {
                                    if (!viewModel.canStartSession) paidFeature = com.vasilisneo.trackstar.ui.screens.subscription.PaidFeature.UnlimitedSessions
                                    else onStartSession(selectedDate, sid.ifBlank { return@SessionDashboardCard })
                                },
                                onQuickLog = {
                                    if (!viewModel.canStartSession) paidFeature = com.vasilisneo.trackstar.ui.screens.subscription.PaidFeature.UnlimitedSessions
                                    else onQuickLog(selectedDate, sid.ifBlank { return@SessionDashboardCard })
                                },
                            )
                        }
                    }
                    // Shown in the day card at the top of Home instead.
                    is SessionDisplay.Completed -> Unit
                    is SessionDisplay.Missed -> {
                        // One already running for this day (started late) is the live card at the top.
                        if (activeSession == null || activeSession.planSessionId != display.planned.id) {
                            MissedSessionCard(session = display.planned, onClick = { missedSession = display.planned })
                        }
                    }
                }
            }
        }
    }

    // One widget's card; `half` when it sits beside another.
    val widgetView: @Composable (w: HomeWidget, half: Boolean, openMenu: () -> Unit) -> Unit = { w, half, openMenu ->
        when (w) {
            HomeWidget.Workout -> workoutSection(openMenu)
            HomeWidget.Steps ->
                if (half) com.vasilisneo.trackstar.ui.screens.main.StepsHalfTile(date = selectedDate)
                else com.vasilisneo.trackstar.ui.screens.main.DailyStepsCard(date = selectedDate)
            HomeWidget.Activity -> com.vasilisneo.trackstar.ui.screens.main.activity.ActivityHomeCard(date = selectedDate,
                onRecord = recordActivity, onGroups = { showGroups = true }, onLongPress = openMenu,
                onRoutes = { showRoutes = true })
            HomeWidget.Activities ->
                if (dayActivities.isEmpty()) ActivitiesPlaceholder()
                else com.vasilisneo.trackstar.ui.screens.main.activity.ActivityCarouselCard(dayActivities, onOpen = { openedActivity = it })
            HomeWidget.Slopes -> com.vasilisneo.trackstar.ui.screens.main.activity.SlopesHomeCard(
                date = selectedDate, lastType = lastSlopeType(),
                onRecord = { hikeGuide = null; record(lastSlopeType(), false) },
                // Resort and trail maps are paid — Free gets the upgrade screen.
                onResorts = { if (com.vasilisneo.trackstar.data.billing.FeatureGate.hasOutdoorMaps(com.vasilisneo.trackstar.data.billing.FeatureGate.currentPlan)) showResorts = true else paidFeature = com.vasilisneo.trackstar.ui.screens.subscription.PaidFeature.OutdoorMaps },
                onGroups = { showGroups = true },
                onLongPress = openMenu,
            )
            HomeWidget.Hiking -> com.vasilisneo.trackstar.ui.screens.main.activity.HikingHomeCard(
                date = selectedDate,
                onRecord = { hikeGuide = null; record(com.vasilisneo.trackstar.data.activity.ActivityType.Hike, false) },
                // The trail browser only while trails are switched on; otherwise the card just records hikes.
                onTrails = if (!trailsEnabled) null else { { if (com.vasilisneo.trackstar.data.billing.FeatureGate.hasOutdoorMaps(com.vasilisneo.trackstar.data.billing.FeatureGate.currentPlan)) showTrails = true else paidFeature = com.vasilisneo.trackstar.ui.screens.subscription.PaidFeature.OutdoorMaps } },
                onGroups = { showGroups = true },
                onLongPress = openMenu,
            )
            HomeWidget.Book ->
                if (half) BookHalfTile(viewModel.nextAvailableSlots, loading = !viewModel.bookingsLoaded, coach = viewModel.coachBooking)
                else BookSessionDashboardCard(viewModel.nextAvailableSlots, loading = !viewModel.bookingsLoaded, coach = viewModel.coachBooking,
                    booked = viewModel.bookingsForCurrentDay, isToday = selectedDate == today,
                    dayLabel = selectedDate.format(java.time.format.DateTimeFormatter.ofPattern("EEE d", java.util.Locale.getDefault())))
            HomeWidget.Diet -> com.vasilisneo.trackstar.ui.screens.main.diet.DietHomeCard(onOpen = onOpenDiet, date = selectedDate,
                half = half, onLongPress = openMenu)
            HomeWidget.Weight -> com.vasilisneo.trackstar.ui.screens.main.weight.WeightCard(
                onOpen = { showWeightDetail = true }, onLog = { showLogWeight = true }, half = half, onLongPress = openMenu,
                pastDay = if (isPast) selectedDate else null)
            HomeWidget.Sleep -> com.vasilisneo.trackstar.ui.screens.main.SleepCard(date = selectedDate,
                onOpen = { showSleepDetail = true }, half = half, onLongPress = openMenu)
            HomeWidget.Cardio -> com.vasilisneo.trackstar.ui.screens.main.activity.CardioHomeCard(date = selectedDate,
                onRecord = openCardio, onLongPress = openMenu)
        }
    }

    // A widget on Home: long-press for Rearrange / Remove; while rearranging it wobbles and can be
    // dragged onto another (above, below, or beside it).
    val widgetCell: @Composable (w: HomeWidget, half: Boolean, seed: Int, modifier: Modifier) -> Unit = { w, half, seed, modifier ->
        androidx.compose.runtime.DisposableEffect(w) { onDispose { drag.rects.remove(w) } }
        if (rearranging) {
            Box(modifier.homeCell(drag, w).homeJiggle(drag.dragging == null, seed)
                .graphicsLayer { alpha = if (drag.dragging == w) 0.3f else 1f }) {
                widgetView(w, half) {}
                // Taps don't reach the card while rearranging.
                Box(Modifier.matchParentSize().clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null) {})
                HomeDropIndicator(drag.hint?.takeIf { it.first == w }?.second, Modifier.matchParentSize())
            }
        } else {
            com.vasilisneo.trackstar.ui.components.IosContextMenu(
                actions = buildList {
                    add(com.vasilisneo.trackstar.ui.components.ContextMenuAction("Rearrange", Icons.Filled.OpenWith, onClick = {
                        rearranging = true
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    }))
                    if (w != HomeWidget.Activities) add(com.vasilisneo.trackstar.ui.components.ContextMenuAction(
                        "Remove from Home", Icons.Filled.RemoveCircleOutline, destructive = true, onClick = { remove(w) }))
                },
                modifier = modifier.homeCell(drag, w),
                onClick = when (w) {
                    HomeWidget.Activity -> recordActivity
                    HomeWidget.Slopes -> { { record(lastSlopeType(), false) } }
                    HomeWidget.Hiking -> { { hikeGuide = null; record(com.vasilisneo.trackstar.data.activity.ActivityType.Hike, false) } }
                    HomeWidget.Cardio -> openCardio
                    HomeWidget.Book -> onBookSession
                    HomeWidget.Diet -> onOpenDiet
                    HomeWidget.Weight -> { { showWeightDetail = true } }
                    HomeWidget.Sleep -> { { showSleepDetail = true } }
                    HomeWidget.Steps -> { { showStepsDetail = true } }
                    else -> { {} }
                },
            ) { openMenu -> widgetView(w, half, openMenu) }
        }
    }

    Box(modifier = Modifier.fillMaxSize().trackstarBackground()) {
        // Content — scrolls beneath the header (padded down by the header's full height).
        // No spinner while the week loads: like iOS, the widgets show straight away (the week is
        // painted from the Room cache first; booking cards shimmer until the refresh lands).
        // One list: the day's bookings, then the widgets in the order the user arranged them.
        LazyColumn(
            state = listState,
            userScrollEnabled = drag.dragging == null,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp, end = 16.dp,
                top = (if (headerHeightDp > 0.dp) headerHeightDp else 150.dp) + 4.dp + todaySpace,
                // Clear the floating tab bar with a comfortable gap above it (matches the
                // space iOS leaves below the last card).
                bottom = com.vasilisneo.trackstar.ui.components.tabBarContentBottomPadding(),
            ),
            // iOS: MyWorkoutView.cardGap.
            verticalArrangement = Arrangement.spacedBy(15.dp),
            modifier = Modifier.fillMaxSize().haze(hazeState)
                .homeDragContainer(drag)
                .homeRearrangeGestures(drag, rearranging,
                    onPickUp = {
                        val w = drag.dragging
                        drag.draggingHalf = layout.rows.firstOrNull { w in it }?.count(::isShown) == 2
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    },
                    canPair = { d, t -> layout.canPair(d, t, ::isShown) },
                    onDrop = { w, target, zone ->
                        val updated = layout.move(w, target, zone, ::isShown)
                        layoutRaw = updated.raw
                        activityPrefs.edit().putString("homeLayout", updated.raw).apply()
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    })
        ) {
            item { com.vasilisneo.trackstar.ui.components.OfflineBanner() }
            // A minimised workout / recording stays first, on every day.
            if (activeSession != null) item(key = "live-session") { LiveSessionCard(activeSession, onOpen = onResumeSession,
                onSaved = onStaleSessionSaved, onDiscard = onDiscardSession) }
            if (recordingMinimised) item(key = "live-recording") {
                LiveRecordingCard(recorderSnapshot, onOpen = { recordIndoor = recorderSnapshot.indoor; recordActivityType = recorderSnapshot.type })
            }
            // A recording going on the watch, with its controls.
            com.vasilisneo.trackstar.data.wear.LiveMirror.watchRecording?.let { watchRecording ->
                item(key = "watch-recording") { WatchRecordingCard(watchRecording) }
            }
            // A session the coach cancelled: their reason, Rebook (opens booking) or Dismiss.
            items(viewModel.cancelledBookings, key = { "cancelled-${it.id}" }) { slot ->
                com.vasilisneo.trackstar.ui.screens.main.coach.CancelledSessionCard(slot,
                    onRebook = { viewModel.dismissCancelledBooking(slot); onBookSession() },
                    onDismiss = { viewModel.dismissCancelledBooking(slot) })
            }
            if (rearranging) item(key = "rearrange-hint") { RearrangeHint() }
            // What was done on this day — logged workouts and recorded activities.
            if (!rearranging && dayDoneItems.isNotEmpty()) item(key = "day-done") {
                DayDoneCard(dayDoneItems, day = selectedDate,
                    title = if (selectedDate == today) tr("Today")
                        else selectedDate.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMM", java.util.Locale.getDefault())),
                    onOpenWorkout = { reportSession = it }, onOpenActivity = { openedActivity = it },
                    onContinue = { s, live -> if (live && activeSession != null) continueBusy = true else onContinueWorkout(s, live) })
            }
            // Coach: the sessions they run on this day (the same strip as the coach tab's Session
            // booking tile); tap for the schedule on that day.
            val coachDay = viewModel.coachDaySlots
            if (isCoach && coachDay.isNotEmpty()) {
                item(key = "coach-day") {
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill)
                        .loadingShimmer(!viewModel.bookingsLoaded)
                        .clickable { onOpenCoachSchedule(selectedDate.toString()) }) {
                        BookedTodayStrip(coachDay, isToday = selectedDate == today,
                            dayLabel = selectedDate.format(java.time.format.DateTimeFormatter.ofPattern("EEE d", java.util.Locale.getDefault())),
                            badge = "Coaching" to Icons.Filled.FitnessCenter) { slot ->
                            val booked = (slot.capacity - slot.remaining).coerceAtLeast(0)
                            "${slot.startTime}–${slot.endTime} · " +
                                (if (booked == 0) tr("No bookings yet") else trf("%s booked", "$booked/${slot.capacity}"))
                        }
                    }
                }
            }
            // Tests logged on this day: what I did, and how it compares with last time.
            if (testsDoneOnDay.isNotEmpty()) item(key = "tests-done") {
                com.vasilisneo.trackstar.ui.screens.main.tests.MyTestResultsDayCard(testsDoneOnDay, onOpen = { openMyTest = it.id to false })
            }
            // Tests the coach set that are waiting on a result.
            // …and the challenges I've done, with my place.
            if (!isPast && (openTests.isNotEmpty() || doneChallenges.isNotEmpty())) item(key = "tests-open") {
                com.vasilisneo.trackstar.ui.screens.main.tests.MyTestsHomeCard(openTests,
                    onOpen = { openMyTest = it.id to false }, onLog = { openMyTest = it.id to true },
                    challenges = doneChallenges, onOpenChallenge = { openMyTest = it.id to false })
            }
            // The widgets: one full width, or two side by side (a partner that isn't showing leaves
            // the other full width).
            layout.rows.forEachIndexed { index, row ->
                val shown = row.filter(::isShown)
                if (shown.size == 2) item(key = "row-${shown[0].key}-${shown[1].key}") {
                    Row(horizontalArrangement = Arrangement.spacedBy(15.dp), modifier = Modifier.fillMaxWidth()) {
                        shown.forEachIndexed { i, w -> widgetCell(w, true, index * 2 + i, Modifier.weight(1f)) }
                    }
                } else if (shown.size == 1) item(key = "row-${shown[0].key}") {
                    widgetCell(shown[0], false, index * 2, Modifier)
                }
            }
            // Add widget — after the last card, styled like one (mirrors iOS).
            if (hasHiddenWidgets && !rearranging && !isPast) item(key = "add-widget") {
                Box(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                    AddWidgetButton(onClick = { showWidgetGallery = true })
                }
            }
        }

        // The widget being dragged follows the finger (the one in the list fades meanwhile).
        val dragged = drag.dragging
        if (dragged != null && drag.size.width > 0f) {
            Box(
                Modifier
                    .offset { androidx.compose.ui.unit.IntOffset((drag.finger.x - drag.grab.x).toInt(), (drag.finger.y - drag.grab.y).toInt()) }
                    .size(with(density) { drag.size.width.toDp() }, with(density) { drag.size.height.toDp() })
                    .graphicsLayer {
                        scaleX = 1.04f; scaleY = 1.04f; alpha = 0.95f
                        shadowElevation = 24.dp.toPx(); shape = RoundedCornerShape(20.dp)
                    }
            ) { widgetView(dragged, drag.draggingHalf) {} }
        }
        // Near the top or bottom while dragging, the page scrolls.
        LaunchedEffect(dragged) {
            if (dragged == null) return@LaunchedEffect
            val edge = with(density) { 90.dp.toPx() }
            while (drag.dragging != null) {
                val h = listState.layoutInfo.viewportSize.height
                val y = drag.finger.y
                val step = when {
                    y < headerHeightPx + edge -> -18f
                    y > h - edge -> 18f
                    else -> 0f
                }
                if (step != 0f) {
                    listState.scrollBy(step)
                    drag.hint = drag.zoneAt(drag.finger) { d, t -> layout.canPair(d, t, ::isShown) }
                }
                kotlinx.coroutines.delay(16)
            }
        }

        // Fixed header overlay: avatar row + collapsing day strip. Its background fades in on
        // scroll so content passing beneath it is hidden — but as a vertical gradient that stays
        // opaque behind the avatar/strip and fades out over the last stretch, so content slides
        // under it softly instead of meeting a flat near-black edge (Android can't blur like iOS).
        val headerAlpha = (collapse * 2.5f).coerceIn(0f, 1f)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                // Solid fallback under the frost: where blur isn't available (emulators, some
                // devices) the cards would otherwise show straight through the date strip.
                .background(Color(0xFF1C2236).copy(alpha = 0.92f * headerAlpha))
                // Frosted glass: blurs the list behind the header, tint ramping in on scroll so
                // the top stays clear (glow shows through) — matches iOS's ultraThinMaterial.
                .hazeChild(
                    state = hazeState,
                    style = HazeStyle(
                        // Transparent base so at rest the header shows the gradient (no dark bar).
                        // A LIGHT tint (not the dark base) so the frost LIGHTENS the blurred content
                        // like iOS's ultraThinMaterial — a lighter grey band, not a darker one.
                        backgroundColor = Color.Transparent,
                        // Semi-opaque frosted-grey band: on real devices the blur softens content;
                        // on emulators (no RenderEffect blur) this opacity alone obscures it so the
                        // header doesn't read as a see-through pane. Grey (not the dark base) keeps
                        // it the lighter frosted colour iOS shows.
                        tint = HazeTint(Color(0xFF3B3B46).copy(alpha = 0.82f * headerAlpha)),
                        blurRadius = 40.dp,
                    ),
                )
                .statusBarsPadding()
        ) {
          // Measured without the Today pill (the list leaves room for that with todaySpace).
          val statusTop = androidx.compose.foundation.layout.WindowInsets.statusBars.getTop(density)
          Column(Modifier.onSizeChanged {
              val h = it.height + statusTop
              if (collapse < 0.01f && it.height > 0) headerHeightPx = h
              headerNowPx = h
          }) {
            // Top row: profile avatar + schedule (calendar) button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                ProfileAvatarButton(initials = viewModel.userInitials, onClick = onProfileClick)
                Spacer(modifier = Modifier.weight(1f))
                // Booking now lives in the dashboard "Book a session" card (matches iOS, which
                // dropped the nav-bar book button).
                if (rearranging) {
                    Box(
                        modifier = Modifier.height(44.dp).clip(CircleShape).background(TrackstarAccent)
                            .clickable { rearranging = false; drag.end() }.padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("Done", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
                } else Row(verticalAlignment = Alignment.CenterVertically) {
                  if (coachThread != null) {
                    com.vasilisneo.trackstar.ui.screens.main.chat.ChatNavButton(coachThread.unread) { openCoachChat = true }
                    Spacer(modifier = Modifier.size(10.dp))
                  }
                  Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.15f))
                        .clickable(onClick = onScheduleWorkout),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = "Schedule workout", tint = Color.White, modifier = Modifier.size(18.dp))
                  }
                }
            }

            CollapsingDayStrip(
                collapse = collapse,
                selectedDate = selectedDate,
                today = today,
                dayLabel = dayLabel,
                dateLabel = dateLabel,
                onSelect = { viewModel.goToDate(it) },
                onMonthPill = { monthPill = it },
                onWeekSettled = { monday ->
                    // This week → today. Otherwise swiped back → that week's Sunday (the day right
                    // before the week you came from); swiped forward → its Monday. Whatever day
                    // was selected (as on iOS).
                    val now = java.time.LocalDate.now()
                    val back = monday < selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    viewModel.goToDate(when {
                        monday == now.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) -> now
                        back -> monday.plusDays(6)
                        else -> monday
                    })
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                },
            )
          }

          // "Today" pill — just below the day strip when viewing another day; jumps back to today.
          // While the week wheel moves it shows the month instead, then turns back into "Today".
          androidx.compose.animation.AnimatedVisibility(
              visible = showTodayPill,
              enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.85f),
              exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.scaleOut(targetScale = 0.85f),
              // Inside the header, so its frosted background covers the pill when scrolled (as on iOS).
              modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 4.dp),
          ) {
              Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  modifier = Modifier
                      .animateContentSize()
                      .clickable(
                          interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                          indication = null,
                      ) {
                          viewModel.goToDate(today)
                          haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                      }
                      .padding(horizontal = 16.dp, vertical = 8.dp),
              ) {
                  val month = monthPill
                  Icon(
                      if (month != null) Icons.Filled.CalendarMonth else Icons.AutoMirrored.Filled.Undo,
                      contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp),
                  )
                  androidx.compose.animation.AnimatedContent(targetState = month ?: "Today", label = "todayPill") { label ->
                      // No background — a soft shadow keeps the label readable over cards when scrolled.
                      Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                          style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(
                              Color.Black.copy(alpha = 0.6f), androidx.compose.ui.geometry.Offset(0f, 2f), 12f)))
                  }
              }
          }
        }

    }

    missedSession?.let { planned ->
        val exercises = planned.exercises.orEmpty()
        val sessionId = planned.id
        MissedSessionSheet(
            workoutTitle = planned.title?.takeIf { it.isNotBlank() } ?: "Workout",
            exercises = exercises,
            // Only offer the actions when the session can actually be started/logged. Both paths
            // enforce the free-tier weekly cap (paywall on overflow) like the Upcoming card.
            onStart = if (sessionId != null) {
                {
                    missedSession = null
                    if (!viewModel.canStartSession) paidFeature = com.vasilisneo.trackstar.ui.screens.subscription.PaidFeature.UnlimitedSessions else onStartSession(selectedDate, sessionId)
                }
            } else null,
            onQuickLog = if (sessionId != null) {
                {
                    missedSession = null
                    if (!viewModel.canStartSession) paidFeature = com.vasilisneo.trackstar.ui.screens.subscription.PaidFeature.UnlimitedSessions else onQuickLog(selectedDate, sessionId)
                }
            } else null,
            onDismiss = { missedSession = null },
        )
    }

    commentingExercise?.let { exercise ->
        val exId = exercise.id ?: ""
        ExerciseCommentsSheet(
            exerciseName = exercise.name ?: "Exercise",
            exerciseId = exId,
            weekIdentifier = viewModel.weekId,
            authorName = viewModel.authorName,
            authorRole = viewModel.authorRole,
            initialComments = viewModel.exerciseComments[exId] ?: emptyList(),
            onCommentsUpdated = { viewModel.setCommentsFor(exId, it) },
            onDismiss = { commentingExercise = null },
        )
    }

    recordActivityType?.let { type ->
        com.vasilisneo.trackstar.ui.screens.main.activity.ActivityRecorderDialog(initialType = type,
            onClose = { recordActivityType = null; hikeGuide = null },
            // The recording keeps going (GPS, notification, live sharing); the live card brings it back.
            onMinimize = { recordActivityType = null },
            indoor = recordIndoor,
            // A trail (hikes) or a popular route to follow, when one was picked.
            guide = hikeGuide)
    }
    if (showTrails) {
        com.vasilisneo.trackstar.ui.screens.main.activity.TrailsDialog(
            onClose = { showTrails = false },
            onHike = { route -> showTrails = false; hikeGuide = route; record(com.vasilisneo.trackstar.data.activity.ActivityType.Hike, false) },
        )
    }
    if (showRoutes) {
        com.vasilisneo.trackstar.ui.screens.main.activity.RoutesDialog(
            onClose = { showRoutes = false },
            onStart = { route ->
                showRoutes = false
                hikeGuide = com.vasilisneo.trackstar.data.activity.RouteStore.guide(route)
                record(route.activityType, false)
            },
        )
    }
    if (showGroups) {
        com.vasilisneo.trackstar.ui.screens.main.activity.GroupsDialog(onClose = { showGroups = false }, onUpgrade = onUpgrade)
    }
    if (showResorts) {
        com.vasilisneo.trackstar.ui.screens.main.activity.ResortsDialog(
            onClose = { showResorts = false },
            onRecord = { showResorts = false; hikeGuide = null; record(lastSlopeType(), false) },
        )
    }
    openedActivity?.let { a ->
        com.vasilisneo.trackstar.ui.screens.main.activity.ActivityDetailDialog(activity = a, onClose = { openedActivity = null })
    }
    reportSession?.let { s ->
        com.vasilisneo.trackstar.ui.screens.main.activity.AppSheet(onDismissRequest = { reportSession = null }) {
            com.vasilisneo.trackstar.ui.screens.main.stats.SessionReportScreen(session = s, onClose = { reportSession = null })
        }
    }

    if (continueBusy) androidx.compose.material3.AlertDialog(
        onDismissRequest = { continueBusy = false },
        title = { Text("A workout is already going") },
        text = { Text("Finish or discard it first, then continue this one.") },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { continueBusy = false }) { Text("OK") } },
    )

    if (showCardioPicker) com.vasilisneo.trackstar.ui.screens.main.activity.CardioPickerSheet(
        last = activityPrefs.getString("cardioLastType", null)?.let { com.vasilisneo.trackstar.data.activity.ActivityType.of(it) },
        onPick = { type -> showCardioPicker = false; activityPrefs.edit().putString("cardioLastType", type.raw).apply(); record(type, true) },
        onDismiss = { showCardioPicker = false },
    )
    if (showWeightDetail) com.vasilisneo.trackstar.ui.screens.main.weight.WeightDetailSheet { showWeightDetail = false }
    if (showStepsDetail) com.vasilisneo.trackstar.ui.screens.main.StepsDetailSheet { showStepsDetail = false }
    if (showSleepDetail) com.vasilisneo.trackstar.ui.screens.main.SleepDetailSheet { showSleepDetail = false }
    if (showLogWeight) com.vasilisneo.trackstar.ui.screens.main.weight.LogWeightSheet { showLogWeight = false }

    if (showWidgetGallery) {
        val hidden = buildList {
            if (!showWorkoutWidget.value) add(AddableWidget("workout") { showWorkoutWidget.value = true })
            if (!showStepsWidget.value) add(AddableWidget("steps") { showStepsWidget.value = true })
            if (!showActivityWidget.value) add(AddableWidget("activity") { showActivityWidget.value = true })
            if (!showSlopesWidget.value) add(AddableWidget("slopes") { showSlopesWidget.value = true })
            if (!showHikingWidget.value) add(AddableWidget("hiking") { showHikingWidget.value = true })
            if (!showDietWidget.value) add(AddableWidget("diet") { showDietWidget.value = true })
            if (!showWeightWidget.value) add(AddableWidget("weight") { showWeightWidget.value = true })
            if (!showSleepWidget.value) add(AddableWidget("sleep") { showSleepWidget.value = true })
            if (!showCardioWidget.value) add(AddableWidget("cardio") { showCardioWidget.value = true })
            if (showBookSession && !showBookWidget.value) add(AddableWidget("book") { showBookWidget.value = true })
        }
        WidgetGallerySheet(
            hidden = hidden,
            onDismiss = { showWidgetGallery = false },
        ) { id ->
            when (id) {
                "workout" -> FullPromptCard(Icons.Filled.FitnessCenter, "Workout", "Your planned sessions, or plan one for the day.")
                "steps" -> com.vasilisneo.trackstar.ui.screens.main.DailyStepsCard(date = selectedDate, preview = true)
                "activity" -> com.vasilisneo.trackstar.ui.screens.main.activity.ActivityHomeCard(date = selectedDate, onRecord = {}, preview = true)
                "hiking" -> com.vasilisneo.trackstar.ui.screens.main.activity.HikingHomeCard(date = selectedDate, onRecord = {}, onTrails = {}, preview = true)
                "slopes" -> com.vasilisneo.trackstar.ui.screens.main.activity.SlopesHomeCard(date = selectedDate, lastType = lastSlopeType(), onRecord = {}, onResorts = {}, preview = true)
                "diet" -> com.vasilisneo.trackstar.ui.screens.main.diet.DietHomeCard(onOpen = {}, date = selectedDate, preview = true)
                "weight" -> com.vasilisneo.trackstar.ui.screens.main.weight.WeightCard(onOpen = {}, onLog = {}, preview = true)
                "sleep" -> com.vasilisneo.trackstar.ui.screens.main.SleepCard(date = today, preview = true)
                "cardio" -> com.vasilisneo.trackstar.ui.screens.main.activity.CardioHomeCard(date = selectedDate, onRecord = {}, preview = true)
                "book" -> BookSessionDashboardCard(viewModel.nextAvailableSlots, loading = !viewModel.bookingsLoaded, coach = viewModel.coachBooking)
            }
        }
        LaunchedEffect(hidden.isEmpty()) { if (hidden.isEmpty()) showWidgetGallery = false }
    }
}

// Trimmed text box (no font padding, centered line) so the day label/number sit tightly.
private val TightText = androidx.compose.ui.text.TextStyle(
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.Both),
)

// Day strip that collapses on scroll (ports MyWorkoutView.dayStrip): a horizontally paging wheel of
// weeks (flick through weeks; when it settles the same weekday is selected) with a month pill under
// it while it moves. On scroll the row fades/shrinks into a compact "Today 10 Jul" label.
private const val WEEK_PAGES = 209          // two years back … two years ahead
private const val THIS_WEEK_PAGE = 104

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CollapsingDayStrip(
    collapse: Float,
    selectedDate: LocalDate,
    today: LocalDate,
    dayLabel: String,
    dateLabel: String,
    onSelect: (LocalDate) -> Unit,
    onMonthPill: (String?) -> Unit,
    onWeekSettled: (monday: LocalDate) -> Unit,
) {
    val thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    fun mondayOf(page: Int) = thisMonday.plusWeeks((page - THIS_WEEK_PAGE).toLong())
    fun pageOf(date: LocalDate) = THIS_WEEK_PAGE + java.time.temporal.ChronoUnit.WEEKS.between(
        thisMonday, date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))).toInt()

    val pagerState = androidx.compose.foundation.pager.rememberPagerState(initialPage = pageOf(selectedDate)) { WEEK_PAGES }
    val selectedDateState = androidx.compose.runtime.rememberUpdatedState(selectedDate)
    // The effect below outlives recompositions; always call the latest callback (it reads the
    // selected date).
    val onWeekSettledState = androidx.compose.runtime.rememberUpdatedState(onWeekSettled)

    // Today pill / date picked elsewhere → bring that week into view.
    LaunchedEffect(selectedDate) {
        val target = pageOf(selectedDate).coerceIn(0, WEEK_PAGES - 1)
        if (target != pagerState.currentPage && !pagerState.isScrollInProgress) pagerState.animateScrollToPage(target)
    }
    LaunchedEffect(pagerState) {
        androidx.compose.runtime.snapshotFlow { pagerState.currentPage }.collect {
            if (pagerState.isScrollInProgress) onMonthPill(monthTitle(mondayOf(it)))
        }
    }
    // While the wheel moves, show the month; when it settles on another week, select it.
    LaunchedEffect(pagerState) {
        androidx.compose.runtime.snapshotFlow { pagerState.isScrollInProgress }.collect { moving ->
            if (moving) {
                onMonthPill(monthTitle(mondayOf(pagerState.currentPage)))
            } else {
                val monday = mondayOf(pagerState.settledPage)
                onMonthPill(monthTitle(monday))
                if (monday != selectedDateState.value.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))) onWeekSettledState.value(monday)
                kotlinx.coroutines.delay(900)
                onMonthPill(null)
            }
        }
    }

    val height = androidx.compose.ui.unit.lerp(76.dp, 40.dp, collapse)
    Box(modifier = Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.pager.HorizontalPager(
            state = pagerState,
            userScrollEnabled = collapse < 0.5f,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize().clipToBounds()
                .graphicsLayer { alpha = (1f - collapse * 1.6f).coerceIn(0f, 1f) },
        ) { page ->
            val monday = mondayOf(page)
            WeekRow(
                days = (0..6).map { monday.plusDays(it.toLong()) },
                selectedDate = selectedDate,
                today = today,
                onSelect = onSelect,
            )
        }
        val labelAlpha = ((collapse - 0.7f) / 0.3f).coerceIn(0f, 1f)
        if (labelAlpha > 0f) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.graphicsLayer { alpha = labelAlpha }) {
                Text(dayLabel, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.75f))
                Text(dateLabel, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.4f))
            }
        }
    }
}

// "October 2026", or "Oct – Nov 2026" when the week spans two months.
private fun monthTitle(monday: LocalDate): String {
    val sunday = monday.plusDays(6)
    return if (monday.month == sunday.month) {
        "${monday.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${monday.year}"
    } else {
        "${monday.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())} – ${sunday.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${sunday.year}"
    }
}

// One week of the strip: 7 day pills (iOS DayStripRow — 46dp-wide rounded pill, white@18 when
// selected, a today dot).
@Composable
private fun WeekRow(days: List<LocalDate>, selectedDate: LocalDate, today: LocalDate, onSelect: (LocalDate) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxSize().padding(horizontal = 15.dp, vertical = 4.dp)
    ) {
        for (day in days) {
            val selected = day == selectedDate
            val isToday = day == today
            Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .width(46.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                        .clickable { onSelect(day) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).uppercase(Locale.ENGLISH),
                            fontSize = 11.sp, fontWeight = FontWeight.SemiBold, style = TightText,
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.4f),
                        )
                        Text(
                            day.dayOfMonth.toString(),
                            fontSize = 16.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, style = TightText,
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.55f),
                        )
                        Box(
                            modifier = Modifier.size(4.dp).clip(CircleShape)
                                .background(if (isToday) Color.White.copy(alpha = if (selected) 0.8f else 0.35f) else Color.Transparent)
                        )
                    }
                }
            }
        }
    }
}

@Composable
// Ports iOS's startSessionButton + expandable session group (MyWorkoutView): one big card per
// planned session (title + Start + quick-log + an expand toggle). When expanded, the exercises
// render below inside the same accent-bordered container so the session reads as one unit.
private fun SessionDashboardCard(
    session: PlannedSessionResponse,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onStart: () -> Unit,
    onQuickLog: () -> Unit,
    comments: Map<String, List<ExerciseComment>>,
    onCommentsTap: (ExerciseData) -> Unit,
) {
    val accent = TrackstarAccent
    val units = session.exercises.orEmpty().groupedForDisplay()
    val exerciseCount = session.exercises.orEmpty().size
    val chevronAngle by androidx.compose.animation.core.animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    // Animate the container (border/tint/inset) alongside the exercises' expand/collapse so nothing
    // snaps — border and padding fade/grow in step with the list rather than toggling instantly.
    val pad by androidx.compose.animation.core.animateDpAsState(if (expanded) 8.dp else 0.dp, label = "pad")
    val borderAlpha by androidx.compose.animation.core.animateFloatAsState(if (expanded) 0.35f else 0f, label = "border")
    val bgAlpha by androidx.compose.animation.core.animateFloatAsState(if (expanded) 0.06f else 0f, label = "bg")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(accent.copy(alpha = bgAlpha))
            .border(1.dp, accent.copy(alpha = borderAlpha), RoundedCornerShape(26.dp))
            .padding(pad)
    ) {
        // The session "start" card.
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardFill).padding(16.dp)
        ) {
            session.title?.takeIf { it.isNotBlank() }?.let {
                Text(it, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(16.dp))
                        .background(Color.White).clickable(onClick = onStart),
                ) {
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Filled.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(14.dp))
                    Text("Start Session", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.Black)
                    Spacer(Modifier.weight(1f))
                }
                Box(
                    modifier = Modifier.size(50.dp).clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.12f)).clickable(onClick = onQuickLog),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.ListAlt, "Quick log", tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(20.dp))
                }
            }
            // Expand/collapse toggle — whole row tappable, no ripple flash (matches iOS).
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable(
                    interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onClick = onToggleExpand,
                )
            ) {
                Text(
                    if (exerciseCount == 1) tr("1 exercise") else trf("%s exercises", exerciseCount),
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.7f)
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    Icons.Filled.KeyboardArrowDown, null, tint = Color.White.copy(alpha = 0.5f),
                    modifier = Modifier.size(18.dp).rotate(chevronAngle)
                )
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = expanded,
            enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut(),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 10.dp)
            ) {
                units.forEach { unit ->
                    when (unit) {
                        is ExerciseDisplayUnit.Single -> ExercisePlanCard(
                            exercise = unit.exercise,
                            comments = comments[unit.exercise.id] ?: emptyList(),
                            onCommentsTap = { onCommentsTap(unit.exercise) },
                        )
                        is ExerciseDisplayUnit.Pair -> ExercisePlanPairCard(
                            a = unit.a, b = unit.b,
                            commentsA = comments[unit.a.id] ?: emptyList(),
                            commentsB = comments[unit.b.id] ?: emptyList(),
                            onCommentsTapA = { onCommentsTap(unit.a) },
                            onCommentsTapB = { onCommentsTap(unit.b) },
                        )
                    }
                }
            }
        }
    }
}

// Ports iOS's planSessionCard. Sizing rules: Plan is a half tile beside "Copy last <day>" when the
// same weekday last week had sessions (progressive overload), otherwise a full-width prompt.
@Composable
private fun PlanSessionCard(
    lastWeek: List<PlannedSessionResponse>,
    weekdayName: String,
    onPlan: () -> Unit,
    onCopyLastWeek: () -> Unit,
    onLongPress: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (lastWeek.isEmpty()) {
        // Nothing to copy: Plan takes the full width, on the gym backdrop (like Slopes and Cardio).
        Box(modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).androidx_combinedClickable(onClick = onPlan, onLongClick = onLongPress)) {
            PlanSessionBackdrop()
            Column(Modifier.fillMaxWidth().padding(16.dp).height(100.dp)) {
                Box(Modifier.size(40.dp).background(Color.Black.copy(alpha = 0.35f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Add, null, tint = TrackstarAccent, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.weight(1f).heightIn(min = 12.dp))
                Text("Plan session", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(2.dp))
                Text("Nothing planned — add a workout for this day.", fontSize = 13.sp, color = Color.White.copy(alpha = 0.65f))
            }
        }
        return
    }
    // Plan + copy: two half tiles side by side, sharing the taller height.
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        Box(modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp)).androidx_combinedClickable(onClick = onPlan, onLongClick = onLongPress)) {
            PlanSessionBackdrop(iconSize = 54.dp)
            TileContent(Icons.Filled.Add, "Plan session", "Add a workout for this day.", Modifier.fillMaxHeight().padding(14.dp), onBackdrop = true)
        }
        Box(modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp)).androidx_combinedClickable(onClick = onCopyLastWeek, onLongClick = onLongPress)) {
            val exercises = lastWeek.sumOf { it.exercises?.size ?: 0 }
            val name = lastWeek.first().title?.takeIf { it.isNotBlank() } ?: "Workout"
            val more = if (lastWeek.size > 1) " +${lastWeek.size - 1}" else ""
            CopyWeekBackdrop()
            TileContent(
                Icons.Filled.Refresh, trf("Copy last %s", weekdayName),
                "$name$more · " + (if (exercises == 1) tr("1 exercise") else trf("%s exercises", exercises)),
                Modifier.fillMaxHeight().padding(14.dp), onBackdrop = true,
            )
        }
    }
}

// Full-width prompt: icon on the left, title + subtitle beside it (mirrors iOS dashboardCard).
@Composable
private fun FullPromptCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, framed: Boolean = true) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (framed) CardFill else Color.Transparent).padding(16.dp)
    ) {
        Box(
            modifier = Modifier.size(46.dp).background(Color.White.copy(alpha = 0.08f), CircleShape),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = TrackstarAccent, modifier = Modifier.size(18.dp)) }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(subtitle, fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
        }
    }
}

// Half-width tile: icon on top, title + short subtitle below (mirrors iOS halfTile).
@Composable
private fun HalfTile(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String) {
    Column(
        modifier = Modifier.fillMaxWidth().fillMaxHeight()
            .clip(RoundedCornerShape(20.dp)).background(CardFill).padding(14.dp)
    ) {
        TileContent(icon, title, subtitle, Modifier.fillMaxHeight())
    }
}

@Composable
// `onBackdrop`: on a coloured card (Plan session, copy last week) — darker icon circle, brighter subtitle.
private fun TileContent(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, modifier: Modifier = Modifier, onBackdrop: Boolean = false) {
    Column(modifier = modifier) {
        Box(
            modifier = Modifier.size(40.dp).background(if (onBackdrop) Color.Black.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.08f), CircleShape),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = TrackstarAccent, modifier = Modifier.size(16.dp)) }
        // Icon pinned top, text pinned bottom when the card is taller (e.g. Book with slots).
        Spacer(Modifier.weight(1f).heightIn(min = 12.dp))
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(subtitle, fontSize = 12.sp, color = Color.White.copy(alpha = if (onBackdrop) 0.7f else 0.5f), maxLines = 2)
    }
}

// Ports iOS's noDataView: a centered "nothing here" state for a past day with no session and no steps.
@Composable
private fun NoDataForDay() {
    Column(
        // iOS noDataView: its own height plus 54 above and below (not a tall fixed box).
        modifier = Modifier.fillMaxWidth().padding(vertical = 54.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.Inbox, null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(34.dp))
        Spacer(Modifier.height(10.dp))
        Text("No data for this day", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.7f))
        Text("Nothing was logged on this day.", fontSize = 13.sp, color = Color.White.copy(alpha = 0.4f))
    }
}

// Ports iOS's bookCardView: the coach's card (cover photo, open slots, or a prompt). The athlete's
// sessions booked on the day shown sit in a strip along its bottom. Tapping opens the booking flow.
@Composable
private fun BookSessionDashboardCard(
    slots: List<com.vasilisneo.trackstar.data.api.SlotResponse>,
    loading: Boolean = false,
    coach: com.vasilisneo.trackstar.data.api.BookingProfile? = null,
    booked: List<com.vasilisneo.trackstar.data.api.SlotResponse> = emptyList(),
    isToday: Boolean = true,
    dayLabel: String = "",
) {
    if (booked.isEmpty()) {
        BookCardTop(slots, loading, coach, framed = true)
        return
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).loadingShimmer(loading)) {
        BookCardTop(slots, loading = false, coach = coach, framed = false)
        Box(Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
        BookedTodayStrip(booked, isToday, dayLabel)
    }
}

// The coach's part of the Book card. Unframed when the booked strip extends it (the card draws
// the background then).
@Composable
private fun BookCardTop(
    slots: List<com.vasilisneo.trackstar.data.api.SlotResponse>,
    loading: Boolean,
    coach: com.vasilisneo.trackstar.data.api.BookingProfile?,
    framed: Boolean,
) {
    // The coach's card: their cover photo, or the default backdrop when they haven't added one.
    BookCoverCard(coach?.logoUrl?.takeIf { it.isNotBlank() }, coach?.displayName.orEmpty(), bookDetails(coach),
        bookNotice(coach), loading, framed)
}

private data class BookNotice(val text: String, val closed: Boolean)

/** The line under the Book card's name: closed days that are on now or start within two weeks. */
private fun bookNotice(coach: com.vasilisneo.trackstar.data.api.BookingProfile?): BookNotice? {
    val today = LocalDate.now()
    val c = coach?.closures.orEmpty().filter { it.endDate >= today.toString() && it.startDate <= today.plusDays(14).toString() }
        .minByOrNull { it.startDate } ?: return null
    val text = trf("Closed %s", c.rangeText)
    val label = c.label.trim()
    return BookNotice(if (label.isEmpty()) text else "$text · $label", closed = true)
}

/** Under the business name: the gym, and the coach when the business has its own name —
 *  "Riverside Gym · Alex Morgan". iOS: bookDetails. */
private fun bookDetails(p: com.vasilisneo.trackstar.data.api.BookingProfile?): String? {
    if (p == null) return null
    val coach = p.coachName?.trim()?.ifEmpty { null }
    val business = p.businessName?.trim()?.ifEmpty { null }
    val parts = listOfNotNull(p.gymName?.trim()?.ifEmpty { null }, if (business != null && coach != business) coach else null)
    return parts.joinToString(" · ").ifEmpty { null }
}

// The bottom of the Book card: the day's booked sessions with how soon each starts, and "Next up"
// on the next one to start. Two or more swipe, starting at the next one that isn't over. The coach
// tab's Session booking tile uses it too, for the sessions the coach runs today, with [detail]
// saying who's booked. Ports iOS's BookedTodayStrip.
@Composable
internal fun BookedTodayStrip(
    slots: List<com.vasilisneo.trackstar.data.api.SlotResponse>,
    isToday: Boolean,
    dayLabel: String,
    // What the card is, top right (e.g. "Coaching" on the coach's Home), when nothing around says it.
    badge: Pair<String, androidx.compose.ui.graphics.vector.ImageVector>? = null,
    detail: (com.vasilisneo.trackstar.data.api.SlotResponse) -> String =
        { "${it.startTime}–${it.endTime}${it.coachName?.let { n -> " · $n" } ?: ""}" },
) {
    // Ticks each minute so "In 25 min" / "Now" / "Done" stay current.
    var nowMinutes by remember { androidx.compose.runtime.mutableIntStateOf(java.time.LocalTime.now().let { it.hour * 60 + it.minute }) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000)
            nowMinutes = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
        }
    }
    Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = if (slots.size > 1) 8.dp else 14.dp)) {
        // Where it rests: the session on now, else the next to start (Next up), else the last. iOS: startPage.
        val start = when {
            !isToday -> 0
            else -> slots.indexOfFirst { hhmm(it.startTime) <= nowMinutes && hhmm(it.endTime) > nowMinutes }.takeIf { it >= 0 }
                ?: slots.indexOfFirst { hhmm(it.startTime) > nowMinutes }.takeIf { it >= 0 }
                ?: slots.lastIndex
        }
        val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = start) { slots.size }
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        // Something still to come (or on now) to go back to; false once today's sessions are all done,
        // so there's no back button and no snapping back. iOS: hasNext.
        val hasNext = !isToday || slots.any { hhmm(it.endTime) > nowMinutes }
        // Swiped away: back to where it rests after a few seconds untouched.
        LaunchedEffect(pager.currentPage, pager.isScrollInProgress, start, hasNext) {
            if (slots.size > 1 && hasNext && pager.currentPage != start && !pager.isScrollInProgress) {
                kotlinx.coroutines.delay(8_000)
                pager.animateScrollToPage(start)
            }
        }
        // The next session to start today (none on other days, or once they've all started).
        val nextUp = if (isToday) slots.indexOfFirst { hhmm(it.startTime) > nowMinutes } else -1
        val shown = if (slots.size == 1) 0 else pager.currentPage
        // Fixed height, so the Next up pill coming and going doesn't nudge the rows.
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(20.dp)) {
            androidx.compose.material3.Text((if (isToday) tr("Today") else dayLabel).uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold,
                color = Color.White.copy(alpha = 0.4f), letterSpacing = 1.sp)
            if (nextUp >= 0 && nextUp == shown) {
                Spacer(Modifier.width(8.dp))
                androidx.compose.material3.Text(tr("Next up").uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    color = TrackstarAccent, letterSpacing = 0.8.sp,
                    modifier = Modifier.clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.15f)).padding(horizontal = 7.dp, vertical = 2.dp))
            }
            if (slots.size > 1 && hasNext && pager.currentPage != start) {
                Spacer(Modifier.width(8.dp))
                Row(Modifier.height(20.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))
                        .clickable { scope.launch { pager.animateScrollToPage(start) } }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Undo, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(12.dp))
                    androidx.compose.material3.Text(tr("Back"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.85f))
                }
            }
            Spacer(Modifier.weight(1f))
            badge?.let { (title, icon) ->
                Icon(icon, null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
                androidx.compose.material3.Text(tr(title).uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.45f), letterSpacing = 0.8.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (slots.size == 1) {
            BookedRow(slots[0], isToday, nowMinutes, detail)
        } else {
            androidx.compose.foundation.pager.HorizontalPager(state = pager, pageSpacing = 14.dp, modifier = Modifier.fillMaxWidth()) { page ->
                BookedRow(slots[page], isToday, nowMinutes, detail)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                slots.indices.forEach { i ->
                    Box(Modifier.size(6.dp).background(Color.White.copy(alpha = if (i == pager.currentPage) 0.8f else 0.25f), CircleShape))
                }
            }
        }
    }
}

@Composable
private fun BookedRow(
    slot: com.vasilisneo.trackstar.data.api.SlotResponse,
    isToday: Boolean,
    nowMinutes: Int,
    detail: (com.vasilisneo.trackstar.data.api.SlotResponse) -> String,
) {
    val start = hhmm(slot.startTime)
    val end = hhmm(slot.endTime)
    // done / live / upcoming (always upcoming on other days)
    val done = isToday && nowMinutes >= end
    val live = isToday && !done && nowMinutes >= start
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(46.dp)) {
        Box(Modifier.size(40.dp).background(if (done) Color.White.copy(alpha = 0.06f) else TrackstarAccent.copy(alpha = 0.15f), CircleShape),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.EventAvailable, null, tint = if (done) Color.White.copy(alpha = 0.4f) else TrackstarAccent, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            androidx.compose.material3.Text(slot.title?.takeIf { it.isNotBlank() } ?: tr("Coaching session"), fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = if (done) 0.55f else 1f), maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            androidx.compose.material3.Text(detail(slot),
                fontSize = 12.sp, color = Color.White.copy(alpha = if (done) 0.35f else 0.5f), maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        if (isToday) {
            val text = when {
                done -> tr("Done")
                live -> if (end - nowMinutes < 60) trf("%s min left", end - nowMinutes) else tr("Now")
                start - nowMinutes < 60 -> trf("In %s min", start - nowMinutes)
                else -> trf("In %sh", Math.round((start - nowMinutes) / 60.0))
            }
            val fg = when { live -> Color.White; done -> Color.White.copy(alpha = 0.45f); else -> Color.White.copy(alpha = 0.7f) }
            Spacer(Modifier.width(8.dp))
            Row(Modifier.height(26.dp).clip(CircleShape)
                .background(when { live -> TrackstarAccent; done -> Color.White.copy(alpha = 0.06f); else -> Color.White.copy(alpha = 0.1f) })
                .padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (done) { Icon(Icons.Filled.Check, null, tint = fg, modifier = Modifier.size(12.dp)); Spacer(Modifier.width(4.dp)) }
                if (live) { Box(Modifier.size(6.dp).background(Color.White, CircleShape)); Spacer(Modifier.width(4.dp)) }
                androidx.compose.material3.Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg)
            }
        }
    }
}

private fun hhmm(t: String): Int = t.split(":").mapNotNull { it.toIntOrNull() }.let { if (it.size == 2) it[0] * 60 + it[1] else 0 }

// Half width "Book session" (beside another widget): the cover as a small banner, the name and the
// next free slot (or the prompt) under it. iOS: bookHalfView.
@Composable
private fun BookHalfTile(
    slots: List<com.vasilisneo.trackstar.data.api.SlotResponse>,
    loading: Boolean,
    coach: com.vasilisneo.trackstar.data.api.BookingProfile? = null,
) {
    val cover = coach?.logoUrl?.takeIf { it.isNotBlank() }
    val subtitle = slots.firstOrNull()?.let { trf("Next: %s", slotDayTime(it)) } ?: tr("Reserve a slot with your coach.")
    Column(Modifier.fillMaxWidth().height(164.dp).loadingShimmer(loading).clip(RoundedCornerShape(20.dp)).background(CardFill).padding(10.dp)) {
        com.vasilisneo.trackstar.ui.screens.main.coach.BookingCoverBackdrop(cover,
            Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(12.dp)), iconSize = 28.dp)
        Spacer(Modifier.height(10.dp))
        androidx.compose.material3.Text(coach?.displayName.orEmpty().ifBlank { tr("Book session") }, fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Spacer(Modifier.height(2.dp))
        androidx.compose.material3.Text(subtitle, fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f), maxLines = 2)
    }
}

// Full width, like a business card: the coach's cover as a banner (or the default backdrop), nothing
// written over it; below, the business name, gym and coach, the Book button and, when the coach
// is closed soon, a notice.
// Unframed when the booked strip extends the card (the card draws the background then). iOS: bookCoverCard.
@Composable
private fun BookCoverCard(
    cover: String?,
    name: String,
    details: String?,
    notice: BookNotice?,
    loading: Boolean,
    framed: Boolean = true,
) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (framed) CardFill else Color.Transparent)
        .loadingShimmer(loading).padding(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        com.vasilisneo.trackstar.ui.screens.main.coach.BookingCoverBackdrop(cover,
            Modifier.fillMaxWidth().height(com.vasilisneo.trackstar.ui.screens.main.coach.BookingBannerHeight).clip(RoundedCornerShape(14.dp)),
            iconSize = 44.dp)
        Column(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    androidx.compose.material3.Text(name.ifBlank { tr("Book session") }, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        color = Color.White, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    if (details != null) androidx.compose.material3.Text(details, fontSize = 12.sp, color = Color.White.copy(alpha = 0.55f),
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.18f))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape).padding(horizontal = 18.dp).height(36.dp),
                    contentAlignment = Alignment.Center) {
                    Text("Book", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            }
            if (notice != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.06f))
                .padding(horizontal = 12.dp).height(34.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (notice.closed) Icons.Default.EventBusy else Icons.Default.CalendarMonth, null, Modifier.size(14.dp),
                    tint = if (notice.closed) Color(0xFFFF9F0A) else Color.White.copy(alpha = 0.6f))
                Spacer(Modifier.width(8.dp))
                // Scrolls like a ticker when it doesn't fit (iOS: MarqueeText).
                androidx.compose.material3.Text(notice.text, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.75f),
                    maxLines = 1, modifier = Modifier.weight(1f).basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1200,
                        repeatDelayMillis = 1200, spacing = androidx.compose.foundation.MarqueeSpacing(40.dp), velocity = 30.dp))
            }
        }
    }
}

// The day's activities card while rearranging on a day without any, so it can still be moved.
@Composable
private fun ActivitiesPlaceholder() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        modifier = Modifier.fillMaxWidth().height(72.dp)
            .border(1.5.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(20.dp)),
    ) {
        Icon(Icons.Filled.ViewCarousel, null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(18.dp))
        Text("The day's activities show here", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.55f))
    }
}

/** Before Rearrange existed: the pinned widgets on top, then the usual order. */
private fun migratedHomeLayout(prefs: android.content.SharedPreferences): String {
    val order = buildList {
        if (prefs.getBoolean("dashPinWorkout", false)) add(listOf(HomeWidget.Workout))
        if (prefs.getBoolean("dashPinSteps", false)) addAll(listOf(listOf(HomeWidget.Steps, HomeWidget.Activity), listOf(HomeWidget.Slopes),
            listOf(HomeWidget.Hiking), listOf(HomeWidget.Cardio), listOf(HomeWidget.Activities)))
        if (prefs.getBoolean("dashPinBook", false)) add(listOf(HomeWidget.Book))
        if (prefs.getBoolean("dashPinDiet", false)) add(listOf(HomeWidget.Diet))
    }
    return if (order.isEmpty()) "" else HomeLayout.normalized(order + HomeLayout.defaultRows).raw
}

/** half: shown as a square tile, two to a row (the coach tab's Templates and Check-ins). */
internal data class AddableWidget(val id: String, val half: Boolean = false, val onAdd: () -> Unit)

// Add widget sheet — mirrors iOS's widgetGallerySheet: full height, X on the left, a large title
// that scrolls up and hands over to a centered inline title, and the real Home cards — tap a card
// to add it (no + badge).
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun WidgetGallerySheet(
    hidden: List<AddableWidget>,
    onDismiss: () -> Unit,
    card: @Composable (String) -> Unit,
) {
    // Locked like the exercise picker: no swipe/scrim dismiss, only our X (which slides it down first).
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var allowHide by androidx.compose.runtime.remember { mutableStateOf(false) }
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != androidx.compose.material3.SheetValue.Hidden || allowHide },
    )
    fun close() {
        allowHide = true
        scope.launch { sheetState.hide(); onDismiss() }
    }
    val navBarBottom = androidx.compose.foundation.layout.WindowInsets.navigationBars
        .asPaddingValues().calculateBottomPadding()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val collapse by androidx.compose.runtime.remember {
        androidx.compose.runtime.derivedStateOf {
            val info = listState.layoutInfo.visibleItemsInfo
            val title = info.firstOrNull { it.index == 0 } ?: return@derivedStateOf if (info.isEmpty()) 0f else 1f
            val h = title.size.toFloat()
            if (h <= 0f) 0f else ((-title.offset).toFloat() / h).coerceIn(0f, 1f)
        }
    }
    com.vasilisneo.trackstar.ui.components.TrackstarBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        dragHandle = null,
        contentWindowInsets = { androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0) },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.93f)
                .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .trackstarBackground()
        ) {
            // Nav bar: X, centered inline title (fades in as the large title scrolls away), 44dp balance.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp)
            ) {
                GlassCircleIconButton(onClick = { close() }, contentDescription = "Close", icon = Icons.Filled.Close)
                Text(
                    "Add widget", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f).alpha(collapse)
                )
                Spacer(Modifier.size(44.dp))
            }
            androidx.compose.foundation.lazy.LazyColumn(
                state = listState,
                // Clear the system navigation bar (3-button or gesture) as well as the usual 40.
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp + navBarBottom),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                item {
                    Text("Add widget", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp).alpha(1f - collapse))
                }
                // Half tiles two to a row; the rest one per row.
                val rows = buildList<List<AddableWidget>> {
                    var pending: AddableWidget? = null
                    hidden.forEach { w ->
                        if (!w.half) add(listOf(w))
                        else if (pending == null) pending = w
                        else { add(listOf(pending!!, w)); pending = null }
                    }
                    pending?.let { add(listOf(it)) }
                }
                items(rows, key = { r -> r.joinToString("+") { it.id } }) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { w ->
                            // A tap layer on top: cards with their own tap handling (Activity, Slopes,
                            // Hiking) would otherwise swallow the tap and never be added.
                            Box(modifier = Modifier.weight(1f)) {
                                card(w.id)
                                Box(Modifier.matchParentSize().androidx_combinedClickable(onClick = { w.onAdd() }, onLongClick = {}))
                            }
                        }
                        // A half tile on its own keeps its half width.
                        if (row.size == 1 && row[0].half) Spacer(Modifier.weight(1f))
                    }
                }
                if (hidden.isEmpty()) item {
                    Text("All widgets added. Long-press a widget on Home to remove it.",
                        fontSize = 14.sp, color = Color.White.copy(alpha = 0.5f))
                }
            }
        }
    }
}

// Add widget pill — card-coloured, after the last card on Home (mirrors iOS addWidgetButton).
@Composable
internal fun AddWidgetButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.clip(CircleShape).background(CardFill).clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Text("Add widget", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.androidx_combinedClickable(onClick: () -> Unit, onLongClick: () -> Unit): Modifier =
    this.composed {
        combinedClickable(
            interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
            indication = null,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    }

// "Sat 24 · 18:00" — compact line for the Book card's slot column (matches iOS).
private fun slotDayTime(slot: com.vasilisneo.trackstar.data.api.SlotResponse): String {
    val day = runCatching {
        LocalDate.parse(slot.date).format(java.time.format.DateTimeFormatter.ofPattern("EEE d", Locale.ENGLISH))
    }.getOrDefault(slot.date)
    return "$day · ${slot.startTime}"
}

private val MissedOrange = Color(0xFFFF9500)

// Ports iOS's missedSessionCard (MyWorkoutView+Cards.swift): an orange-outlined card for a
// planned session whose day has passed unlogged. Tapping it opens MissedSessionSheet.
@Composable
private fun MissedSessionCard(session: PlannedSessionResponse, onClick: () -> Unit) {
    val exercises = session.exercises.orEmpty()
    val setCount = exercises.sumOf { it.sets.orEmpty().size }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(CardFill)
            .border(1.dp, MissedOrange.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = MissedOrange, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.padding(start = 14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                Text("Missed Session", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(
                    session.title?.takeIf { it.isNotBlank() } ?: "Workout",
                    fontSize = 14.sp,
                    color = Color.White.copy(alpha = 0.6f)
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.size(18.dp))
        }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.FitnessCenter, contentDescription = null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(13.dp))
            Spacer(modifier = Modifier.padding(start = 6.dp))
            Text("${exercises.size} exercises", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.ListAlt, contentDescription = null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(13.dp))
            Spacer(modifier = Modifier.padding(start = 6.dp))
            Text("$setCount sets", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.5f))
        }

        Text(
            "Tap to view or start it now",
            fontSize = 12.sp,
            color = MissedOrange.copy(alpha = 0.8f)
        )
    }
}

private data class SetGroup(
    val count: Int,
    val reps: Int?,
    val repsMax: Int?,
    val duration: String?,
    val distance: String?,
    val weight: String?,
    val bandLevel: String?,
    val restSeconds: Int,
) {
    val repsRangeDisplay: String
        get() = when {
            reps != null -> {
                val max = repsMax
                if (max != null && max != reps) "${minOf(reps, max)}-${maxOf(reps, max)}" else "$reps"
            }
            duration != null -> duration
            distance != null -> distance
            else -> ""
        }
    val typeLabel: String
        get() = when {
            reps != null -> "Reps"
            duration != null -> "Duration"
            distance != null -> "Distance"
            else -> ""
        }
}

// Groups consecutive identical sets so "3 × 10 @ 50 kg" shows as one row — mirrors
// ExerciseView.groupedSets on iOS.
private fun ExerciseData.groupedSets(): List<SetGroup> {
    val groups = mutableListOf<SetGroup>()
    sets.orEmpty().forEach { set ->
        val freq = set.frequencyValue
        val res = set.resistanceValue
        val last = groups.lastOrNull()
        if (last != null &&
            last.reps == freq?.reps && last.duration == freq?.duration && last.distance == freq?.distance &&
            last.repsMax == set.repsMax && last.weight == res?.weight && last.bandLevel == res?.bandLevel &&
            last.restSeconds == (set.restSeconds ?: 0)
        ) {
            groups[groups.size - 1] = last.copy(count = last.count + 1)
        } else {
            groups.add(
                SetGroup(
                    count = 1, reps = freq?.reps, repsMax = set.repsMax, duration = freq?.duration, distance = freq?.distance,
                    weight = res?.weight, bandLevel = res?.bandLevel, restSeconds = set.restSeconds ?: 0,
                )
            )
        }
    }
    return groups
}

private fun formatRest(totalSeconds: Int): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return when {
        m == 0 -> "${s}s"
        s == 0 -> "${m}m"
        else -> "${m}m ${s}s"
    }
}

// Mirrors ExerciseView.swift: exercise name header + one row of labeled stat columns
// (Sets / Reps / Weight / Rest) per group of identically-configured sets.
@Composable
private fun ExercisePlanCard(
    exercise: ExerciseData,
    comments: List<ExerciseComment> = emptyList(),
    onCommentsTap: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(CardFill)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(exercise.name ?: "Exercise", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)

        val groups = exercise.groupedSets()
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            groups.forEachIndexed { index, group ->
                if (index > 0) {
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.1f)))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
                    StatColumn(label = "Sets", value = "${group.count}")
                    StatColumn(label = group.typeLabel, value = group.repsRangeDisplay)
                    if (!group.weight.isNullOrBlank()) {
                        StatColumn(label = "Weight", value = "${group.weight}${(exercise.resistanceUnit?.weight ?: "KG").uppercase(Locale.ENGLISH)}")
                    } else if (!group.bandLevel.isNullOrBlank()) {
                        StatColumn(label = "Band", value = group.bandLevel)
                    }
                    if (group.restSeconds > 0) {
                        StatColumn(label = "Rest", value = formatRest(group.restSeconds))
                    }
                }
            }
        }
        ExerciseNoteButton(comments = comments, onTap = onCommentsTap)
    }
}

// Exercise-card fill — the translucent white the weekly-plan cards use, so the workout view's
// cards read identically to the planner's (Android-only tweak; iOS to follow). Lets the theme
// gradient tint the cards instead of a flat slate.
private val CardFill = Color.White.copy(alpha = 0.06f)

// Superset pair — ports iOS's CompoundExerciseView: link + "Superset" header, each exercise as a
// name + per-set label row, an arrow-down divider between them, then Rounds / Rest stat columns.
// Read-only (no drag/delete) — the editable twin is SessionSupersetRow in the plan package.
@Composable
private fun ExercisePlanPairCard(
    a: ExerciseData,
    b: ExerciseData,
    commentsA: List<ExerciseComment> = emptyList(),
    commentsB: List<ExerciseComment> = emptyList(),
    onCommentsTapA: () -> Unit = {},
    onCommentsTapB: () -> Unit = {},
) {
    val rounds = a.sets.orEmpty().size
    val restSeconds = a.sets.orEmpty().firstOrNull()?.restSeconds ?: 0
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(CardFill)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Link, contentDescription = null, tint = Color(0xFF64D2FF), modifier = Modifier.size(11.dp))
            Spacer(modifier = Modifier.padding(start = 6.dp))
            Text("Superset", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF64D2FF))
        }
        SupersetPreviewRow(a, commentsA, onCommentsTapA)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.weight(1f).height(1.dp).background(Color.White.copy(alpha = 0.1f)))
            Icon(Icons.Filled.ArrowDownward, contentDescription = null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(10.dp))
            Box(modifier = Modifier.weight(1f).height(1.dp).background(Color.White.copy(alpha = 0.1f)))
        }
        SupersetPreviewRow(b, commentsB, onCommentsTapB)
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.1f)))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
            StatColumn(label = "Rounds", value = "$rounds")
            if (restSeconds > 0) StatColumn(label = "Rest", value = formatRest(restSeconds))
        }
    }
}

@Composable
private fun SupersetPreviewRow(exercise: ExerciseData, comments: List<ExerciseComment> = emptyList(), onCommentsTap: () -> Unit = {}) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(exercise.name ?: "Exercise", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Spacer(modifier = Modifier.weight(1f))
        val group = exercise.groupedSets().firstOrNull()
        if (group != null) {
            val label = buildString {
                append(group.repsRangeDisplay)
                if (group.typeLabel.isNotBlank()) append(" ${group.typeLabel.lowercase()}")
                if (!group.weight.isNullOrBlank()) append(" @ ${group.weight} kg")
                else if (!group.bandLevel.isNullOrBlank()) append(" · ${group.bandLevel}")
            }
            Text(label, fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
        }
    }
    ExerciseNoteButton(comments = comments, onTap = onCommentsTap, showDivider = false, compact = true)
  }
}

@Composable
private fun StatColumn(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Text(label, fontSize = 11.sp, color = Color.White.copy(alpha = 0.5f))
    }
}

// Debug demo (activityDemo=todayStrip): the day's sessions strip on the coach's Home and the
// athlete's Book card, with sessions around now (one done, one on, two to come) and an all-done day.
@Composable
internal fun TodayStripDemo() {
    val now = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
    fun t(o: Int) = (now + o).coerceIn(0, 23 * 60 + 59).let { "%02d:%02d".format(it / 60, it % 60) }
    fun slot(id: String, a: Int, b: Int, title: String, booked: Int, cap: Int = 8) = com.vasilisneo.trackstar.data.api.SlotResponse(
        id = id, coachId = "c", coachName = "Maria Ioannou", date = "", startTime = t(a), endTime = t(b), capacity = cap,
        remaining = cap - booked, full = booked >= cap, bookedByMe = true, title = title, notes = null, attendees = null)
    val day = listOf(slot("a", -150, -90, "Mobility", 6), slot("b", -20, 40, "Strength", 8), slot("c", 90, 150, "HIIT", 3),
        slot("d", 200, 260, "Open gym", 0, 12))
    val done = listOf(slot("e", -300, -240, "Mobility", 6), slot("f", -200, -140, "Strength", 5))
    val coach: (com.vasilisneo.trackstar.data.api.SlotResponse) -> String = { s ->
        val booked = s.capacity - s.remaining
        "${s.startTime}–${s.endTime} · " + (if (booked == 0) tr("No bookings yet") else trf("%s booked", "$booked/${s.capacity}"))
    }
    val badge = "Coaching" to Icons.Filled.FitnessCenter
    Column(Modifier.fillMaxSize().background(Color(0xFF0D0D17)).statusBarsPadding().padding(16.dp).padding(top = 40.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf(Triple(day, badge, coach), Triple(listOf(day[2]), null, null), Triple(done, badge, coach)).forEach { (slots, b, d) ->
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.06f))) {
                if (d != null) BookedTodayStrip(slots, isToday = true, dayLabel = "", badge = b, detail = d)
                else BookedTodayStrip(slots, isToday = true, dayLabel = "", badge = b)
            }
        }
    }
}

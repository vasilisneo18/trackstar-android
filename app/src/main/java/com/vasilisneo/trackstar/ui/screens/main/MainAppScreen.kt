package com.vasilisneo.trackstar.ui.screens.main

// Replica of the bottom tab bar built in MainAppCoordinator.buildTabs() on iOS: Workout,
// Stats, MyTeam, Diet. The MyTeam tab is gated purely on the Gold plan (FeatureGate.canCoach),
// matching iOS — which gates the tab on the plan alone, NOT the local role ("Keychain role is
// NOT used for UI visibility"). Everyone else gets the athlete "My Coach" screen in Profile.
//
// iOS's tab bar is a floating rounded pill inset from the screen edges with a blurred
// (.ultraThinMaterial) background and a pill-shaped highlight behind the selected item —
// visually distinct enough from Android's default edge-to-edge NavigationBar that it's
// hand-rolled here instead, per the "match iOS visuals" side of the project's design
// principle (the tap/selection mechanics underneath are still plain Compose clickables,
// nothing iOS-gesture-specific). True backdrop blur isn't used anywhere else in this app
// either (see AuthComponents' "glass" buttons), so a solid translucent dark fill
// approximates .ultraThinMaterial the same way those do.

import androidx.compose.animation.AnimatedVisibility
import com.vasilisneo.trackstar.data.workout.ActiveWorkout
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Brush
import dev.chrisbanes.haze.hazeChild
import dev.chrisbanes.haze.haze
import com.vasilisneo.trackstar.ui.theme.TrackstarBackground
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.annotation.DrawableRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Icon
import com.vasilisneo.trackstar.ui.i18n.Text
import androidx.compose.runtime.Composable
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.vasilisneo.trackstar.R
import com.vasilisneo.trackstar.ui.screens.main.workout.ActiveSessionScreen
import com.vasilisneo.trackstar.ui.screens.main.workout.ActiveSessionViewModel
import com.vasilisneo.trackstar.ui.screens.main.workout.QuickLogSheet
import com.vasilisneo.trackstar.ui.screens.main.workout.QuickLogViewModel
import com.vasilisneo.trackstar.ui.screens.main.workout.plannedDate
import com.vasilisneo.trackstar.ui.screens.main.workout.WorkoutScreen

// Workout uses a custom vector drawable (ic_workout_figure) recreating iOS's overhead-press
// figure; the other three use Material icons. Exactly one of icon / iconRes is set per tab.
private data class MainTab(
    val route: String,
    val label: String,
    val icon: ImageVector? = null,
    @DrawableRes val iconRes: Int? = null,
    // Per-icon optical size: the workout figure and the 3-person Groups glyph render smaller within
    // their box than the solid Stats/Diet glyphs, so they get bumped to look the same weight.
    val iconSize: androidx.compose.ui.unit.Dp = 23.dp,
)

private val MainTabs = listOf(
    // Slimmer glyphs, closer to iOS's tab bar (house.fill / chart.bar.fill / person.3).
    MainTab("workout", "Home", icon = Icons.Filled.Home, iconSize = 26.dp),
    MainTab("community", "Community", icon = Icons.Filled.Public, iconSize = 25.dp),
    MainTab("stats", "Stats", icon = Icons.Filled.BarChart, iconSize = 25.dp),
    MainTab("myteam", "MyTeam", icon = Icons.Outlined.Groups, iconSize = 28.dp),
)

// Lighter, translucent "liquid glass" capsule (was a near-black #17171F that vanished on the dark
// background) with a faint white rim for the glass edge.
private val TabBarSurface = Color(0xFF3A3D52).copy(alpha = 0.92f)
private val TabBarRim = Color.White.copy(alpha = 0.12f)

@Composable
fun MainAppScreen(
    onProfileClick: () -> Unit = {},
    onScheduleWorkout: () -> Unit = {},
    onOpenBookSession: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenProgress: () -> Unit = {},
    onOpenAthlete: (String) -> Unit = {},
    onOpenAddAthlete: () -> Unit = {},
    onOpenTemplates: () -> Unit = {},
    onOpenAvailability: () -> Unit = {},
    // Coach: open the schedule on a given day (yyyy-MM-dd).
    onOpenAvailabilityOn: (String) -> Unit = {},
    onOpenAllAthletes: () -> Unit = {},
    onOpenBookingSettings: () -> Unit = {},
    onOpenCheckIns: () -> Unit = {},
    onOpenAiDietPlanner: () -> Unit = {},
    onOpenSubscription: () -> Unit = {},
    onOpenDiet: () -> Unit = {},
) {
    val tabNavController = rememberNavController()
    val tabContext = androidx.compose.ui.platform.LocalContext.current
    val tabBarHaze = remember { dev.chrisbanes.haze.HazeState() }

    // MyTeam tab is shown whenever the plan is Gold, matching iOS (MainAppCoordinator.buildTabs
    // adds the athletes tab only when FeatureGate.canCoach, which is plan-only). Collecting
    // currentPlan makes the tab appear/disappear reactively the moment the plan changes.
    val plan by com.vasilisneo.trackstar.data.billing.BillingManager.currentPlan.collectAsState()
    val isCoach = com.vasilisneo.trackstar.data.billing.FeatureGate.canCoach(plan)
    // Community only while its remote switch is on (refreshed on open and on every return).
    val communityOn by com.vasilisneo.trackstar.data.community.CommunitySwitch.enabled.collectAsState()
    val switchScope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        val job = switchScope.launch { com.vasilisneo.trackstar.data.community.CommunitySwitch.refresh() }
        onPauseOrDispose { job.cancel() }
    }
    // Switched off while on the Community tab: back to Home.
    androidx.compose.runtime.LaunchedEffect(communityOn) {
        if (!communityOn && tabNavController.currentDestination?.route == "community") {
            tabNavController.navigate("workout") {
                popUpTo(tabNavController.graph.startDestinationId)
                launchSingleTop = true
            }
        }
    }
    val visibleTabs = remember(isCoach, communityOn) {
        MainTabs.filter { (it.route != "myteam" || isCoach) && (it.route != "community" || communityOn) }
    }

    // Session-booking visibility is coach-driven (server setting). A coach's own bookingEnabled gates
    // their Availability entry; an athlete's coachBookingEnabled (their linked coach's flag) gates the
    // Book entry. Fetched here and refreshed on resume so a coach's Settings change reflects on return.
    val profileRepo = remember { com.vasilisneo.trackstar.data.auth.ProfileRepository() }
    val bookingScope = androidx.compose.runtime.rememberCoroutineScope()
    // rememberSaveable so the values survive MainAppScreen leaving composition (e.g. navigating to
    // Profile and back). Plain remember would reset these to false on return, hiding the Schedule
    // button for a frame until the async refetch completes — a visible flicker.
    var myBookingEnabled by rememberSaveable { mutableStateOf(false) }      // coach: do I offer booking?
    // Persisted per user so the Book card is on Home from the first frame next launch (it then
    // shimmers until the bookings refresh).
    var coachBookingEnabled by com.vasilisneo.trackstar.ui.util.rememberBooleanPref(
        "homeCoachBooking.${com.vasilisneo.trackstar.data.auth.AuthTokenHolder.userId ?: "anon"}", false
    )   // athlete: does my coach offer it?
    var bookingResumeTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        bookingResumeTick++
        // Pick up a plan grant/change (e.g. a coach comped an upgrade) without needing an app relaunch.
        com.vasilisneo.trackstar.data.billing.BillingManager.refreshEntitlements()
        onPauseOrDispose { }
    }
    androidx.compose.runtime.LaunchedEffect(bookingResumeTick) {
        (profileRepo.getProfile() as? com.vasilisneo.trackstar.data.auth.ApiResult.Success)?.let {
            myBookingEnabled = it.data.bookingEnabled != false
            coachBookingEnabled = it.data.coachBookingEnabled == true
        }
    }
    val showAvailabilityEntry = isCoach && myBookingEnabled
    // Anyone whose linked coach offers booking can book — coaches included (a coach can have a coach
    // too). Matches iOS, which gates the Book card only on coachBookingEnabled.
    val showBookEntry = coachBookingEnabled

    // The active session lives in ActiveWorkout (app-wide), so it survives being minimized and
    // this screen leaving composition when a route opens on top. The full-screen surfaces render
    // above the floating tab bar, like iOS's fullScreenCover.
    var activeSession by ActiveWorkout::session
    var showActiveFull by ActiveWorkout::showFull
    var quickLog by remember { mutableStateOf<QuickLogViewModel?>(null) }
    // Bumped whenever a session is saved, so the Workout tab re-fetches its completed sessions.
    var workoutRefreshKey by remember { mutableIntStateOf(0) }

    // A workout the app was closed in the middle of comes back, in the mini-bar.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (activeSession == null) ActiveSessionViewModel.savedDraft()?.let { draft ->
            activeSession = ActiveSessionViewModel(java.time.LocalDate.parse(draft.date), draft.sessionId, draft = draft)
                .apply { onPlanChanged = { workoutRefreshKey++ } }
        }
    }

    fun startSession(date: java.time.LocalDate, sessionId: String) {
        if (activeSession != null) { showActiveFull = true; return }
        activeSession = ActiveSessionViewModel(date, sessionId).apply { onPlanChanged = { workoutRefreshKey++ } }
        showActiveFull = true
    }

    // A tapped community push or link: show the Community tab, which opens what it points at.
    val communityRoute by com.vasilisneo.trackstar.data.community.CommunityStore.pendingRoute.collectAsState()
    androidx.compose.runtime.LaunchedEffect(communityRoute) {
        if (communityRoute != null && communityOn && tabNavController.currentDestination?.route != "community") {
            tabNavController.navigate("community") {
                popUpTo(tabNavController.graph.startDestinationId) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    // A tapped test push: Home for a test set for me, the coach tab for an athlete's result.
    val pendingMyTest by com.vasilisneo.trackstar.data.tests.TestStore.pendingMyTest.collectAsState()
    val pendingCoachTest by com.vasilisneo.trackstar.data.tests.TestStore.pendingCoachTest.collectAsState()
    // A tapped chat push: Home for my coach's message, the coach tab for an athlete's.
    val pendingCoachChat by com.vasilisneo.trackstar.data.chat.ChatStore.pendingCoachChat.collectAsState()
    val pendingAthleteChat by com.vasilisneo.trackstar.data.chat.ChatStore.pendingAthleteChat.collectAsState()
    androidx.compose.runtime.LaunchedEffect(pendingMyTest, pendingCoachTest, pendingCoachChat, pendingAthleteChat) {
        val route = when {
            (pendingCoachTest != null || pendingCoachChat != null) && isCoach -> "myteam"
            pendingMyTest != null || pendingAthleteChat != null -> "workout"
            else -> null
        } ?: return@LaunchedEffect
        if (tabNavController.currentDestination?.route != route) {
            tabNavController.navigate(route) {
                popUpTo(tabNavController.graph.startDestinationId) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = tabNavController,
            startDestination = "workout",
            // Source for the tab bar's frosted-glass blur.
            modifier = Modifier.fillMaxSize().haze(tabBarHaze)
        ) {
            composable("workout") {
                WorkoutScreen(
                    onProfileClick = onProfileClick,
                    onScheduleWorkout = onScheduleWorkout,
                    onBookSession = onOpenBookSession,
                    onOpenCoachSchedule = onOpenAvailabilityOn,
                    showBookSession = showBookEntry,
                    onStartSession = { date, sessionId -> startSession(date, sessionId) },
                    onQuickLog = { date, sessionId -> quickLog = QuickLogViewModel(date, sessionId).apply { onPlanChanged = { workoutRefreshKey++ } } },
                    onContinueWorkout = { done, live ->
                        val planId = done.sessionData?.planSessionId.orEmpty()
                        if (live) {
                            if (activeSession == null) {
                                activeSession = ActiveSessionViewModel(done.plannedDate, planId, continuing = done)
                                    .apply { onPlanChanged = { workoutRefreshKey++ } }
                                showActiveFull = true
                            }
                        } else {
                            quickLog = QuickLogViewModel(done.plannedDate, planId, continuing = done).apply { onPlanChanged = { workoutRefreshKey++ } }
                        }
                    },
                    activeSession = activeSession,
                    onResumeSession = { showActiveFull = true },
                    onStaleSessionSaved = { ActiveWorkout.end(); workoutRefreshKey++ },
                    onDiscardSession = { ActiveWorkout.end() },
                    refreshKey = workoutRefreshKey,
                    onUpgrade = onOpenSubscription,
                    onOpenDiet = onOpenDiet,
                )
            }
            composable("community") {
                // Between Workout and Stats, like iOS. Pushes its own community / post pages.
                val initials = remember {
                    val store = com.vasilisneo.trackstar.data.auth.TokenStore(tabContext)
                    com.vasilisneo.trackstar.ui.components.initialsFrom(
                        listOfNotNull(store.firstName?.ifBlank { null }, store.lastName?.ifBlank { null }).joinToString(" ").ifBlank { null })
                }
                com.vasilisneo.trackstar.ui.screens.main.community.CommunityTab(userInitials = initials, onProfileClick = onProfileClick)
            }
            composable("stats") {
                com.vasilisneo.trackstar.ui.screens.main.stats.StatsScreen(
                    onProfileClick = onProfileClick,
                    onHistoryClick = onOpenHistory,
                    onOpenProgress = onOpenProgress,
                    onUpgrade = onOpenSubscription,
                )
            }
            composable("myteam") {
                // Only reachable when the MyTeam tab is shown, i.e. for a Gold coach (see
                // visibleTabs above) — so this renders the roster directly. Athletes have no
                // MyTeam tab; their "My Coach" view lives in Profile.
                com.vasilisneo.trackstar.ui.screens.main.coach.AthletesScreen(
                    onProfileClick = onProfileClick,
                    onAthleteClick = { athlete -> athlete.id?.let(onOpenAthlete) },
                    onAddAthlete = onOpenAddAthlete,
                    onShowTemplates = onOpenTemplates,
                    onShowAvailability = onOpenAvailability,
                    onSeeAll = onOpenAllAthletes,
                    onOpenCheckIns = onOpenCheckIns,
                )
            }
            // Diet is no longer a tab — it opens full-screen from the Home dashboard's Diet card
            // (see the "diet" route in MainActivity).
        }

        // A minimised workout shows as the live card at the top of Home (no bottom mini-bar, like iOS).
        if (!com.vasilisneo.trackstar.ui.screens.main.community.CommunityChrome.hideTabBar.value) {
            FloatingTabBar(
                tabNavController = tabNavController,
                tabs = visibleTabs,
                hazeState = tabBarHaze,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        // Full-screen active session — slides up over everything (including the tab bar).
        AnimatedVisibility(
            visible = showActiveFull && activeSession != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
        ) {
            activeSession?.let { session ->
                ActiveSessionScreen(
                    viewModel = session,
                    onMinimize = { showActiveFull = false },
                    onDiscard = { ActiveWorkout.end() },
                    onFinish = {
                        ActiveWorkout.end()
                        workoutRefreshKey++
                    },
                )
            }
        }

        // Quick-log as a locked bottom sheet — it owns its own slide-up/scrim animation.
        quickLog?.let { vm ->
            QuickLogSheet(
                viewModel = vm,
                onClose = { quickLog = null },
                onFinished = {
                    quickLog = null
                    workoutRefreshKey++
                },
            )
        }
    }
}

@Composable
private fun FloatingTabBar(
    tabNavController: NavHostController,
    tabs: List<MainTab>,
    hazeState: dev.chrisbanes.haze.HazeState,
    modifier: Modifier = Modifier,
) {
    val backStackEntry by tabNavController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination

    // Per-tab width: a comfortable 96dp when it fits, but shrink to fit the screen so 4 tabs never
    // overflow and clip the edge pills (the "Diet looks shorter" bug on narrower/denser phones).
    val screenWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    val sideMargin = 12.dp                    // breathing room each side of the capsule
    val capsuleOverhead = 8.dp + 1.dp         // inner padding (4+4) + border (0.5+0.5)
    val spacing = 4.dp * (tabs.size - 1)      // gaps between tabs
    val available = screenWidth - sideMargin * 2 - capsuleOverhead - spacing
    val tabWidth = minOf(92.dp, available / tabs.size)

    // The pill hugs its tabs and centers, so it narrows with fewer tabs (3 for athletes, 4 for a
    // Gold coach), matching iOS's content-sized floating tab bar rather than stretching edge to
    // edge. The full-width Box just provides the centering + bottom inset.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(vertical = 5.dp), // gap above the system nav bar / screen edge
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                // background(color, shape) draws an antialiased rounded fill; using clip() here
                // instead would give hard, jagged corners because hardware clipPath isn't
                // antialiased on Android.
                // Frosted glass like iOS's tab bar: the screen behind is blurred and lightened, so
                // the bar picks up the page's colour instead of sitting on it as a dark slab.
                .clip(RoundedCornerShape(percent = 50))
                .hazeChild(
                    state = hazeState,
                    style = dev.chrisbanes.haze.HazeStyle(
                        backgroundColor = Color.Transparent,
                        tint = dev.chrisbanes.haze.HazeTint(Color.White.copy(alpha = 0.10f)),
                        blurRadius = 24.dp,
                        // No-blur devices (API < 31 / emulators): a light frosted fill.
                        fallbackTint = dev.chrisbanes.haze.HazeTint(TabBarSurface),
                    ),
                )
                .border(0.5.dp, TabBarRim, RoundedCornerShape(percent = 50))
                .padding(4.dp) // inner inset between the capsule's edge and the tab row
        ) {
            tabs.forEach { tab ->
                val selected = currentRoute?.hierarchy?.any { it.route == tab.route } == true
                TabBarItem(
                    tab = tab,
                    selected = selected,
                    width = tabWidth,
                    onClick = {
                        tabNavController.navigate(tab.route) {
                            popUpTo(tabNavController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun TabBarItem(
    tab: MainTab,
    selected: Boolean,
    width: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Unselected stays bright (like iOS) — only slightly dimmer than the selected tab.
    val contentColor = if (selected) Color.White else Color.White.copy(alpha = 0.82f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(0.dp),
        modifier = modifier
            // Every tab is the same fixed width, so the bar sizes to (tab count × width) and all
            // slots (and the selected stadium filling one) match — narrower for 3 tabs, wider for
            // 4, always centered (see FloatingTabBar). background(color, shape) draws the
            // antialiased fill; clip() is applied only afterward to bound the tap ripple (hardware
            // clip is not antialiased, so it must NOT be what shapes the visible fill).
            .width(width)
            .background(
                if (selected) Color.White.copy(alpha = 0.15f) else Color.Transparent,
                RoundedCornerShape(percent = 50)
            )
            .clip(RoundedCornerShape(percent = 50))
            .clickable(onClick = onClick)
            .padding(top = 5.dp, bottom = 5.dp)
    ) {
        // Fixed-height icon slot so every tab is the same height even though the optically-small
        // Workout/MyTeam glyphs render at a larger size than the solid Stats/Diet ones.
        Box(modifier = Modifier.height(26.dp), contentAlignment = Alignment.Center) {
            if (tab.iconRes != null) {
                Icon(
                    painter = painterResource(tab.iconRes),
                    contentDescription = tab.label,
                    tint = contentColor,
                    modifier = Modifier.size(tab.iconSize)
                )
            } else {
                Icon(tab.icon!!, contentDescription = tab.label, tint = contentColor, modifier = Modifier.size(tab.iconSize))
            }
        }
        // Trimmed line box (no font padding) so the label sits right under the icon, like iOS.
        Text(
            tab.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = contentColor,
            style = androidx.compose.ui.text.TextStyle(
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                    alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                    trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
                ),
            ),
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

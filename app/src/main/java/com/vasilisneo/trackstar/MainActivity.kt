package com.vasilisneo.trackstar

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.vasilisneo.trackstar.ui.screens.landing.LandingScreen
import com.vasilisneo.trackstar.ui.screens.login.ForgotPasswordScreen
import com.vasilisneo.trackstar.ui.screens.login.LoginScreen
import com.vasilisneo.trackstar.ui.screens.register.BodyMetricsScreen
import com.vasilisneo.trackstar.ui.screens.register.CreatePasswordScreen
import com.vasilisneo.trackstar.ui.screens.register.EmailEntryScreen
import com.vasilisneo.trackstar.ui.screens.register.FitnessProfileScreen
import com.vasilisneo.trackstar.ui.screens.register.GoalsScreen
import com.vasilisneo.trackstar.ui.screens.register.PersonalDetailsScreen
import com.vasilisneo.trackstar.ui.screens.register.RegisterViewModel
import com.vasilisneo.trackstar.ui.screens.main.MainAppScreen
import com.vasilisneo.trackstar.ui.screens.main.plan.SessionEditScreen
import com.vasilisneo.trackstar.ui.screens.main.plan.WeeklyPlanScreen
import com.vasilisneo.trackstar.ui.screens.main.PersonalInfoScreen
import com.vasilisneo.trackstar.ui.screens.main.ProfileScreen
import com.vasilisneo.trackstar.ui.screens.main.QRConnectScreen
import com.vasilisneo.trackstar.ui.screens.main.coach.AddAthleteScreen
import com.vasilisneo.trackstar.ui.screens.main.coach.AthleteDetailScreen
import com.vasilisneo.trackstar.ui.screens.main.coach.TemplateEditorScreen
import com.vasilisneo.trackstar.ui.screens.main.coach.TemplatesScreen
import com.vasilisneo.trackstar.ui.screens.main.diet.AIDietPlannerScreen
import com.vasilisneo.trackstar.ui.screens.main.SettingsScreen
import com.vasilisneo.trackstar.ui.screens.main.stats.ExerciseProgressScreen
import com.vasilisneo.trackstar.ui.screens.main.stats.HistoryScreen
import com.vasilisneo.trackstar.ui.screens.main.settings.AboutScreen
import com.vasilisneo.trackstar.ui.screens.main.settings.AppSettingsScreen
import com.vasilisneo.trackstar.ui.screens.main.settings.AppearanceScreen
import com.vasilisneo.trackstar.ui.screens.main.settings.CloseAccountScreen
import com.vasilisneo.trackstar.ui.screens.main.settings.NotificationsScreen
import com.vasilisneo.trackstar.ui.screens.subscription.SubscriptionScreen
import com.vasilisneo.trackstar.data.auth.TokenStore
import com.vasilisneo.trackstar.ui.theme.TrackstarTheme
import com.vasilisneo.trackstar.ui.theme.loadSavedTheme

// A trackstar://invite/{token} deep link, parsed from the launching (or new) intent. `coachName`
// is an optional query param the coach's share link carries, used to personalize the sheet.
data class PendingInvite(val token: String, val coachName: String?)

// A tapped booking push (type == "booking"), carried from the notification's data payload. kind is
// booked / withdrawn / cancelled / spot_open; the rest describe the session for the detail popup.
data class PendingBookingTap(
    val kind: String?,
    val slotId: String?,
    val date: String?,
    val time: String?,
    val sessionTitle: String?,
    val person: String?,
    /** The coach's reason, on a cancelled session. */
    val reason: String? = null,
)

// A first-time Google/Apple sign-in, staged to seed the onboarding flow with the prefilled name.
data class SocialSignup(val firstName: String?, val lastName: String?)

class MainActivity : ComponentActivity() {
    // Held at Activity scope so onNewIntent (link tapped while already running) can push into the
    // same Compose state the initial intent seeds. AcceptInviteSheet renders when this is set.
    private val pendingInvite = androidx.compose.runtime.mutableStateOf<PendingInvite?>(null)
    // A tapped / scanned activity-group link's token → join sheet, then the group page.
    private val pendingGroupToken = androidx.compose.runtime.mutableStateOf<String?>(null)
    private val openedGroup = androidx.compose.runtime.mutableStateOf<com.vasilisneo.trackstar.data.api.GroupSummary?>(null)

    // Staged when a new social user needs onboarding; seeds the shared RegisterViewModel.
    private val pendingSocialSignup = androidx.compose.runtime.mutableStateOf<SocialSignup?>(null)

    // A tapped booking notification, staged for the composition to show a popup / navigate.
    private val pendingBooking = androidx.compose.runtime.mutableStateOf<PendingBookingTap?>(null)

    // Android 13+ requires runtime consent to post notifications; harmless no-op below that.
    private val requestNotificationPermission =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }

    // Play's update screen (UpdateChecker); its result needs nothing from us.
    private val updateLauncher =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()) { }

    override fun onResume() {
        super.onResume()
        // The watch's Home follows the day (and gets it after a sign-in or a new day).
        com.vasilisneo.trackstar.data.wear.WearBridge.sendToday()
        // A newer version on Play: ask once (on launch and whenever the app comes back).
        lifecycleScope.launch {
            com.vasilisneo.trackstar.data.update.UpdateChecker.check(this@MainActivity, updateLauncher)
        }
    }

    /**
     * Android 12+: the system launch screen plays the logo animation (splash_logo_*.xml) the moment
     * the app is tapped. Keep it up until the animation has played and Home has something to show
     * (SplashGate, at most 3 s), then fade it out with a slight zoom, like iOS. Also picks the plan's
     * logo for the next launch (Android 13+; 12 always shows the white one).
     */
    @androidx.annotation.RequiresApi(31)
    private fun holdLaunchScreen() {
        val started = android.os.SystemClock.uptimeMillis()
        // The logo showing now is the one picked on the last launch (always the white one on 12).
        com.vasilisneo.trackstar.ui.components.SplashGate.plan =
            if (android.os.Build.VERSION.SDK_INT >= 33) com.vasilisneo.trackstar.data.billing.BillingManager.lastKnownPlan
            else com.vasilisneo.trackstar.data.billing.AppPlan.FREE
        com.vasilisneo.trackstar.ui.components.SplashGate.showing = true
        val content = findViewById<android.view.View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                val elapsed = android.os.SystemClock.uptimeMillis() - started
                val done = (com.vasilisneo.trackstar.ui.components.SplashGate.ready && elapsed >= 2300) || elapsed >= 3500
                if (done) content.viewTreeObserver.removeOnPreDrawListener(this)
                else content.postInvalidateOnAnimation()   // check again next frame
                return done
            }
        })
        splashScreen.setOnExitAnimationListener { view ->
            val gate = com.vasilisneo.trackstar.ui.components.SplashGate
            gate.showing = false
            val handoff = gate.handoff
            gate.handoff = null
            if (handoff != null) {
                // The welcome screen has the logo in the same place: just fade, it takes it from here.
                handoff()
                view.animate().alpha(0f).setDuration(300).withEndAction { view.remove() }.start()
            } else {
                view.animate().alpha(0f).scaleX(1.08f).scaleY(1.08f).setDuration(350)
                    .setInterpolator(android.view.animation.AccelerateInterpolator())
                    .withEndAction { view.remove() }.start()
            }
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            splashScreen.setSplashScreenTheme(when (com.vasilisneo.trackstar.data.billing.BillingManager.lastKnownPlan) {
                com.vasilisneo.trackstar.data.billing.AppPlan.FREE -> R.style.Theme_Trackstar
                com.vasilisneo.trackstar.data.billing.AppPlan.BRONZE -> R.style.Theme_Trackstar_SplashBronze
                com.vasilisneo.trackstar.data.billing.AppPlan.SILVER -> R.style.Theme_Trackstar_SplashSilver
                com.vasilisneo.trackstar.data.billing.AppPlan.GOLD -> R.style.Theme_Trackstar_SplashGold
            })
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleInviteIntent(intent)
        handleGroupIntent(intent)
        handleCommunityIntent(intent)
        handleTestIntent(intent)
        handleChatIntent(intent)
        handleBookingIntent(intent)
        // Apply the saved Appearance theme before the first frame so there's no midnight→theme flash.
        loadSavedTheme(this)
        // Auto-login: if a session token is already persisted, open straight into the main
        // app (mirrors MasterCoordinator.start() on iOS), otherwise start at Landing.
        val startDestination = if (TokenStore(this).isLoggedIn) "main" else "landing"
        val activityDemo = if (BuildConfig.DEBUG) intent.getStringExtra("activityDemo") else null
        // Nothing to wait for on the landing page or in a debug demo.
        if (startDestination != "main" || activityDemo != null) com.vasilisneo.trackstar.ui.components.SplashGate.markReady()
        if (android.os.Build.VERSION.SDK_INT >= 31) holdLaunchScreen()
        else if (savedInstanceState == null) {
            // Android 8–11: LaunchSplash draws the logo in Compose (and hands over to the welcome screen).
            com.vasilisneo.trackstar.ui.components.SplashGate.plan = com.vasilisneo.trackstar.data.billing.BillingManager.lastKnownPlan
            com.vasilisneo.trackstar.ui.components.SplashGate.showing = true
        }
        // Debug: store screenshots force a plan (GOLD for the coach tab) on the demo accounts.
        if (BuildConfig.DEBUG) intent.getStringExtra("demoPlan")?.let { com.vasilisneo.trackstar.data.billing.BillingManager.forceDemoPlan(it) }
        // Debug: the demo workout inside the real app (minimize / mini-bar / discard checks).
        if (activityDemo == "sessionInApp" && savedInstanceState == null) {
            com.vasilisneo.trackstar.data.workout.ActiveWorkout.session = com.vasilisneo.trackstar.ui.screens.main.activity.demoSessionViewModel()
            com.vasilisneo.trackstar.data.workout.ActiveWorkout.showFull = true
        }
        setContent {
            if (activityDemo != null && activityDemo != "sessionInApp") {
                TrackstarTheme {
                    if (activityDemo == "session") com.vasilisneo.trackstar.ui.screens.main.activity.SessionDemo(intent.getIntExtra("logSets", 0))
                    else if (activityDemo == "todayStrip") com.vasilisneo.trackstar.ui.screens.main.workout.TodayStripDemo()
                    else if (activityDemo == "cardioPicker") androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().then(Modifier.background(androidx.compose.ui.graphics.Color(0xFF0D0D17)))) {
                        com.vasilisneo.trackstar.ui.screens.main.activity.CardioPickerSheet(
                            last = com.vasilisneo.trackstar.data.activity.ActivityType.Run, onPick = {}, onDismiss = {})
                    }
                    else if (activityDemo == "coachSharing") {
                        val vm = androidx.lifecycle.viewmodel.compose.viewModel<com.vasilisneo.trackstar.ui.screens.main.coach.MyCoachViewModel>()
                        androidx.compose.runtime.LaunchedEffect(Unit) {
                            kotlinx.coroutines.delay(1500)   // after the (failing) first fetch
                            vm.showDemo(com.vasilisneo.trackstar.data.api.ProfileResponse(id = "c", email = null, firstName = "Maria",
                                lastName = "Ioannou", age = null, role = "coach", gender = null, height = null, weight = null,
                                targetWeight = null, country = null, coachName = null, coachingSince = null))
                        }
                        com.vasilisneo.trackstar.ui.screens.main.coach.MyCoachScreen(viewModel = vm)
                    }
                    else if (activityDemo == "athleteProfile") com.vasilisneo.trackstar.ui.screens.main.coach.AthleteProfileDemo(
                        shared = !intent.getBooleanExtra("notShared", false))
                    else com.vasilisneo.trackstar.ui.screens.main.activity.ActivityDemo(activityDemo, intent.getIntExtra("demoSteps", 0).takeIf { it > 0 },
                        intent.getStringExtra("sharePhoto"))
                }
                return@setContent
            }
            TrackstarTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                  com.vasilisneo.trackstar.ui.components.ScreenOverlayHostBox {
                    com.vasilisneo.trackstar.data.auth.DeviceLimitPrompt.Host()
                    // Mirrors AuthCoordinator on iOS: Landing is the real entry point
                    // (.resetStack root), Login/Create-Account are pushed from it with a
                    // back button.
                    val navController = rememberNavController()
                    // Bumped on logout: the launch logo plays again before the welcome screen.
                    val logoutSplash = androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
                    // Session expired (a token refresh failed — e.g. signed in on another device):
                    // force-logout to Landing so the app never runs on a dead session (like iOS).
                    androidx.compose.runtime.LaunchedEffect(navController) {
                        com.vasilisneo.trackstar.data.auth.AuthTokenHolder.sessionExpired.collect {
                            // Already at Landing (a prior expiry signal handled it) — don't navigate
                            // again, which would replay the transition and stack extra entries.
                            if (navController.currentDestination?.route != "landing") {
                                com.vasilisneo.trackstar.data.workout.ActiveWorkout.clear()
                                navController.navigate("landing") {
                                    popUpTo(navController.graph.id) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        }
                    }
                    NavHost(
                        navController = navController,
                        startDestination = startDestination,
                        // NavHost has no slide animation by default — this replicates
                        // iOS/UIKit's push/pop: new screen slides in from the right over
                        // the current one (which parallax-shifts left slightly), and pop
                        // reverses it.
                        enterTransition = { slideInHorizontally(initialOffsetX = { fullWidth -> fullWidth }) },
                        exitTransition = { slideOutHorizontally(targetOffsetX = { fullWidth -> -fullWidth / 3 }) },
                        popEnterTransition = { slideInHorizontally(initialOffsetX = { fullWidth -> -fullWidth / 3 }) },
                        popExitTransition = { slideOutHorizontally(targetOffsetX = { fullWidth -> fullWidth }) },
                    ) {
                        composable("landing") {
                            LandingScreen(
                                onCreateAccount = { navController.navigate("register") },
                                onLogin = { navController.navigate("login") },
                                onQuickLoginSuccess = {
                                    navController.navigate("main") {
                                        popUpTo("landing") { inclusive = true }
                                    }
                                }
                            )
                        }
                        composable(
                            route = "login?email={email}",
                            arguments = listOf(navArgument("email") { type = NavType.StringType; defaultValue = "" })
                        ) { backStackEntry ->
                            val initialEmail = backStackEntry.arguments?.getString("email") ?: ""
                            LoginScreen(
                                showBackButton = true,
                                onBackClick = { navController.popBackStack() },
                                initialEmail = initialEmail,
                                onForgotPassword = { navController.navigate("forgot_password") },
                                onLoginSuccess = {
                                    navController.navigate("main") {
                                        popUpTo("landing") { inclusive = true }
                                    }
                                },
                                onGoogleNewUser = { firstName, lastName ->
                                    pendingSocialSignup.value = SocialSignup(firstName, lastName)
                                    navController.navigate("social_onboarding")
                                },
                            )
                        }
                        composable("forgot_password") {
                            ForgotPasswordScreen(onBackClick = { navController.popBackStack() })
                        }
                        composable(
                            "main",
                            // Hold still while Profile zooms in/out on top instead of
                            // parallax-sliding like the auth push flow does.
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                        ) {
                            // Signed in: ask for notifications once Home is up (not over the welcome screen).
                            androidx.compose.runtime.LaunchedEffect(Unit) {
                                kotlinx.coroutines.delay(1200)
                                maybeRequestNotificationPermission()
                            }
                            MainAppScreen(
                                onProfileClick = { navController.navigate("profile") },
                                onScheduleWorkout = { navController.navigate("weekly_plan") },
                                onOpenBookSession = { navController.navigate("book_session") },
                                onOpenHistory = { navController.navigate("history") },
                                onOpenProgress = { navController.navigate("progress") },
                                onOpenAthlete = { athleteId -> navController.navigate("athlete/${Uri.encode(athleteId)}") },
                                onOpenAddAthlete = { navController.navigate("add_athlete") },
                                onOpenTemplates = { navController.navigate("templates") },
                                onOpenAvailability = { navController.navigate("coach_availability") },
                                onOpenAvailabilityOn = { date -> navController.navigate("coach_availability?date=$date") },
                                onOpenAllAthletes = { navController.navigate("all_athletes") },
                                onOpenCheckIns = { navController.navigate("coach_checkins") },
                                onOpenBookingSettings = { navController.navigate("settings_app_settings") },
                                onOpenAiDietPlanner = { navController.navigate("ai_diet_planner") },
                                onOpenSubscription = { navController.navigate("subscription") },
                                onOpenDiet = { navController.navigate("diet") },
                            )
                        }
                        composable(
                            "diet",
                            // Slide-up modal, matching iOS's full-screen Diet cover from the Home card.
                            enterTransition = { slideInVertically(initialOffsetY = { it }) },
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { slideOutVertically(targetOffsetY = { it }) },
                        ) {
                            com.vasilisneo.trackstar.ui.screens.main.diet.DietScreen(
                                onProfileClick = { navController.navigate("profile") },
                                onOpenAiPlanner = { navController.navigate("ai_diet_planner") },
                                onUpgrade = { navController.navigate("subscription") },
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable(
                            "templates",
                            enterTransition = { slideInVertically(initialOffsetY = { it }) },
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { slideOutVertically(targetOffsetY = { it }) },
                        ) {
                            TemplatesScreen(
                                onClose = { navController.popBackStack() },
                                onOpenTemplate = { id, name ->
                                    navController.navigate("template_editor/${Uri.encode(id)}/${Uri.encode(name)}")
                                },
                            )
                        }
                        composable(
                            route = "template_editor/{templateId}/{templateName}",
                            arguments = listOf(
                                navArgument("templateId") { type = NavType.StringType },
                                navArgument("templateName") { type = NavType.StringType },
                            ),
                            // Horizontal push over the Templates modal, like the athlete detail.
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { slideOutHorizontally(targetOffsetX = { fullWidth -> fullWidth }) },
                        ) { backStackEntry ->
                            TemplateEditorScreen(
                                templateId = backStackEntry.arguments?.getString("templateId") ?: "",
                                templateName = backStackEntry.arguments?.getString("templateName") ?: "",
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable(
                            "add_athlete",
                            // Slide-up modal like iOS's AddAthleteSheet.
                            enterTransition = { slideInVertically(initialOffsetY = { it }) },
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { slideOutVertically(targetOffsetY = { it }) },
                        ) {
                            AddAthleteScreen(
                                onClose = { navController.popBackStack() },
                                onAthleteAdded = { navController.popBackStack() },
                            )
                        }
                        composable(
                            route = "athlete/{athleteId}",
                            arguments = listOf(navArgument("athleteId") { type = NavType.StringType }),
                            // Horizontal push like weekly_plan (iOS pushes AthleteDetailView), not a modal.
                            // popExitTransition defaults to exitTransition (here None), so it must be set
                            // explicitly or back-press would jump-cut instead of sliding out to the right.
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { slideOutHorizontally(targetOffsetX = { fullWidth -> fullWidth }) },
                        ) { backStackEntry ->
                            AthleteDetailScreen(
                                athleteId = backStackEntry.arguments?.getString("athleteId") ?: "",
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable(
                            "all_athletes",
                            // Horizontal push over the MyTeam tab (from "Show all").
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { slideOutHorizontally(targetOffsetX = { fullWidth -> fullWidth }) },
                        ) {
                            com.vasilisneo.trackstar.ui.screens.main.coach.AllAthletesScreen(
                                onBack = { navController.popBackStack() },
                                onAthleteClick = { athlete -> athlete.id?.let { navController.navigate("athlete/${Uri.encode(it)}") } },
                            )
                        }
                        composable(
                            "weekly_plan",
                            // iOS pushes this via UIKit (WorkoutCoordinator.showWeeklyPlan) —
                            // a horizontal push, not a modal cover — so this uses the NavHost's
                            // default push transitions (same as "profile" et al.) rather than
                            // the vertical slide used for subscription/active_session.
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { slideOutHorizontally(targetOffsetX = { fullWidth -> fullWidth }) },
                        ) {
                            WeeklyPlanScreen(
                                onBackClick = { navController.popBackStack() },
                                onUpgrade = { navController.navigate("subscription") },
                                onOpenSession = { weekIdentifier, day, sessionId ->
                                    val sessionSegment = sessionId ?: "new"
                                    navController.navigate(
                                        "session_edit/${Uri.encode(weekIdentifier)}/${Uri.encode(day)}/${Uri.encode(sessionSegment)}"
                                    )
                                },
                            )
                        }
                        composable(
                            route = "session_edit/{weekIdentifier}/{day}/{sessionId}",
                            arguments = listOf(
                                navArgument("weekIdentifier") { type = NavType.StringType },
                                navArgument("day") { type = NavType.StringType },
                                navArgument("sessionId") { type = NavType.StringType },
                            ),
                            // Full-screen modal that slides up to present and down to dismiss, like
                            // iOS's fullScreenCover for SessionEditView (not a horizontal push).
                            enterTransition = { slideInVertically(initialOffsetY = { it }) },
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { slideOutVertically(targetOffsetY = { it }) },
                        ) { backStackEntry ->
                            val weekIdentifier = backStackEntry.arguments?.getString("weekIdentifier") ?: ""
                            val day = backStackEntry.arguments?.getString("day") ?: ""
                            val sessionSegment = backStackEntry.arguments?.getString("sessionId") ?: "new"
                            SessionEditScreen(
                                weekIdentifier = weekIdentifier,
                                day = day,
                                sessionId = sessionSegment.takeUnless { it == "new" },
                                onClose = { navController.popBackStack() },
                                onSaved = { navController.popBackStack() },
                            )
                        }
                        composable(
                            "profile",
                            // iOS presents Profile with a zoom transition (from the avatar),
                            // not a horizontal push — approximate it with a fade + slight
                            // scale so it grows in over the stationary main screen.
                            enterTransition = { fadeIn() + scaleIn(initialScale = 0.92f) },
                            popExitTransition = { fadeOut() + scaleOut(targetScale = 0.92f) },
                            // Hold still when a child (Subscription modal, Personal Info,
                            // Settings) is pushed over it, instead of parallax-sliding left.
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                        ) {
                            ProfileScreen(
                                onBackClick = { navController.popBackStack() },
                                onLogout = {
                                    com.vasilisneo.trackstar.data.workout.ActiveWorkout.clear()
                                    com.vasilisneo.trackstar.ui.components.SplashGate.plan = com.vasilisneo.trackstar.data.billing.BillingManager.planAtLogOut
                                    com.vasilisneo.trackstar.ui.components.SplashGate.showing = true
                                    logoutSplash.intValue++
                                    navController.navigate("landing") {
                                        popUpTo("landing") { inclusive = true }
                                    }
                                },
                                onPersonalInfo = { navController.navigate("personal_info") },
                                onSettings = { navController.navigate("settings") },
                                onUpgrade = { navController.navigate("subscription") },
                                onQrCode = { navController.navigate("qr") { launchSingleTop = true } },
                                onMyCoach = { navController.navigate("my_coach") },
                                onCheckIn = { navController.navigate("checkin") },
                            )
                        }
                        composable(
                            "checkin",
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { slideOutHorizontally(targetOffsetX = { fullWidth -> fullWidth }) },
                        ) {
                            com.vasilisneo.trackstar.ui.screens.main.attendance.CheckInScreen(onBack = { navController.popBackStack() })
                        }
                        composable(
                            "coach_checkins",
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { slideOutHorizontally(targetOffsetX = { fullWidth -> fullWidth }) },
                        ) {
                            com.vasilisneo.trackstar.ui.screens.main.attendance.CoachCheckInHubScreen(
                                onBack = { navController.popBackStack() },
                                onSessionCode = { navController.navigate("coach_session_code") },
                                onAttendance = { navController.navigate("coach_attendance") },
                                onGyms = { navController.navigate("coach_gyms") },
                            )
                        }
                        composable(
                            "coach_session_code",
                            popExitTransition = { slideOutHorizontally(targetOffsetX = { fullWidth -> fullWidth }) },
                        ) {
                            com.vasilisneo.trackstar.ui.screens.main.attendance.SessionCodeScreen(onBack = { navController.popBackStack() })
                        }
                        composable(
                            "coach_gyms",
                            popExitTransition = { slideOutHorizontally(targetOffsetX = { fullWidth -> fullWidth }) },
                        ) {
                            com.vasilisneo.trackstar.ui.screens.main.attendance.GymsScreen(onBack = { navController.popBackStack() })
                        }
                        composable(
                            "coach_attendance",
                            popExitTransition = { slideOutHorizontally(targetOffsetX = { fullWidth -> fullWidth }) },
                        ) {
                            com.vasilisneo.trackstar.ui.screens.main.attendance.CoachAttendanceScreen(onBack = { navController.popBackStack() })
                        }
                        composable(
                            "my_coach",
                            // Pushed from Profile like the other detail screens (Settings, Personal
                            // Info) — horizontal push, holds still under further pushes.
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { slideOutHorizontally(targetOffsetX = { fullWidth -> fullWidth }) },
                        ) {
                            com.vasilisneo.trackstar.ui.screens.main.coach.MyCoachScreen(
                                onBack = { navController.popBackStack() },
                                onShowQr = { navController.navigate("qr") { launchSingleTop = true } },
                            )
                        }
                        composable(
                            // Athlete books a session with their linked coach. Modal slide-up.
                            "book_session",
                            enterTransition = { slideInVertically(initialOffsetY = { it }) },
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { slideOutVertically(targetOffsetY = { it }) },
                        ) {
                            com.vasilisneo.trackstar.ui.screens.main.coach.BookSessionScreen(
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable(
                            // Coach manages the availability slots athletes can book. Modal slide-up.
                            // Optional ?date=yyyy-MM-dd opens straight to that day (e.g. a booking push).
                            "coach_availability?date={date}",
                            arguments = listOf(navArgument("date") { type = NavType.StringType; nullable = true; defaultValue = null }),
                            enterTransition = { slideInVertically(initialOffsetY = { it }) },
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { slideOutVertically(targetOffsetY = { it }) },
                        ) { backStackEntry ->
                            com.vasilisneo.trackstar.ui.screens.main.coach.CoachAvailabilityScreen(
                                onBack = { navController.popBackStack() },
                                initialDate = backStackEntry.arguments?.getString("date"),
                            )
                        }
                        composable(
                            "qr",
                            enterTransition = { slideInVertically(initialOffsetY = { it }) },
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { slideOutVertically(targetOffsetY = { it }) },
                        ) {
                            // Encode the signed-in user's real email (persisted at login) so a
                            // coach scanning this "My QR" resolves a real athlete, not a placeholder.
                            val store = remember { TokenStore(this@MainActivity) }
                            val myName = listOfNotNull(
                                store.firstName?.ifBlank { null }, store.lastName?.ifBlank { null }
                            ).joinToString(" ")
                            QRConnectScreen(
                                qrString = store.email ?: "",
                                displayName = myName,
                                onBackClick = { navController.popBackStack() },
                                // Athlete scans a coach's invite QR (a trackstar://invite link) —
                                // stage it and pop back so AcceptInviteSheet shows over the tabs.
                                onScan = { code ->
                                    val invite = runCatching { parseInviteUri(Uri.parse(code)) }.getOrNull()
                                    // The camera reports the code on every frame — close only once.
                                    if (invite != null && pendingInvite.value == null) {
                                        pendingInvite.value = invite
                                        navController.popBackStack()
                                    }
                                },
                            )
                        }
                        composable(
                            "subscription",
                            // iOS presents this as a fullScreenCover — slide up from the
                            // bottom like a modal rather than the horizontal auth push.
                            enterTransition = { slideInVertically(initialOffsetY = { it }) },
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { slideOutVertically(targetOffsetY = { it }) },
                        ) {
                            SubscriptionScreen(onDismiss = { navController.popBackStack() })
                        }
                        composable(
                            // Full-screen modal like the AI workout planner (which lives inside the
                            // weekly-plan flow). Its ViewModel is owned here and disposed on exit.
                            "ai_diet_planner",
                            enterTransition = { slideInVertically(initialOffsetY = { it }) },
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { slideOutVertically(targetOffsetY = { it }) },
                        ) {
                            val vm = remember { com.vasilisneo.trackstar.ui.screens.main.diet.AIDietPlannerViewModel() }
                            AIDietPlannerScreen(
                                viewModel = vm,
                                onClose = { vm.dispose(); navController.popBackStack() },
                                onApplied = {
                                    vm.dispose()
                                    com.vasilisneo.trackstar.ui.screens.main.diet.DietRefreshSignal.bump()
                                    navController.popBackStack()
                                },
                            )
                        }
                        composable(
                            // iOS pushes History (horizontal) and hides the tab bar; full-screen route here.
                            "history",
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { slideOutHorizontally(targetOffsetX = { fullWidth -> fullWidth }) },
                        ) {
                            HistoryScreen(onBack = { navController.popBackStack() }, onUpgrade = { navController.navigate("subscription") })
                        }
                        composable(
                            "progress",
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { slideOutHorizontally(targetOffsetX = { fullWidth -> fullWidth }) },
                        ) {
                            ExerciseProgressScreen(onBack = { navController.popBackStack() })
                        }
                        composable("personal_info") {
                            PersonalInfoScreen(onBackClick = { navController.popBackStack() })
                        }
                        composable("settings") {
                            SettingsScreen(
                                onBackClick = { navController.popBackStack() },
                                onOpenDetail = { route -> navController.navigate("settings_$route") }
                            )
                        }
                        composable("settings_notifications") {
                            NotificationsScreen(onBackClick = { navController.popBackStack() })
                        }
                        composable(
                            "settings_appearance",
                            // Hold still while the Subscription modal slides up over it (forward exit),
                            // but slide out to the right when backing out of Appearance itself.
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { slideOutHorizontally(targetOffsetX = { fullWidth -> fullWidth }) },
                        ) {
                            AppearanceScreen(
                                onBackClick = { navController.popBackStack() },
                                onUpgrade = { navController.navigate("subscription") }
                            )
                        }
                        composable("settings_app_settings") {
                            AppSettingsScreen(onBackClick = { navController.popBackStack() })
                        }
                        composable("settings_devices") {
                            com.vasilisneo.trackstar.ui.screens.main.settings.DevicesScreen(onBackClick = { navController.popBackStack() })
                        }
                        composable("settings_about") {
                            AboutScreen(onBackClick = { navController.popBackStack() })
                        }
                        composable("settings_close_account") {
                            CloseAccountScreen(
                                onDismiss = { navController.popBackStack() },
                                onClosed = {
                                    // Account deleted — full wipe including cached credentials
                                    // so "Continue as" won't offer the dead account.
                                    TokenStore(this@MainActivity).clearAll()
                                    navController.navigate("landing") {
                                        popUpTo("landing") { inclusive = true }
                                    }
                                }
                            )
                        }

                        // Registration flow — nested graph so every step shares one
                        // RegisterViewModel instance (same shape as iOS's shared
                        // RegisterViewModel passed down the whole NavigationStack).
                        navigation(startDestination = "email_entry", route = "register") {
                            composable("email_entry") { backStackEntry ->
                                val parentEntry = remember(backStackEntry) { navController.getBackStackEntry("register") }
                                val registerViewModel: RegisterViewModel = viewModel(parentEntry)
                                EmailEntryScreen(
                                    viewModel = registerViewModel,
                                    onBackClick = { navController.popBackStack() },
                                    onNewEmail = { navController.navigate("create_password") },
                                    onExistingEmail = { email ->
                                        navController.navigate("login?email=${Uri.encode(email)}")
                                    },
                                    onGoogleExisting = {
                                        navController.navigate("main") { popUpTo("landing") { inclusive = true } }
                                    },
                                    onGoogleNewUser = { firstName, lastName ->
                                        pendingSocialSignup.value = SocialSignup(firstName, lastName)
                                        navController.navigate("social_onboarding")
                                    },
                                )
                            }
                            composable("create_password") { backStackEntry ->
                                val parentEntry = remember(backStackEntry) { navController.getBackStackEntry("register") }
                                val registerViewModel: RegisterViewModel = viewModel(parentEntry)
                                CreatePasswordScreen(
                                    viewModel = registerViewModel,
                                    onBackClick = { navController.popBackStack() },
                                    onContinue = { navController.navigate("personal_details") }
                                )
                            }
                            composable("personal_details") { backStackEntry ->
                                val parentEntry = remember(backStackEntry) { navController.getBackStackEntry("register") }
                                val registerViewModel: RegisterViewModel = viewModel(parentEntry)
                                PersonalDetailsScreen(
                                    viewModel = registerViewModel,
                                    onBackClick = { navController.popBackStack() },
                                    onContinue = { navController.navigate("body_metrics") }
                                )
                            }
                            composable("body_metrics") { backStackEntry ->
                                val parentEntry = remember(backStackEntry) { navController.getBackStackEntry("register") }
                                val registerViewModel: RegisterViewModel = viewModel(parentEntry)
                                BodyMetricsScreen(
                                    viewModel = registerViewModel,
                                    onBackClick = { navController.popBackStack() },
                                    onContinue = { navController.navigate("fitness_profile") }
                                )
                            }
                            composable("fitness_profile") { backStackEntry ->
                                val parentEntry = remember(backStackEntry) { navController.getBackStackEntry("register") }
                                val registerViewModel: RegisterViewModel = viewModel(parentEntry)
                                FitnessProfileScreen(
                                    viewModel = registerViewModel,
                                    onBackClick = { navController.popBackStack() },
                                    onContinue = { navController.navigate("goals") }
                                )
                            }
                            composable("goals") { backStackEntry ->
                                val parentEntry = remember(backStackEntry) { navController.getBackStackEntry("register") }
                                val registerViewModel: RegisterViewModel = viewModel(parentEntry)
                                GoalsScreen(
                                    viewModel = registerViewModel,
                                    onBackClick = { navController.popBackStack() },
                                    onContinue = {
                                        registerViewModel.register {
                                            navController.navigate("main") {
                                                popUpTo("landing") { inclusive = true }
                                            }
                                        }
                                    }
                                )
                            }
                        }

                        // Onboarding for a first-time social (Google/Apple) user — they're already
                        // authenticated, so it starts at personal details (name prefilled) and ends by
                        // saving the profile, not creating an account.
                        navigation(startDestination = "s_personal_details", route = "social_onboarding") {
                            composable("s_personal_details") { backStackEntry ->
                                val parentEntry = remember(backStackEntry) { navController.getBackStackEntry("social_onboarding") }
                                val vm: RegisterViewModel = viewModel(parentEntry)
                                androidx.compose.runtime.LaunchedEffect(Unit) {
                                    vm.isSocialSignup = true
                                    pendingSocialSignup.value?.let { s ->
                                        if (vm.firstName.isBlank()) vm.onFirstNameChange(s.firstName.orEmpty())
                                        if (vm.lastName.isBlank()) vm.onLastNameChange(s.lastName.orEmpty())
                                    }
                                }
                                PersonalDetailsScreen(
                                    viewModel = vm,
                                    onBackClick = { navController.popBackStack() },
                                    onContinue = { navController.navigate("s_body_metrics") },
                                )
                            }
                            composable("s_body_metrics") { backStackEntry ->
                                val parentEntry = remember(backStackEntry) { navController.getBackStackEntry("social_onboarding") }
                                val vm: RegisterViewModel = viewModel(parentEntry)
                                BodyMetricsScreen(viewModel = vm, onBackClick = { navController.popBackStack() }, onContinue = { navController.navigate("s_fitness_profile") })
                            }
                            composable("s_fitness_profile") { backStackEntry ->
                                val parentEntry = remember(backStackEntry) { navController.getBackStackEntry("social_onboarding") }
                                val vm: RegisterViewModel = viewModel(parentEntry)
                                FitnessProfileScreen(viewModel = vm, onBackClick = { navController.popBackStack() }, onContinue = { navController.navigate("s_goals") })
                            }
                            composable("s_goals") { backStackEntry ->
                                val parentEntry = remember(backStackEntry) { navController.getBackStackEntry("social_onboarding") }
                                val vm: RegisterViewModel = viewModel(parentEntry)
                                GoalsScreen(
                                    viewModel = vm,
                                    onBackClick = { navController.popBackStack() },
                                    onContinue = {
                                        vm.completeSocialProfile {
                                            pendingSocialSignup.value = null
                                            navController.navigate("main") {
                                                popUpTo("landing") { inclusive = true }
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }

                    // Invite deep link (trackstar://invite/{token}) — renders as a modal sheet
                    // over whatever screen is showing. Only ever set when the athlete is logged in
                    // (gated in handleInviteIntent).
                    pendingInvite.value?.let { invite ->
                        com.vasilisneo.trackstar.ui.screens.main.coach.AcceptInviteSheet(
                            token = invite.token,
                            coachName = invite.coachName,
                            onDismiss = { pendingInvite.value = null },
                        )
                    }

                    // Activity group link (trackstar://group/{token} or the trackstar.fitness page).
                    pendingGroupToken.value?.let { token ->
                        com.vasilisneo.trackstar.ui.screens.main.activity.JoinGroupConfirmDialog(
                            token = token,
                            onJoined = { g -> pendingGroupToken.value = null; openedGroup.value = g },
                            onCancel = { pendingGroupToken.value = null },
                        )
                    }
                    openedGroup.value?.let { g ->
                        com.vasilisneo.trackstar.ui.screens.main.activity.GroupDetailDialog(g.id, g.name, onClose = { openedGroup.value = null })
                    }

                    // Community link (trackstar://community/{token} or the trackstar.fitness page).
                    val communityInvite = com.vasilisneo.trackstar.data.community.CommunityStore.pendingInvite.collectAsState().value
                    communityInvite?.let { token ->
                        com.vasilisneo.trackstar.ui.screens.main.community.JoinCommunityConfirmSheet(
                            token = token,
                            onJoined = { c ->
                                com.vasilisneo.trackstar.data.community.CommunityStore.pendingInvite.value = null
                                com.vasilisneo.trackstar.data.community.CommunityStore.pendingRoute.value =
                                    com.vasilisneo.trackstar.data.community.CommunityStore.Route.Community(c.id)
                            },
                            onCancel = { com.vasilisneo.trackstar.data.community.CommunityStore.pendingInvite.value = null },
                        )
                    }

                    // Tapped booking notification: cancelled -> detail popup (the slot is gone, so
                    // there's nothing to navigate to); spot_open -> athlete's booking screen;
                    // booked/withdrawn -> coach's availability screen.
                    pendingBooking.value?.let { tap ->
                        when (tap.kind) {
                            "cancelled" -> CancelledSessionDialog(tap) { pendingBooking.value = null }
                            // restored: their session is back on (booked again, or free to book again).
                            "spot_open", "updated", "new_slots", "restored", "restored_open" -> androidx.compose.runtime.LaunchedEffect(tap) {
                                navController.navigate("book_session"); pendingBooking.value = null
                            }
                            "booked", "withdrawn" -> androidx.compose.runtime.LaunchedEffect(tap) {
                                // Open straight to the booked day so the booking is visible, not today.
                                val route = tap.date?.let { "coach_availability?date=$it" } ?: "coach_availability"
                                navController.navigate(route); pendingBooking.value = null
                            }
                            else -> androidx.compose.runtime.LaunchedEffect(tap) { pendingBooking.value = null }
                        }
                    }
                    // The logo in the plan's colour as the app opens (cold start only). Android 12+ shows it
                    // in the system launch screen instead (holdLaunchScreen).
                    if (savedInstanceState == null && android.os.Build.VERSION.SDK_INT < 31) com.vasilisneo.trackstar.ui.components.LaunchSplash()
                    if (logoutSplash.intValue > 0) androidx.compose.runtime.key(logoutSplash.intValue) {
                        com.vasilisneo.trackstar.ui.components.LaunchSplash(fadeIn = true)
                    }
                  }
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleInviteIntent(intent)
        handleGroupIntent(intent)
        handleCommunityIntent(intent)
        handleTestIntent(intent)
        handleChatIntent(intent)
        handleBookingIntent(intent)
    }

    // Reads a tapped booking notification's data extras (see TrackstarMessagingService) and stages it
    // for the composition. Ignored unless logged in — the routing targets live in the main graph.
    private fun handleBookingIntent(intent: android.content.Intent?) {
        if (intent?.getStringExtra("type") != "booking") return
        if (!TokenStore(this).isLoggedIn) return
        pendingBooking.value = PendingBookingTap(
            kind = intent.getStringExtra("kind"),
            slotId = intent.getStringExtra("slotId"),
            date = intent.getStringExtra("date"),
            time = intent.getStringExtra("time"),
            sessionTitle = intent.getStringExtra("sessionTitle"),
            person = intent.getStringExtra("person"),
            reason = intent.getStringExtra("reason"),
        )
    }

    // Parses trackstar://invite/{token}[?coachName=...] from an intent and stages it for the
    // AcceptInviteSheet. Ignored unless the athlete is logged in — an unauthenticated deep link
    // has no session to link a coach to, so we drop it rather than routing through auth.
    private fun handleInviteIntent(intent: android.content.Intent?) {
        val invite = intent?.data?.let(::parseInviteUri) ?: return
        if (!TokenStore(this).isLoggedIn) return
        pendingInvite.value = invite
    }

    // A community invite link (join sheet) or a tapped community notification (opens the post, the
    // community, someone's profile or My page in the Community tab). Logged-in users only.
    private fun handleCommunityIntent(intent: android.content.Intent?) {
        if (!TokenStore(this).isLoggedIn || !com.vasilisneo.trackstar.data.community.CommunitySwitch.enabled.value) return
        val store = com.vasilisneo.trackstar.data.community.CommunityStore
        intent?.data?.toString()?.let(store::token)?.let { store.pendingInvite.value = it; return }
        if (intent?.getStringExtra("type") != "community") return
        val kind = intent.getStringExtra("kind")
        val userId = intent.getStringExtra("userId")
        val postId = intent.getStringExtra("postId")
        val communityId = intent.getStringExtra("communityId")
        store.pendingRoute.value = when {
            kind == "follow_request" -> com.vasilisneo.trackstar.data.community.CommunityStore.Route.MyPosts
            kind == "follow" && userId != null -> com.vasilisneo.trackstar.data.community.CommunityStore.Route.Person(userId)
            postId != null -> com.vasilisneo.trackstar.data.community.CommunityStore.Route.Post(postId)
            communityId != null -> com.vasilisneo.trackstar.data.community.CommunityStore.Route.Community(communityId)
            else -> null
        }
    }

    // A tapped coach-test push: a test set for me opens over Home; an athlete's result opens on the
    // coach tab (MainAppScreen switches tab, the screen opens the test).
    private fun handleTestIntent(intent: android.content.Intent?) {
        if (!TokenStore(this).isLoggedIn || intent?.getStringExtra("type") != "test") return
        val testId = intent.getStringExtra("testId") ?: return
        val store = com.vasilisneo.trackstar.data.tests.TestStore
        if (intent.getStringExtra("kind") == "result") store.pendingCoachTest.value = testId
        else store.pendingMyTest.value = testId
    }

    // A tapped chat push: a message from my coach opens over Home; one from an athlete on the coach
    // tab (MainAppScreen switches tab, the screen opens the conversation).
    private fun handleChatIntent(intent: android.content.Intent?) {
        if (!TokenStore(this).isLoggedIn || intent?.getStringExtra("type") != "chat") return
        val fromId = intent.getStringExtra("fromId") ?: return
        val store = com.vasilisneo.trackstar.data.chat.ChatStore
        if (intent.getStringExtra("athleteId") == fromId) store.pendingCoachChat.value = fromId
        else store.pendingAthleteChat.value = fromId
    }

    // Stages an activity-group link for the join sheet (logged-in users only, like coach invites).
    private fun handleGroupIntent(intent: android.content.Intent?) {
        val link = intent?.data?.toString() ?: return
        val token = com.vasilisneo.trackstar.data.activity.GroupStore.token(link) ?: return
        if (!TokenStore(this).isLoggedIn) return
        pendingGroupToken.value = token
    }

    // Ask for POST_NOTIFICATIONS on Android 13+ (Tiramisu) if not already granted. Pre-13 devices
    // grant notifications at install, so nothing to do.
    private fun maybeRequestNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) return
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(
            this, android.Manifest.permission.POST_NOTIFICATIONS,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!granted) requestNotificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }
}

// Parses a trackstar://invite/{token}[?coachName=...] URI into a PendingInvite, or null if it isn't
// a valid invite link. Shared by the deep-link intent handler and the in-app QR scanner.
fun parseInviteUri(data: Uri): PendingInvite? {
    if (!data.scheme.equals("trackstar", ignoreCase = true)) return null
    if (!data.host.equals("invite", ignoreCase = true)) return null
    val token = data.lastPathSegment?.takeIf { it.isNotBlank() } ?: return null
    return PendingInvite(token, data.getQueryParameter("coachName"))
}

// Shown when an athlete taps a "Session cancelled" push. The slot no longer exists server-side, so
// the details come entirely from the notification payload.
@androidx.compose.runtime.Composable
private fun CancelledSessionDialog(tap: PendingBookingTap, onDismiss: () -> Unit) {
    val whenText = buildString {
        tap.date?.let { append(prettyBookingDate(it)) }
        tap.time?.let { if (isNotEmpty()) append(" at "); append(it) }
    }
    val detail = buildString {
        tap.sessionTitle?.takeIf { it.isNotBlank() }?.let { append("\"").append(it).append("\"\n") }
        if (whenText.isNotBlank()) append(whenText)
        tap.person?.takeIf { it.isNotBlank() }?.let { append("\nwith ").append(it) }
        tap.reason?.takeIf { it.isNotBlank() }?.let { append("\n\n").append(it) }
    }.ifBlank { "Your session has been cancelled." }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = androidx.compose.ui.graphics.Color(0xFF1A1A26),
        title = { androidx.compose.material3.Text("Session cancelled", color = androidx.compose.ui.graphics.Color.White) },
        text = {
            androidx.compose.material3.Text(
                detail,
                color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.75f),
            )
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                androidx.compose.material3.Text("OK")
            }
        },
    )
}

// "2026-08-11" -> "Tue, 11 Aug"; falls back to the raw string if it doesn't parse.
private fun prettyBookingDate(iso: String): String = runCatching {
    java.time.LocalDate.parse(iso)
        .format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM"))
}.getOrDefault(iso)

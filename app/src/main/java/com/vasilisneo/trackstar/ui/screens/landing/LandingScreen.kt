package com.vasilisneo.trackstar.ui.screens.landing

// Replica of LandingView (Trackstar/UI/View/InitialView.swift) on iOS — the real app
// entry point; Login (and eventually Create Account) are pushed from here, which is why
// LoginScreen has a back button. When there's a cached signed-out user, shows iOS's
// "Continue as" quick-login card for one-tap re-login.

import com.vasilisneo.trackstar.ui.components.LoadingLabel
import com.vasilisneo.trackstar.ui.components.SplashGate
import com.vasilisneo.trackstar.ui.components.splashLogoRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.vasilisneo.trackstar.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vasilisneo.trackstar.R
import com.vasilisneo.trackstar.ui.components.AuthBackground
import com.vasilisneo.trackstar.ui.components.AuthErrorText
import com.vasilisneo.trackstar.ui.screens.login.LoginViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// Local to this screen, distinct from the app's theme accent — matches iOS's
// `private let accent = Color(red: 0.35, green: 0.45, blue: 1.0)` in LandingView.
private val LandingAccent = Color(0xFF5973FF)

@Composable
fun LandingScreen(
    onCreateAccount: () -> Unit = {},
    onLogin: () -> Unit = {},
    onQuickLoginSuccess: () -> Unit = {},
    loginViewModel: LoginViewModel = viewModel(),
) {
    // Re-check TokenStore every time Landing is (re)composed — matches InitialView's
    // .onAppear re-checking canQuickLogin on every reveal, not just once per ViewModel
    // lifetime, so the card reappears after dismissContinueAs() the next time you're back.
    LaunchedEffect(Unit) { loginViewModel.refreshCachedEmail() }
    val cachedEmail = loginViewModel.cachedEmail

    // Opening the app: the logo starts where the launch screen left it (centred, at its size) with
    // the rest hidden, then moves up into place as the title and buttons come in. iOS: LandingView.
    val opening = remember { SplashGate.showing }
    var intro by remember { mutableStateOf(opening) }
    var showRest by remember { mutableStateOf(!opening) }
    val introScope = rememberCoroutineScope()
    DisposableEffect(Unit) {
        if (opening) SplashGate.handoff = {
            introScope.launch { delay(150); intro = false }
            introScope.launch { delay(350); showRest = true }
        }
        onDispose { SplashGate.handoff = null }
    }
    val introProgress by animateFloatAsState(if (intro) 1f else 0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow), label = "intro")
    val restAlpha by animateFloatAsState(if (showRest) 1f else 0f, tween(450), label = "rest")

    // Mirrors InitialView: showContinueAs starts false and flips true 0.25s after the
    // cached email becomes available, so the card slides up over the buttons rather than
    // swapping them out — the branding section never reflows.
    var showContinueAs by remember { mutableStateOf(false) }
    val dragOffset = remember { Animatable(0f) }
    LaunchedEffect(cachedEmail) {
        if (cachedEmail != null) {
            // After the logo has moved into place, when the app is opening.
            delay(if (opening) 2000 else 250)
            dragOffset.snapTo(0f)
            showContinueAs = true
        } else {
            showContinueAs = false
        }
    }


    val scope = rememberCoroutineScope()
    val dismissThresholdPx = with(LocalDensity.current) { 60.dp.toPx() }

    Box(modifier = Modifier.fillMaxSize()) {
        AuthBackground(glowOffsetY = (-180).dp)

        Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            BrandingSection(introProgress, restAlpha, Modifier.padding(top = 20.dp))
            Carousel(Modifier.weight(1f).padding(top = 24.dp, bottom = 20.dp).graphicsLayer { alpha = restAlpha })
            ButtonsSection(
                onCreateAccount = onCreateAccount,
                onLogin = onLogin,
                modifier = Modifier.graphicsLayer {
                    alpha = if (showContinueAs) 0f else restAlpha
                    translationY = (1f - restAlpha) * 24.dp.toPx()
                },
            )
        }

        AnimatedVisibility(
            visible = showContinueAs,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).safeDrawingPadding(),
        ) {
            ContinueAsSection(
                email = cachedEmail.orEmpty(),
                isLoading = loginViewModel.isLoading,
                errorMessage = loginViewModel.errorMessage,
                onContinue = { loginViewModel.quickLogin(onQuickLoginSuccess) },
                onNotYou = {
                    loginViewModel.dismissContinueAs()
                    showContinueAs = false
                },
                modifier = Modifier
                    .offset { IntOffset(0, dragOffset.value.roundToInt()) }
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (dragOffset.value > dismissThresholdPx) {
                                    // Let AnimatedVisibility's own exit transition take over
                                    // from wherever the drag left off — do NOT reset
                                    // dragOffset here. Snapping it to 0 at the same moment
                                    // showContinueAs flips to false raced against the exit
                                    // animation's own slide-down, causing the card to jump
                                    // back into view for a frame before disappearing.
                                    loginViewModel.dismissContinueAs()
                                    showContinueAs = false
                                } else {
                                    scope.launch { dragOffset.animateTo(0f, animationSpec = spring()) }
                                }
                            },
                            onDragCancel = { scope.launch { dragOffset.animateTo(0f, animationSpec = spring()) } },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                scope.launch { dragOffset.snapTo((dragOffset.value + dragAmount).coerceAtLeast(0f)) }
                            },
                        )
                    },
            )
        }
    }
}

// Mirrors iOS's `.lineLimit(1).truncationMode(.middle)` on the cached-email row — Compose's
// Text has no built-in middle-ellipsis, so measure the full string and binary-search the
// widest head+tail split that still fits the available width.
//
// The final Text MUST render with softWrap = false: the ellipsis char "…" (U+2026) is a valid
// line-break opportunity, so with the default softWrap = true + maxLines = 1 Compose breaks the
// line right after the "…" and drops the tail onto a hidden second line — you'd see
// "vasilis.neophyt…" with the tail missing, i.e. an end-truncation. softWrap = false lays the
// already-fitted string out on one line exactly as it was measured.
@Composable
private fun MiddleEllipsisText(
    text: String,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val style = TextStyle(fontSize = fontSize, fontWeight = fontWeight, color = color)
    BoxWithConstraints(modifier = modifier) {
        val maxWidthPx = constraints.maxWidth
        val fullWidth = measurer.measure(text, style, maxLines = 1, softWrap = false).size.width
        val display = if (fullWidth <= maxWidthPx || text.length <= 3) {
            text
        } else {
            var lo = 0
            var hi = text.length
            var best = "…"
            while (lo <= hi) {
                val mid = (lo + hi) / 2
                val headLen = (mid + 1) / 2
                val tailLen = mid - headLen
                val candidate = if (mid <= 0) "…" else text.take(headLen) + "…" + text.takeLast(tailLen)
                val width = measurer.measure(candidate, style, maxLines = 1, softWrap = false).size.width
                if (width <= maxWidthPx) {
                    best = candidate
                    lo = mid + 1
                } else {
                    hi = mid - 1
                }
            }
            best
        }
        Text(display, fontSize = fontSize, fontWeight = fontWeight, color = color, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun ContinueAsSection(
    email: String,
    isLoading: Boolean,
    errorMessage: String?,
    onContinue: () -> Unit,
    onNotYou: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // iOS wraps the header + card in one shared panel (.ultraThinMaterial, 30pt corners,
    // 20/24/40 padding, 15pt outer margin) instead of the header floating directly on the
    // page background — replicated here with a flat translucent fill (no Modifier.blur(),
    // same API-26 reasoning as AuthBackground).
    Column(
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 15.dp)
            .padding(bottom = 32.dp)
            .background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(30.dp))
            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(30.dp))
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 40.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Continue as", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
            Text("Not you?", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = LandingAccent, modifier = Modifier.clickable(onClick = onNotYou))
        }

        errorMessage?.let { AuthErrorText(it) }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
                .clickable(enabled = !isLoading, onClick = onContinue)
                .padding(horizontal = 16.dp)
        ) {
            Box(
                modifier = Modifier.size(46.dp).clip(CircleShape).background(LandingAccent.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Text(email.take(1).uppercase(), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = LandingAccent)
            }
            MiddleEllipsisText(
                text = email,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            if (isLoading) {
                LoadingLabel("Logging in…", Color.White.copy(alpha = 0.5f), 13.sp)
            } else {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun BrandingSection(introProgress: Float, restAlpha: Float, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp)
    ) {
        // The ring and star, as on the launch screen (same images, same plan colour).
        val (ringRes, starRes) = remember { splashLogoRes(SplashGate.plan) }
        val rootView = LocalView.current.rootView
        var logoCenterY by remember { mutableFloatStateOf(0f) }
        Box(
            modifier = Modifier
                .size(72.dp)
                .onGloballyPositioned { logoCenterY = it.boundsInWindow().center.y }
                // Intro: centred in the screen at the launch screen's size (120).
                .graphicsLayer {
                    val scale = 1f + introProgress * (120f / 72f - 1f)
                    scaleX = scale; scaleY = scale
                    translationY = if (logoCenterY > 0f) introProgress * (rootView.height / 2f - logoCenterY) else 0f
                }
        ) {
            Image(painterResource(ringRes), null, Modifier.fillMaxSize())
            Image(painterResource(starRes), null, Modifier.fillMaxSize())
        }

        Text(
            text = "Trackstar",
            fontSize = 32.sp,
            fontWeight = FontWeight.Black,
            color = Color.White,
            modifier = Modifier.graphicsLayer {
                alpha = restAlpha
                translationY = (1f - restAlpha) * 12.dp.toPx()
            }
        )
    }
}

@Composable
private fun ButtonsSection(onCreateAccount: () -> Unit, onLogin: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 48.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White)
                .clickable(onClick = onCreateAccount),
            contentAlignment = Alignment.Center
        ) {
            Text("Create account", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.Black)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White.copy(alpha = 0.1f))
                .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(28.dp))
                .clickable(onClick = onLogin),
            contentAlignment = Alignment.Center
        ) {
            Text("Log in", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
    }
}

/** What the app does: real screens that swipe by on their own. iOS: LandingView.slides. */
private class Slide(val image: Int, val title: String, val text: String)
private val Slides = listOf(
    Slide(R.drawable.welcome_1, "Plan your week", "Your sessions and your day at a glance"),
    Slide(R.drawable.welcome_2, "Log every set", "Weights, reps and rest timers as you train"),
    Slide(R.drawable.welcome_3, "Record your activities", "Runs, rides, hikes and ski days on the map"),
    Slide(R.drawable.welcome_4, "Track diet and weight", "Meals, macros and your progress over time"),
)

@Composable
private fun Carousel(modifier: Modifier = Modifier) {
    val pager = rememberPagerState { Slides.size }
    // Next slide every 4 s; swiping restarts the wait.
    LaunchedEffect(pager.settledPage) {
        delay(4000)
        pager.animateScrollToPage((pager.settledPage + 1) % Slides.size, animationSpec = tween(500))
    }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { i -> SlideView(Slides[i]) }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(Slides.size) { i ->
                val current = i == pager.currentPage
                val width by androidx.compose.animation.core.animateDpAsState(if (current) 18.dp else 6.dp, label = "dot")
                Box(Modifier.size(width = width, height = 6.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = if (current) 0.9f else 0.25f)))
            }
        }
    }
}

@Composable
private fun SlideView(slide: Slide) {
    Column(Modifier.fillMaxSize().padding(horizontal = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            painterResource(slide.image), null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .weight(1f)
                .aspectRatio(0.72f, matchHeightConstraintsFirst = true)
                .clip(RoundedCornerShape(24.dp))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(24.dp))
                // The screen fades out at the bottom, into the caption.
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(Brush.verticalGradient(0.6f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                }
        )
        Spacer(Modifier.height(14.dp))
        Text(slide.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(slide.text, fontSize = 14.sp, color = Color.White.copy(alpha = 0.5f), textAlign = TextAlign.Center)
    }
}

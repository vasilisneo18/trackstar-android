@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.vasilisneo.trackstar.ui.screens.main.activity

// GPS activities on Android: the Home card, the full-screen recorder (live Google Map, stats,
// start / pause / finish), the summary / detail screen (route map, stats, splits or slope runs) and
// the day's activities carousel. Mirrors iOS's UI/View/MainApp/Activity/ActivityViews.swift.

import com.vasilisneo.trackstar.ui.components.RecordTileIntro
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Rowing
import androidx.compose.material.icons.filled.NordicWalking
import androidx.compose.material.icons.filled.Stairs
import androidx.compose.material.icons.filled.PedalBike
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownhillSkiing
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.GroupOff
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Snowboarding
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.filled.LocationSearching
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.draggable
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.drawText
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.health.connect.client.PermissionController
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Polyline as MapPolyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.vasilisneo.trackstar.data.activity.ActivityFormat
import com.vasilisneo.trackstar.data.activity.ActivityRecorder
import com.vasilisneo.trackstar.data.activity.ActivityStore
import com.vasilisneo.trackstar.data.activity.ActivityType
import com.vasilisneo.trackstar.data.activity.SlopeAnalyzer
import com.vasilisneo.trackstar.data.activity.activityType
import com.vasilisneo.trackstar.data.activity.coordinates
import com.vasilisneo.trackstar.data.activity.isIndoor
import com.vasilisneo.trackstar.data.activity.displayTitle
import com.vasilisneo.trackstar.data.activity.paceSecondsPerKm
import com.vasilisneo.trackstar.data.activity.speedKmh
import com.vasilisneo.trackstar.data.api.RecordedActivity
import com.vasilisneo.trackstar.data.health.HealthConnectManager
import com.vasilisneo.trackstar.ui.i18n.Text
import androidx.compose.material3.Text as RawText
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.theme.trackstarBackground
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val CardFill = Color.White.copy(alpha = 0.06f)

/** System bar sizes measured in the host screen — a Dialog window doesn't receive them reliably. */
data class BarInsets(val top: androidx.compose.ui.unit.Dp, val bottom: androidx.compose.ui.unit.Dp)
val LocalBarInsets = androidx.compose.runtime.staticCompositionLocalOf { BarInsets(24.dp, 24.dp) }

/** No Material ripple in the activity / slopes / hiking sheets and covers — tapping a row or button
 *  shouldn't flash a grey highlight (iOS has none; the rest of the app already turns it off). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
private val NoRipple get() = androidx.compose.material3.LocalRippleConfiguration provides null

/** Full-screen cover (the recorder, the full-screen piste map) — edge to edge, under the status and
 *  navigation bars, with content kept clear of them via LocalBarInsets. Drawn above the app in its
 *  own window (ScreenOverlay); a Dialog is only the fallback. iOS: fullScreenCover. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun FullScreenDialog(onDismissRequest: () -> Unit, content: @Composable () -> Unit) {
    val bars = WindowInsets.systemBars
    val density = androidx.compose.ui.platform.LocalDensity.current
    val insets = BarInsets(
        top = with(density) { bars.getTop(this).toDp() },
        bottom = with(density) { bars.getBottom(this).toDp() },
    )
    val shown = com.vasilisneo.trackstar.ui.components.ScreenOverlay {
        androidx.compose.runtime.CompositionLocalProvider(LocalBarInsets provides insets, NoRipple) {
            Box(Modifier.fillMaxSize()) { content() }
        }
    }
    if (shown) {
        androidx.activity.compose.BackHandler(onBack = onDismissRequest)
        return
    }
    Dialog(onDismissRequest = onDismissRequest, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        androidx.compose.runtime.CompositionLocalProvider(LocalBarInsets provides insets, NoRipple) {
            Box(Modifier.fillMaxSize()) { content() }
        }
    }
}

/** iOS-style page sheet (the same look as Home's Add widget gallery): slides up, leaves a sliver of
 *  the screen above it, rounded top corners, swipe down to dismiss. iOS: .sheet. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(onDismissRequest: () -> Unit, content: @Composable () -> Unit) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val bottom = with(density) { WindowInsets.systemBars.getBottom(this).toDp() }
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    com.vasilisneo.trackstar.ui.components.TrackstarBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Box(
            Modifier.fillMaxWidth().fillMaxHeight(0.93f)
                .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .trackstarBackground()
        ) {
            androidx.compose.runtime.CompositionLocalProvider(LocalBarInsets provides BarInsets(12.dp, bottom), NoRipple) { content() }
            // Grabber, like iOS sheets.
            Box(Modifier.align(Alignment.TopCenter).padding(top = 8.dp).width(36.dp).height(5.dp)
                .clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.3f)))
        }
    }
}

/** AppSheet's look, drawn in the app's own window (ScreenOverlay) instead of a sheet window, for
 *  content with a live map: a map is a SurfaceView, and in a separate sheet window it showed the
 *  screen underneath while the sheet moved. Scrolling or panning the map never moves this sheet —
 *  it closes from the grabber (drag down), the X, back, or a tap above it. iOS: .sheet. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun LockedSheet(onDismissRequest: () -> Unit, closeOnTapAbove: Boolean = true,
                content: @Composable (close: () -> Unit) -> Unit) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val bottom = with(density) { WindowInsets.systemBars.getBottom(this).toDp() }
    val scope = rememberCoroutineScope()
    val dismiss by androidx.compose.runtime.rememberUpdatedState(onDismissRequest)
    // 0 = off screen, 1 = open.
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    val dragY = remember { androidx.compose.animation.core.Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch { progress.animateTo(0f, androidx.compose.animation.core.tween(260)); dismiss() }
        }
    }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, androidx.compose.animation.core.tween(340, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    val shown = com.vasilisneo.trackstar.ui.components.ScreenOverlay {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            val sheetHeight = maxHeight * 0.93f
            val sheetPx = with(density) { sheetHeight.toPx() }
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { alpha = progress.value }
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        // closeOnTapAbove false: the tap is still caught (not passed to the app), just ignored.
                        indication = null, onClick = { if (closeOnTapAbove) close() })
            )
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(sheetHeight)
                    .offset { androidx.compose.ui.unit.IntOffset(0, ((1f - progress.value) * sheetPx + dragY.value).toInt()) }
                    .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                    .trackstarBackground()
            ) {
                androidx.compose.runtime.CompositionLocalProvider(LocalBarInsets provides BarInsets(12.dp, bottom), NoRipple) { content(close) }
                // Grabber — the only place a drag moves the sheet.
                Box(
                    Modifier.align(Alignment.TopCenter).width(140.dp).height(30.dp)
                        .draggable(
                            state = androidx.compose.foundation.gestures.rememberDraggableState { d ->
                                scope.launch { dragY.snapTo((dragY.value + d).coerceAtLeast(0f)) }
                            },
                            orientation = androidx.compose.foundation.gestures.Orientation.Vertical,
                            onDragStopped = { velocity ->
                                if (dragY.value > sheetPx * 0.25f || velocity > 1500f) close()
                                else dragY.animateTo(0f)
                            },
                        ),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(Modifier.padding(top = 8.dp).width(36.dp).height(5.dp)
                        .clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.3f)))
                }
            }
        }
    }
    if (shown) androidx.activity.compose.BackHandler(onBack = close)
    else AppSheet(onDismissRequest = onDismissRequest) { content(onDismissRequest) }
}

fun ActivityType.icon(): ImageVector = when (this) {
    ActivityType.Run -> Icons.AutoMirrored.Filled.DirectionsRun
    ActivityType.Walk -> Icons.AutoMirrored.Filled.DirectionsWalk
    ActivityType.Hike -> Icons.Filled.Hiking
    ActivityType.Ride -> Icons.AutoMirrored.Filled.DirectionsBike
    ActivityType.Ski -> Icons.Filled.DownhillSkiing
    ActivityType.Snowboard -> Icons.Filled.Snowboarding
    ActivityType.Row -> Icons.Filled.Rowing
    ActivityType.Elliptical -> Icons.Filled.NordicWalking
    ActivityType.Stairs -> Icons.Filled.Stairs
}

/** The type's figure on the machine, for Cardio. */
fun ActivityType.cardioIcon(): ImageVector = when (this) {
    ActivityType.Ride -> Icons.Filled.PedalBike
    else -> icon()
}

/** An activity's figure (on the machine when it was indoors). */
fun RecordedActivity.icon(): ImageVector = if (isIndoor) activityType.cardioIcon() else activityType.icon()

/** A muted dark style so the route / pistes stand out (Google Maps JSON style). */
const val DARK_MAP_STYLE = """[
 {"elementType":"geometry","stylers":[{"color":"#1d2533"}]},
 {"elementType":"labels.text.fill","stylers":[{"color":"#8a93a6"}]},
 {"elementType":"labels.text.stroke","stylers":[{"color":"#1d2533"}]},
 {"featureType":"poi","stylers":[{"visibility":"off"}]},
 {"featureType":"road","elementType":"geometry","stylers":[{"color":"#2e3a4f"}]},
 {"featureType":"road","elementType":"labels.icon","stylers":[{"visibility":"off"}]},
 {"featureType":"transit","stylers":[{"visibility":"off"}]},
 {"featureType":"water","elementType":"geometry","stylers":[{"color":"#0f1724"}]},
 {"featureType":"landscape.natural","elementType":"geometry","stylers":[{"color":"#212b3b"}]}
]"""

val darkMapProperties: MapProperties
    get() = MapProperties(mapStyleOptions = MapStyleOptions(DARK_MAP_STYLE))

/** Hikes: Google's terrain map (contour lines, shaded relief) instead of the flat dark style. */
val terrainMapProperties: MapProperties
    get() = MapProperties(mapType = com.google.maps.android.compose.MapType.TERRAIN)

/** Marked hiking trails as thin lines in their marking colour, inside a `GoogleMap { }`. */
@Composable
@com.google.maps.android.compose.GoogleMapComposable
fun TrailLines(trails: List<com.vasilisneo.trackstar.data.activity.Trail>, width: Float = 7f) {
    for (t in trails) for (line in t.lines) {
        if (line.isRoad) RoadLine(line.coordinates, width)
        else MapPolyline(points = line.coordinates, color = t.color.copy(alpha = 0.85f), width = width,
            jointType = com.google.android.gms.maps.model.JointType.ROUND,
            startCap = com.google.android.gms.maps.model.RoundCap(), endCap = com.google.android.gms.maps.model.RoundCap())
    }
}

/** A trail section along a main road with traffic: orange dashes, never the trail colour. */
@Composable
@com.google.maps.android.compose.GoogleMapComposable
fun RoadLine(points: List<LatLng>, width: Float, zIndex: Float = 0f) {
    MapPolyline(points = points, color = Color(0xFFFF9500), width = width, zIndex = zIndex,
        pattern = listOf(com.google.android.gms.maps.model.Dash(width * 2), com.google.android.gms.maps.model.Gap(width * 1.5f)))
}

fun boundsOf(points: List<LatLng>): LatLngBounds? {
    if (points.isEmpty()) return null
    val b = LatLngBounds.builder()
    points.forEach { b.include(it) }
    return b.build()
}

// MARK: - Home card

/** Full-width card: map backdrop, "Activity" + km this week; tap to record. Groups in the corner. */
@Composable
fun ActivityHomeCard(date: LocalDate, onRecord: () -> Unit, onGroups: (() -> Unit)? = null, modifier: Modifier = Modifier,
                     onLongPress: (() -> Unit)? = null, preview: Boolean = false, onRoutes: (() -> Unit)? = null) {
    val all by ActivityStore.activities.collectAsState()
    val loaded by ActivityStore.hasLoaded.collectAsState()
    // In Add widget only, when nothing's been recorded outdoors yet (slopes and machines have their own tiles).
    val intro = preview && loaded && all.none { !it.activityType.isSlope && !it.isIndoor }
    LaunchedEffect(Unit) { ActivityStore.refresh() }
    val center = all.firstOrNull()?.coordinates?.firstOrNull() ?: LatLng(35.17, 33.36)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(164.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(CardFill)
            // Long-press goes to the Home menu (Remove from Home) — a plain clickable would swallow it.
            .combinedClickable(onClick = onRecord, onLongClick = onLongPress)
            .padding(10.dp)
    ) {
        StaticMap(center = center, zoom = 13f, onClick = onRecord, onLongClick = onLongPress,
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)))
        Box(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(
            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Black.copy(alpha = 0.15f)))))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
            Box(modifier = Modifier.size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Route, contentDescription = null, tint = TrackstarAccent, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(8.dp))
            Column {
                Text("Activity", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                if (!intro) Text(trf("%s km this week", ActivityFormat.distance(ActivityStore.weekDistance(date, all))),
                    fontSize = 11.sp, color = Color.White.copy(alpha = 0.75f))
            }
        }
        if (intro) RecordTileIntro(
            "Record runs, walks and rides with GPS, and see your route, pace and splits.",
            com.vasilisneo.trackstar.ui.components.SampleSession.activity)
        else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)) {
            if (onRoutes != null) CornerButton(Icons.Filled.Route, tr("Routes"), onClick = onRoutes)
            if (onGroups != null) CornerButton(Icons.Filled.Groups, tr("Groups"), onClick = onGroups)
        }
    }
}

@Composable
fun CornerButton(icon: ImageVector, label: String, size: androidx.compose.ui.unit.Dp = 36.dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(size * 0.42f))
    }
}

/** A non-interactive lite-mode map (cheap bitmap), for card backdrops. Taps go to `onClick` — a lite
 *  map with no click listener opens the Google Maps app instead. */
@Composable
fun StaticMap(center: LatLng, zoom: Float, onClick: () -> Unit = {}, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null) {
    val camera = rememberCameraPositionState { position = CameraPosition.fromLatLngZoom(center, zoom) }
    LaunchedEffect(center) { camera.position = CameraPosition.fromLatLngZoom(center, zoom) }
    GoogleMap(
        modifier = modifier,
        cameraPositionState = camera,
        googleMapOptionsFactory = { GoogleMapOptions().liteMode(true) },
        properties = darkMapProperties,
        uiSettings = MapUiSettings(zoomControlsEnabled = false, mapToolbarEnabled = false, compassEnabled = false,
            myLocationButtonEnabled = false, scrollGesturesEnabled = false, zoomGesturesEnabled = false),
        onMapClick = { onClick() },
        onMapLongClick = { onClick() },
    )
    // A Compose layer on top takes the touches, so swipes scroll the page instead of being eaten by
    // the map view, and taps still open the recorder.
    Box(modifier.combinedClickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
        indication = null, onClick = onClick, onLongClick = onLongClick))
}

/** The selected day's activities, swipeable (pager) with page dots. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ActivityCarouselCard(activities: List<RecordedActivity>, onOpen: (RecordedActivity) -> Unit, modifier: Modifier = Modifier) {
    if (activities.isEmpty()) return
    val pager = rememberPagerState { activities.size }
    Column(modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardFill).padding(vertical = 14.dp)) {
        Text(if (activities.size == 1) "Activity" else "Activities", fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = 0.55f), modifier = Modifier.padding(horizontal = 18.dp))
        Spacer(Modifier.height(8.dp))
        HorizontalPager(state = pager) { page ->
            ActivityCarouselPage(activities[page], onOpen)
        }
        if (activities.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)) {
                activities.indices.forEach { i ->
                    Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White.copy(alpha = if (pager.currentPage == i) 0.6f else 0.2f)))
                }
            }
        }
    }
}

/** One activity in the carousel: name and start time, then distance / time / pace, then a large
 *  map of the route (iOS: ActivityCarouselCard.page(for:)). */
@Composable
internal fun ActivityCarouselPage(a: RecordedActivity, onOpen: (RecordedActivity) -> Unit) {
    val open = { onOpen(a) }
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = open)
            .padding(horizontal = 18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Icon(a.icon(), contentDescription = null, tint = TrackstarAccent, modifier = Modifier.size(17.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                RawText(a.displayTitle, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                RawText(java.time.Instant.ofEpochMilli(a.startedAt).atZone(java.time.ZoneId.systemDefault())
                    .format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT)),
                    fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
            }
            Spacer(Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color.White.copy(alpha = 0.3f),
                modifier = Modifier.size(20.dp))
        }
        Row(Modifier.fillMaxWidth()) {
            carouselStats(a).forEach { (value, unit, label) ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        RawText(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1,
                            modifier = Modifier.alignByBaseline())
                        if (unit.isNotEmpty()) RawText(" $unit", fontSize = 12.sp, fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.5f), maxLines = 1, modifier = Modifier.alignByBaseline())
                    }
                    Text(label, fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.07f)),
            contentAlignment = Alignment.Center) {
            when {
                a.isIndoor -> CardioBackdrop(Modifier.fillMaxSize(), type = a.activityType, icon = a.icon(), iconSize = 44.dp, beltHeight = 22.dp)
                a.coordinates.size > 1 -> com.vasilisneo.trackstar.ui.screens.main.community.RouteMap(a.coordinates, Modifier.fillMaxSize(), onClick = open)
                // No GPS route — same placeholder as iOS's location.slash.
                else -> Icon(Icons.Filled.LocationOff, contentDescription = null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(28.dp))
            }
        }
    }
}

/** Distance, time, and pace (runs / walks / hikes), speed (rides) or runs (slopes). */
private fun carouselStats(a: RecordedActivity): List<Triple<String, String, String>> = buildList {
    add(Triple(ActivityFormat.distance(a.distanceMeters), "km", "Distance"))
    add(Triple(ActivityFormat.duration(a.movingSeconds), "", "Time"))
    val slopes = a.slopes
    when {
        slopes != null -> add(Triple("${slopes.runCount}", "", "Runs"))
        a.activityType.usesPace -> add(Triple(ActivityFormat.pace(a.paceSecondsPerKm), "/km", "Avg pace"))
        else -> add(Triple(ActivityFormat.speed(a.speedKmh), "km/h", "Avg speed"))
    }
}

/** The route as a line on a tile (no map tiles — cheap for lists). */
@Composable
fun RouteSketch(points: List<LatLng>, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val lats = points.map { it.latitude }; val lngs = points.map { it.longitude }
        val minLat = lats.min(); val maxLat = lats.max(); val minLng = lngs.min(); val maxLng = lngs.max()
        val w = (maxLng - minLng).coerceAtLeast(1e-6); val h = (maxLat - minLat).coerceAtLeast(1e-6)
        val scale = minOf(size.width / w, size.height / h).toFloat()
        val ox = (size.width - (w * scale).toFloat()) / 2; val oy = (size.height - (h * scale).toFloat()) / 2
        val path = androidx.compose.ui.graphics.Path()
        points.forEachIndexed { i, p ->
            val x = ox + ((p.longitude - minLng) * scale).toFloat()
            val y = oy + ((maxLat - p.latitude) * scale).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, TrackstarAccent, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx(),
            cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

// MARK: - Recorder

/** Full-screen recorder. Asks for location (and notifications) first; the summary replaces it in place.
 *  `indoor`: Cardio — the machine `initialType` with no GPS (only the step counter is asked for). */
@Composable
fun ActivityRecorderDialog(initialType: ActivityType, onClose: () -> Unit, guide: com.vasilisneo.trackstar.data.activity.Trail? = null,
                           onMinimize: (() -> Unit)? = null, indoor: Boolean = false) {
    val context = LocalContext.current
    val snapshot by ActivityRecorder.snapshot.collectAsState()
    var finished by remember { mutableStateOf<RecordedActivity?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }
    // Saved or discarded from the watch (LiveMirror): its summary, or closed.
    val endedFromWatch = com.vasilisneo.trackstar.data.wear.LiveMirror.endedFromWatch
    LaunchedEffect(endedFromWatch) {
        val (_, activity) = endedFromWatch ?: return@LaunchedEffect
        com.vasilisneo.trackstar.data.wear.LiveMirror.endedFromWatch = null
        if (activity != null) finished = activity else onClose()
    }
    val prefs = remember { context.getSharedPreferences("trackstar_prefs", android.content.Context.MODE_PRIVATE) }

    fun granted(permission: String) = androidx.core.content.ContextCompat.checkSelfPermission(context, permission) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED
    // Indoors: whether the phone can count steps (it has the sensor, and physical activity is allowed).
    fun stepCounterUsable() = (context.getSystemService(android.content.Context.SENSOR_SERVICE) as? android.hardware.SensorManager)
        ?.getDefaultSensor(android.hardware.Sensor.TYPE_STEP_COUNTER) != null &&
        (Build.VERSION.SDK_INT < 29 || granted(Manifest.permission.ACTIVITY_RECOGNITION))
    var stepsUsable by remember { mutableStateOf(stepCounterUsable()) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        if (indoor) stepsUsable = stepCounterUsable()
        else if (granted(Manifest.permission.ACCESS_FINE_LOCATION)) ActivityRecorder.prepare(context, initialType)
        else permissionDenied = true
    }
    LaunchedEffect(Unit) {
        if (indoor) {
            ActivityRecorder.prepareIndoor(context, initialType)
            // Physical activity for the step sensor and (every machine) the "Recording" notification —
            // a health-type foreground service needs it; notifications to show it.
            val needed = buildList {
                if (Build.VERSION.SDK_INT >= 29) add(Manifest.permission.ACTIVITY_RECOGNITION)
                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            }.filterNot { granted(it) }
            if (needed.isNotEmpty()) permissionLauncher.launch(needed.toTypedArray())
            return@LaunchedEffect
        }
        // Location to record; notifications for the "Recording" banner; physical activity for the
        // step sensor (runs / walks / hikes count their steps; the type can still change after opening).
        val needed = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION); add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT >= 29) add(Manifest.permission.ACTIVITY_RECOGNITION)
        }.filterNot { granted(it) }
        if (granted(Manifest.permission.ACCESS_FINE_LOCATION)) ActivityRecorder.prepare(context, initialType)
        if (needed.isNotEmpty()) permissionLauncher.launch(needed.toTypedArray())
    }
    DisposableEffect(Unit) {
        onDispose { if (ActivityRecorder.snapshot.value.state == ActivityRecorder.State.Idle) ActivityRecorder.cancel() }
    }

    // Finish saves it straight away (and to Health Connect); the summary can delete it.
    val health = remember { HealthConnectManager(context) }
    val healthScope = rememberCoroutineScope()
    val hcLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { _ ->
        finished?.let { healthScope.launch { health.saveWorkout(it) } }
    }
    fun finish() {
        val done = ActivityRecorder.finish() ?: run { onClose(); return }
        val trace = ActivityRecorder.makeTrace()
        ActivityStore.save(done)
        // A drive left on the end, or a walk that became a run: offered on the activity.
        if (trace != null) healthScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            com.vasilisneo.trackstar.data.activity.ActivityAnalyzer.analyze(done, trace)?.let {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    com.vasilisneo.trackstar.data.activity.ActivitySuggestionStore.add(it)
                }
            }
        }
        if (health.isAvailable) healthScope.launch {
            if (health.hasWorkoutPermission()) health.saveWorkout(done) else hcLauncher.launch(health.workoutPermissions)
        }
        ActivityRecorder.cancel()
        finished = done
    }

    FullScreenDialog(onDismissRequest = {}) {
        val done = finished
        if (done != null) {
            ActivityDetailContent(
                activity = done, justFinished = true,
                onDelete = { ActivityStore.delete(done); onClose() }, onClose = onClose,
            )
        } else {
            RecorderContent(
                snapshot = snapshot, initialType = initialType, guide = guide,
                // A treadmill needs the step counter for its distance.
                permissionDenied = if (snapshot.isIndoor) snapshot.type.indoorDistanceFromSteps && !stepsUsable else permissionDenied,
                stepsUsable = stepsUsable,
                onMinimize = onMinimize,
                onClose = {
                    if (snapshot.state == ActivityRecorder.State.Idle) { ActivityRecorder.cancel(); onClose() } else confirmDiscard = true
                },
                onStart = {
                    prefs.edit().putString(when {
                        snapshot.isIndoor -> "cardioLastType"; snapshot.type.isSlope -> "slopesLastType"; else -> "activityLastType"
                    }, snapshot.type.raw).apply()
                    ActivityRecorder.start()
                },
                onFinish = { finish() },
            )
        }
        if (confirmDiscard) {
            AlertDialog(
                onDismissRequest = { confirmDiscard = false },
                containerColor = Color(0xFF1A1A26),
                title = { Text("Discard this activity?", color = Color.White) },
                text = { Text("Your route and stats will be lost.", color = Color.White.copy(alpha = 0.7f)) },
                confirmButton = { TextButton(onClick = { confirmDiscard = false; ActivityRecorder.cancel(); onClose() }) { Text("Discard", color = Color(0xFFFF453A)) } },
                dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep Recording", color = Color.White) } },
            )
        }
    }
}

@Composable
private fun RecorderContent(
    snapshot: ActivityRecorder.Snapshot, initialType: ActivityType, permissionDenied: Boolean,
    guide: com.vasilisneo.trackstar.data.activity.Trail? = null,
    stepsUsable: Boolean = true,
    onMinimize: (() -> Unit)? = null,
    onClose: () -> Unit, onStart: () -> Unit, onFinish: () -> Unit,
) {
    val indoor = snapshot.isIndoor
    val camera = rememberCameraPositionState { position = CameraPosition.fromLatLngZoom(LatLng(35.17, 33.36), 15f) }
    var follow by remember { mutableStateOf(true) }
    // Live sharing with my groups (remembered across recordings, like iOS's liveShareEnabled).
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("trackstar_prefs", android.content.Context.MODE_PRIVATE) }
    var shareLive by remember { mutableStateOf(prefs.getBoolean("liveShareEnabled", false)) }
    val groups by com.vasilisneo.trackstar.data.activity.GroupStore.groups.collectAsState()
    val liveMembers by com.vasilisneo.trackstar.data.activity.GroupStore.liveMembers.collectAsState()
    val memberNames by com.vasilisneo.trackstar.data.activity.GroupStore.memberNames.collectAsState()
    LaunchedEffect(Unit) { com.vasilisneo.trackstar.data.activity.GroupStore.refresh() }
    LiveShareLoop(shareLive && groups.isNotEmpty() && !indoor, snapshot.state)
    var pistes by remember { mutableStateOf<List<com.vasilisneo.trackstar.data.activity.Piste>>(emptyList()) }
    val hasFix = snapshot.lastLocation != null
    var trails by remember { mutableStateOf<List<com.vasilisneo.trackstar.data.activity.Trail>>(emptyList()) }
    val isHike = snapshot.type == ActivityType.Hike
    LaunchedEffect(snapshot.type.isSlope, isHike, hasFix) {
        val here = snapshot.lastLocation
        if (snapshot.type.isSlope && here != null && pistes.isEmpty()) {
            pistes = com.vasilisneo.trackstar.data.activity.PisteMapStore.pistesAround(here) ?: emptyList()
        }
        if (isHike && here != null && trails.isEmpty()) {
            trails = com.vasilisneo.trackstar.data.activity.TrailMapStore.trailsAround(here)
        }
    }
    LaunchedEffect(snapshot.lastLocation, follow) {
        val here = snapshot.lastLocation ?: return@LaunchedEffect
        if (follow) camera.animate(CameraUpdateFactory.newLatLngZoom(here, maxOf(camera.position.zoom, 15f)), 600)
    }
    // Panning the map stops following (the recenter button brings it back).
    LaunchedEffect(camera.isMoving, camera.cameraMoveStartedReason) {
        if (camera.isMoving && camera.cameraMoveStartedReason == com.google.maps.android.compose.CameraMoveStartedReason.GESTURE) follow = false
    }
    val compass = if (indoor) null else rememberCompass()
    // Once recording, the card can be dragged down to a slim bar (and back up) for more map.
    var panelCollapsed by remember { mutableStateOf(false) }
    val canCollapse = snapshot.state != ActivityRecorder.State.Idle
    val collapsed = panelCollapsed && canCollapse
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (indoor) IndoorRecorderBackdrop(snapshot)
        else GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = camera,
            properties = if (isHike) terrainMapProperties else darkMapProperties,
            uiSettings = MapUiSettings(zoomControlsEnabled = false, myLocationButtonEnabled = false, mapToolbarEnabled = false),
            onMapClick = { follow = false },
        ) {
            // Me: a white disc with an arrow the way I'm heading (a dot until there's a heading).
            snapshot.lastLocation?.let { here -> HeadingPuck(here, snapshot.course ?: compass) }
            val showPistes = snapshot.type.isSlope && pistes.isNotEmpty()
            if (showPistes) PisteLines(pistes)
            if (isHike) TrailLines(trails)
            // The trail picked in the trail browser, on top with a white casing.
            guide?.lines?.forEach { line ->
                MapPolyline(points = line.coordinates, color = Color.White, width = 16f, zIndex = 1f)
                if (line.isRoad) RoadLine(line.coordinates, 10f, zIndex = 2f)
                else MapPolyline(points = line.coordinates, color = guide.color, width = 10f, zIndex = 2f)
            }
            if (shareLive) LiveMemberMarkers(liveMembers,
                initials = { id -> (memberNames[id] ?: "?").split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }.uppercase() },
                name = { id -> memberNames[id] ?: "" })
            if (snapshot.route.size > 1) MapPolyline(points = snapshot.route,
                color = if (showPistes) Color.White.copy(alpha = 0.95f) else TrackstarAccent, width = if (showPistes) 7f else 14f)
        }
        if ((snapshot.type.isSlope && pistes.isNotEmpty()) || (isHike && trails.isNotEmpty())) OsmAttribution(Modifier.align(Alignment.CenterEnd))
        // Top bar: close, GPS badge, recenter.
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = LocalBarInsets.current.top).padding(horizontal = 16.dp, vertical = 10.dp)) {
            // Minimise while recording — it keeps going, with a live card on Home.
            if (onMinimize != null && (snapshot.state == ActivityRecorder.State.Recording || snapshot.state == ActivityRecorder.State.Paused)) {
                RoundButton(Icons.Filled.KeyboardArrowDown, tr("Minimise"), onMinimize)
                Spacer(Modifier.width(10.dp))
            }
            RoundButton(Icons.Filled.Close, tr("Close"), onClose)
            Spacer(Modifier.weight(1f))
            if (indoor) IndoorBadge(snapshot, stepsUsable)
            else {
            val (dot, label) = when {
                permissionDenied -> Color(0xFFFF453A) to "Location off"
                snapshot.hasGoodSignal -> Color(0xFF30D158) to "GPS ready"
                else -> Color(0xFFFF9F0A) to "Finding GPS…"
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
                Spacer(Modifier.width(6.dp))
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
            Spacer(Modifier.width(10.dp))
            if (groups.isNotEmpty()) {
                // Share live with my groups: green while on.
                Box(Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).clickable {
                    shareLive = !shareLive
                    prefs.edit().putBoolean("liveShareEnabled", shareLive).apply()
                }, contentAlignment = Alignment.Center) {
                    Icon(if (shareLive) Icons.Filled.Groups else Icons.Filled.GroupOff,
                        contentDescription = tr(if (shareLive) "Sharing live with your groups" else "Not sharing live"),
                        tint = if (shareLive) Color(0xFF30D158) else Color.White.copy(alpha = 0.75f), modifier = Modifier.size(20.dp))
                }
            }
            }
        }
        // Bottom panel, with the recenter button just above it, where a thumb reaches it.
        val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
        val panelDrag = remember { androidx.compose.animation.core.Animatable(0f) }
        val panelScope = rememberCoroutineScope()
        fun setCollapsed(value: Boolean) {
            if (value != panelCollapsed) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            panelCollapsed = value
            panelScope.launch { panelDrag.animateTo(0f, androidx.compose.animation.core.spring(0.75f)) }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .offset { androidx.compose.ui.unit.IntOffset(0, panelDrag.value.toInt()) }) {
        if (!indoor) Box(Modifier.align(Alignment.End).padding(end = 16.dp, bottom = 14.dp).size(44.dp).clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f)).clickable { follow = true }, contentAlignment = Alignment.Center) {
            Icon(if (follow) Icons.Filled.MyLocation else Icons.Filled.LocationSearching, tr("Recenter"), tint = Color.White,
                modifier = Modifier.size(18.dp))
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Color(0xFF12121C))
                .then(if (canCollapse) Modifier.pointerInput(collapsed) {
                    // Follows the finger towards the other state, resists the other way; snaps on release.
                    var total = 0f
                    detectVerticalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = { setCollapsed(if (collapsed) total > -50f else total > 50f) },
                        onDragCancel = { setCollapsed(collapsed) },
                    ) { change, dy ->
                        change.consume()
                        total += dy
                        val shown = if (collapsed) (if (total < 0) total * 0.45f else total * 0.12f)
                            else (if (total > 0) total else total * 0.12f)
                        panelScope.launch { panelDrag.snapTo(shown) }
                    }
                } else Modifier)
                .padding(bottom = LocalBarInsets.current.bottom)
                .padding(horizontal = 20.dp).padding(top = if (canCollapse) 8.dp else 22.dp, bottom = if (collapsed) 12.dp else 24.dp)
        ) {
            if (canCollapse) Box(Modifier.fillMaxWidth().clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null,
            ) { setCollapsed(!panelCollapsed) }.padding(bottom = if (collapsed) 2.dp else 0.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(36.dp, 5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f)))
            }
            if (collapsed) CompactPanel(snapshot, onFinish) else {
            // Cardio's machine was picked from the list before the recorder opened.
            if (snapshot.state == ActivityRecorder.State.Idle && !indoor) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    // Hikes start from the Hiking card, so the Activity card offers Run · Walk · Ride.
                    val everyday = if (initialType == ActivityType.Hike) ActivityType.everyday else ActivityType.everyday - ActivityType.Hike
                    (if (initialType.isSlope) ActivityType.slopes else everyday).forEach { t ->
                        val selected = snapshot.type == t
                        // Icon over label so four types (Run · Walk · Hike · Ride) fit, in Greek too.
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                                .background(if (selected) TrackstarAccent.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.08f))
                                .clickable { ActivityRecorder.setType(t) }.padding(vertical = 8.dp, horizontal = 4.dp)
                        ) {
                            Icon(t.icon(), null, tint = if (selected) Color.White else Color.White.copy(alpha = 0.55f), modifier = Modifier.size(17.dp))
                            Text(t.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (selected) Color.White else Color.White.copy(alpha = 0.55f),
                                maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            when {
                snapshot.type.isSlope -> SlopeLiveStats(snapshot)
                indoor && !snapshot.type.indoorDistanceFromSteps -> MachineLiveStats(snapshot)
                else -> EverydayLiveStats(snapshot)
            }
            if (snapshot.recovered && snapshot.state == ActivityRecorder.State.Paused) {
                Text("Recovered after the app closed. Resume or finish.", fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.6f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            Controls(snapshot, permissionDenied, onStart, onFinish)
            }
        }
        }
    }
}

/** The slim bar: the three numbers that matter and the pause / resume / finish buttons. */
@Composable
private fun CompactPanel(s: ActivityRecorder.Snapshot, onFinish: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        when {
            s.type.isSlope -> {
                CompactMetric("${if (s.state == ActivityRecorder.State.Recording) s.currentSpeedKmh.toInt() else 0}", "km/h")
                CompactMetric(ActivityFormat.duration(s.movingSeconds), "Time")
                CompactMetric("${s.slopeRuns}", "Runs")
            }
            s.isIndoor && !s.type.indoorDistanceFromSteps -> {
                CompactMetric(ActivityFormat.duration(s.movingSeconds), "Time")
                if (s.type.indoorCountsSteps) CompactMetric(ActivityFormat.steps(s.steps), "Steps")
            }
            else -> {
                CompactMetric(ActivityFormat.distance(s.distanceMeters), "km")
                CompactMetric(ActivityFormat.duration(s.movingSeconds), "Time")
                when {
                    s.type == ActivityType.Hike -> CompactMetric("${s.elevationGainMeters.toInt()} m", "Climbed")
                    s.type.usesPace -> CompactMetric(ActivityFormat.pace(s.currentPaceSecondsPerKm), "Pace /km")
                    else -> CompactMetric(ActivityFormat.speed(s.currentSpeedKmh), "km/h")
                }
            }
        }
        if (s.state == ActivityRecorder.State.Recording) {
            Box(Modifier.size(50.dp).clip(CircleShape).background(Color.White).clickable { ActivityRecorder.pause() }, contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Pause, tr("Pause"), tint = Color.Black, modifier = Modifier.size(22.dp))
            }
        } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(50.dp).clip(CircleShape).background(TrackstarAccent).clickable { ActivityRecorder.resume() }, contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, tr("Resume"), tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Box(Modifier.size(50.dp).clip(CircleShape).background(Color(0xFFFF453A).copy(alpha = 0.85f)).clickable(onClick = onFinish),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Stop, tr("Finish"), tint = Color.White, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.CompactMetric(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp), modifier = Modifier.weight(1f)) {
        RawText(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.45f), maxLines = 1)
    }
}

/** The compass heading (degrees from north) while the recorder is open; null without the sensor. */
@Composable
private fun rememberCompass(): Float? {
    val context = LocalContext.current
    var heading by remember { mutableStateOf<Float?>(null) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        val sm = context.getSystemService(android.content.Context.SENSOR_SERVICE) as? android.hardware.SensorManager
        val sensor = sm?.getDefaultSensor(android.hardware.Sensor.TYPE_ROTATION_VECTOR)
        val matrix = FloatArray(9); val angles = FloatArray(3)
        val listener = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(event: android.hardware.SensorEvent) {
                android.hardware.SensorManager.getRotationMatrixFromVector(matrix, event.values)
                android.hardware.SensorManager.getOrientation(matrix, angles)
                val deg = ((Math.toDegrees(angles[0].toDouble()) + 360) % 360).toFloat()
                // Only when it turns a little, so the map isn't redrawn for every jitter.
                val last = heading
                if (last == null || abs(((deg - last + 540) % 360) - 180) > 3) heading = deg
            }
            override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) {}
        }
        if (sensor != null) sm.registerListener(listener, sensor, android.hardware.SensorManager.SENSOR_DELAY_UI)
        onDispose { sm?.unregisterListener(listener) }
    }
    return heading
}

/** Shown over a map until it has drawn (the dark style's land colour), instead of a blank flash. */
internal val MapCover = Color(0xFF1D2533)

/** The route's start (green) and finish (white) dots, ringed in black — iOS's map image does the same. */
@Composable
@com.google.maps.android.compose.GoogleMapComposable
fun RouteEnds(route: List<LatLng>) {
    if (route.size < 2) return
    listOf(route.first() to Color(0xFF34C759), route.last() to Color.White).forEachIndexed { i, (point, color) ->
        val state = com.google.maps.android.compose.rememberMarkerState(key = "route-end-$i-${point.latitude},${point.longitude}", position = point)
        com.google.maps.android.compose.MarkerComposable(i, point, state = state, anchor = androidx.compose.ui.geometry.Offset(0.5f, 0.5f),
            zIndex = 4f + i) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).padding(2.dp).clip(CircleShape).background(color))
        }
    }
}

/** My position on the recording map: a small white disc with an arrow the way I'm heading (a dot
 *  until there's a heading). Flat, so it turns with the map. */
@Composable
@com.google.maps.android.compose.GoogleMapComposable
private fun HeadingPuck(here: LatLng, direction: Float?) {
    val state = com.google.maps.android.compose.rememberMarkerState(key = "me", position = here)
    LaunchedEffect(here) { state.position = here }
    val hasDirection = direction != null
    com.google.maps.android.compose.MarkerComposable(hasDirection, state = state, flat = true, rotation = direction ?: 0f,
        anchor = androidx.compose.ui.geometry.Offset(0.5f, 0.5f), zIndex = 5f) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            if (hasDirection) Icon(Icons.Filled.Navigation, null, tint = TrackstarAccent, modifier = Modifier.size(15.dp))
            else Box(Modifier.size(12.dp).clip(CircleShape).background(TrackstarAccent))
        }
    }
}

@Composable
private fun EverydayLiveStats(s: ActivityRecorder.Snapshot) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(ActivityFormat.distance(s.distanceMeters), fontSize = 60.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text("Kilometers", fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
    }
    Row(modifier = Modifier.fillMaxWidth()) {
        Metric(ActivityFormat.duration(s.movingSeconds), "Time", Modifier.weight(1f))
        if (s.type == ActivityType.Hike) {
            // On a hike the climb matters more than pace.
            Metric("${s.elevationGainMeters.toInt()} m", "Climbed", Modifier.weight(1f))
            Metric(s.currentAltitude?.let { "${it.toInt()} m" } ?: "–", "Altitude", Modifier.weight(1f))
        } else {
            if (s.type.usesPace) Metric(ActivityFormat.pace(s.currentPaceSecondsPerKm), "Pace /km", Modifier.weight(1f))
            else Metric(ActivityFormat.speed(s.currentSpeedKmh), "km/h", Modifier.weight(1f))
            if (s.isIndoor) Metric(ActivityFormat.steps(s.steps), "Steps", Modifier.weight(1f))
            else Metric("${s.elevationGainMeters.toInt()} m", "Elevation", Modifier.weight(1f))
        }
    }
}

/** Bike, rower, elliptical, stairs: no live distance — time leads, with steps where they count. */
@Composable
private fun MachineLiveStats(s: ActivityRecorder.Snapshot) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(ActivityFormat.duration(s.movingSeconds), fontSize = 60.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text("Time", fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
    }
    if (s.type.indoorCountsSteps) Row(modifier = Modifier.fillMaxWidth()) {
        Metric(ActivityFormat.steps(s.steps), "Steps", Modifier.weight(1f))
        Metric(s.cadence?.let { String.format(java.util.Locale.US, "%.0f", it) } ?: "–", "Cadence", Modifier.weight(1f))
    }
}

@Composable
private fun SlopeLiveStats(s: ActivityRecorder.Snapshot) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${if (s.state == ActivityRecorder.State.Recording) s.currentSpeedKmh.toInt() else 0}", fontSize = 60.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.width(4.dp))
            Text("km/h", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.5f), modifier = Modifier.padding(bottom = 12.dp))
        }
        if (s.state != ActivityRecorder.State.Idle) {
            val (label, color) = when {
                s.state == ActivityRecorder.State.Paused -> "Paused" to Color.White.copy(alpha = 0.5f)
                s.slopePhase == SlopeAnalyzer.Phase.Skiing -> (if (s.type == ActivityType.Snowboard) "Riding" else "Skiing") to Color(0xFF30D158)
                s.slopePhase == SlopeAnalyzer.Phase.OnLift -> "On lift" to Color(0xFF64D2FF)
                else -> "Waiting" to Color(0xFFFF9F0A)
            }
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = color,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.15f)).padding(horizontal = 12.dp, vertical = 6.dp))
        }
    }
    Row(modifier = Modifier.fillMaxWidth()) {
        Metric(ActivityFormat.duration(s.movingSeconds), "Time", Modifier.weight(1f))
        Metric("${s.slopeRuns}", "Runs", Modifier.weight(1f))
        Metric("${s.slopeVerticalMeters.toInt()} m", "Vertical", Modifier.weight(1f))
        Metric("${s.slopeTopSpeedKmh.toInt()}", "Top km/h", Modifier.weight(1f))
    }
}

@Composable
private fun Metric(value: String, label: String, modifier: Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Text(value, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
        Text(label, fontSize = 12.sp, color = Color.White.copy(alpha = 0.45f), maxLines = 1)
    }
}

@Composable
private fun Controls(s: ActivityRecorder.Snapshot, permissionDenied: Boolean, onStart: () -> Unit, onFinish: () -> Unit) {
    when (s.state) {
        ActivityRecorder.State.Idle -> Box(
            modifier = Modifier.size(92.dp).clip(CircleShape)
                .background(if (permissionDenied) Color.White.copy(alpha = 0.15f) else TrackstarAccent)
                .clickable(enabled = !permissionDenied, onClick = onStart),
            contentAlignment = Alignment.Center
        ) { Text("Start", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White) }
        ActivityRecorder.State.Recording -> Box(
            modifier = Modifier.size(92.dp).clip(CircleShape).background(Color.White).clickable { ActivityRecorder.pause() },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.Pause, contentDescription = tr("Pause"), tint = Color.Black, modifier = Modifier.size(34.dp)) }
        else -> Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            CircleAction(Icons.Filled.PlayArrow, "Resume", TrackstarAccent) { ActivityRecorder.resume() }
            CircleAction(Icons.Filled.Stop, "Finish", Color(0xFFFF453A).copy(alpha = 0.85f), onFinish)
        }
    }
}

@Composable
private fun CircleAction(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(78.dp).clip(CircleShape).background(color).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = tr(label), tint = Color.White, modifier = Modifier.size(30.dp))
        }
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.7f))
    }
}

@Composable
fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

// MARK: - Detail / summary

/** A saved activity's detail, as a full-screen dialog. */
@Composable
fun ActivityDetailDialog(activity: RecordedActivity, onClose: () -> Unit) {
    LockedSheet(onDismissRequest = onClose) { close ->
        ActivityDetailContent(activity = activity, onDelete = { ActivityStore.delete(activity); close() }, onClose = close)
    }
}

@Composable
fun ActivityDetailContent(
    activity: RecordedActivity,
    /** Opened by Finish: asks to share it with a community while it's fresh. */
    justFinished: Boolean = false,
    onDelete: (() -> Unit)? = null, onClose: (() -> Unit)? = null,
    mapOverlay: (@Composable (CameraPositionState) -> Unit)? = null,
) {
    // The activity as it is now: renamed, the distance corrected (Cardio), a drive cut off or split.
    var shown by remember(activity.clientId) { mutableStateOf(activity) }
    var confirmDelete by remember { mutableStateOf(false) }
    // Drawing the share image (the share button shows a loading circle meanwhile).
    var preparingShare by remember { mutableStateOf(false) }
    /** The share-image screen (Map or Photo look) and its already-drawn Map card. */
    var sharingImage by remember { mutableStateOf(false) }
    var shareMapCard by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    // Share → post it to a community, or the image.
    var shareChoice by remember { mutableStateOf(false) }
    val communityOn by com.vasilisneo.trackstar.data.community.CommunitySwitch.enabled.collectAsState()
    var posting by remember { mutableStateOf(false) }
    val communityGate = remember { com.vasilisneo.trackstar.ui.screens.main.community.GuidelinesGate() }
    // Steps from Health Connect during a run / walk / hike (null until loaded, or when there are none).
    var steps by remember { mutableStateOf<Int?>(null) }
    var googleMap by remember { mutableStateOf<com.google.android.gms.maps.GoogleMap?>(null) }
    // Until the map has drawn its first frame. On a phone the map draws behind the sheet's window,
    // so before then it shows whatever is under the sheet (Home) — a dark cover hides that.
    var mapDrawn by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val iconPainter = androidx.compose.ui.graphics.vector.rememberVectorPainter(shown.icon())
    val route = remember(shown.polyline) { shown.coordinates }
    var pistes by remember { mutableStateOf<List<com.vasilisneo.trackstar.data.activity.Piste>>(emptyList()) }
    var runPistes by remember { mutableStateOf<Map<Int, com.vasilisneo.trackstar.data.activity.Piste>>(emptyMap()) }
    var convention by remember { mutableStateOf<String?>(null) }
    var trails by remember { mutableStateOf<List<com.vasilisneo.trackstar.data.activity.Trail>>(emptyList()) }
    val isHike = shown.activityType == ActivityType.Hike
    val indoor = shown.isIndoor
    var adjustingDistance by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var promptClosed by remember { mutableStateOf(false) }
    // A drive to cut off or a walk / run to split — only on your own activity, outdoors.
    val suggestions by com.vasilisneo.trackstar.data.activity.ActivitySuggestionStore.byClientId.collectAsState()
    val suggestion = if (onDelete == null || shown.isIndoor) null
        else (suggestions[shown.clientId] ?: com.vasilisneo.trackstar.data.activity.ActivitySuggestionStore.suggestion(shown.clientId))
            ?.takeIf { it.trace.points.size == route.size }
    var splitDone by remember { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(shown.clientId) {
        if (indoor) return@LaunchedEffect
        if (isHike) { trails = com.vasilisneo.trackstar.data.activity.TrailMapStore.trailsCovering(route); return@LaunchedEffect }
        val slopes = shown.slopes ?: return@LaunchedEffect
        if (route.isEmpty()) return@LaunchedEffect
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            com.vasilisneo.trackstar.data.activity.SkiResortCatalog.load(context)
            convention = com.vasilisneo.trackstar.data.activity.SkiResortCatalog.resortNear(route.first())?.convention
        }
        val loaded = com.vasilisneo.trackstar.data.activity.PisteMapStore.pistesCovering(route)
        runPistes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            buildMap {
                slopes.runs.forEachIndexed { i, run ->
                    val lo = maxOf(0, run.startIndex); val hi = minOf(route.size - 1, run.endIndex)
                    if (hi > lo) com.vasilisneo.trackstar.data.activity.PisteMatcher.piste(route.subList(lo, hi + 1), loaded)?.let { put(i, it) }
                }
            }
        }
        pistes = loaded
    }
    LaunchedEffect(shown.clientId, shown.startedAt, shown.endedAt) {
        if (!shown.activityType.countsSteps) return@LaunchedEffect
        ActivityShare.debugSteps?.let { steps = it; return@LaunchedEffect }
        // Counted during the recording; older activities (or no step sensor) fall back to Health Connect.
        shown.steps?.let { steps = it; return@LaunchedEffect }
        steps = com.vasilisneo.trackstar.data.health.HealthConnectManager(context)
            .steps(Instant.ofEpochMilli(shown.startedAt), Instant.ofEpochMilli(shown.endedAt))
    }
    val share: () -> Unit = {
        if (!preparingShare) {
            preparingShare = true
            scope.launch {
                runCatching {
                    // The Map look is drawn here (it needs the detail screen's map), then the share-image
                    // screen opens to pick Map or Photo.
                    val map = ActivityShare.mapSnapshot(googleMap, shown)
                    shareMapCard = ActivityShare.image(context, shown, map, iconPainter, steps,
                        com.vasilisneo.trackstar.data.billing.BillingManager.currentPlan.value)
                    sharingImage = true
                }
                preparingShare = false
            }
        }
    }
    if (posting) com.vasilisneo.trackstar.ui.screens.main.community.PostComposerSheet(null,
        com.vasilisneo.trackstar.ui.screens.main.community.shareableActivity(shown), communityGate) { posting = false }
    com.vasilisneo.trackstar.ui.screens.main.community.GuidelinesHost(communityGate)
    val camera = rememberCameraPositionState()
    Box(modifier = Modifier.fillMaxSize().trackstarBackground()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 76.dp, bottom = 40.dp + LocalBarInsets.current.bottom),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.padding(top = LocalBarInsets.current.top)
        ) {
            // A machine session: the Cardio card's look in place of the map.
            if (indoor) item {
                Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(24.dp))) {
                    CardioBackdrop(Modifier.fillMaxSize(), type = shown.activityType, icon = shown.icon(), iconSize = 120.dp, beltHeight = 40.dp)
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
                        Box(Modifier.size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Favorite, null, tint = TrackstarAccent, modifier = Modifier.size(15.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(shown.activityType.machineName, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            } else item {
                Box(modifier = Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(24.dp))) {
                    GoogleMap(
                        modifier = Modifier.fillMaxSize(), cameraPositionState = camera,
                        properties = if (isHike) terrainMapProperties else darkMapProperties,
                        uiSettings = MapUiSettings(zoomControlsEnabled = false, mapToolbarEnabled = false, myLocationButtonEnabled = false),
                        onMapLoaded = {
                            // No GPS route (e.g. recorded indoors): show where the phone is rather than
                            // the map's default 0,0 off Africa.
                            boundsOf(route)?.let { camera.move(CameraUpdateFactory.newLatLngBounds(it, 80)) }
                                ?: (ActivityRecorder.snapshot.value.lastLocation ?: LatLng(35.17, 33.36)).let {
                                    camera.move(CameraUpdateFactory.newLatLngZoom(it, 15f))
                                }
                            scope.launch { kotlinx.coroutines.delay(150); mapDrawn = true }
                        },
                    ) {
                        @OptIn(com.google.maps.android.compose.MapsComposeExperimentalApi::class)
                        com.google.maps.android.compose.MapEffect(Unit) { googleMap = it }
                        if (pistes.isNotEmpty()) PisteLines(pistes, width = 14f, convention = convention)
                        if (trails.isNotEmpty()) TrailLines(trails)
                        // White casing so a hike's route stands out over terrain and trails.
                        if (isHike && route.size > 1) MapPolyline(points = route, color = Color.White, width = 18f, zIndex = 1f)
                        if (route.size > 1) MapPolyline(points = route, color = if (pistes.isEmpty()) TrackstarAccent else Color.White.copy(alpha = 0.95f),
                            width = if (pistes.isEmpty()) 12f else 6f, zIndex = 2f)
                        RouteEnds(route)
                        // The part a suggestion would cut off (orange) or split off (blue).
                        suggestion?.cutIndex?.takeIf { it in 0 until route.size - 1 }?.let { h ->
                            MapPolyline(points = route.subList(h, route.size), color = if (suggestion.isDrive) SuggestOrange else SuggestCyan,
                                width = 14f, zIndex = 3f)
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(!mapDrawn, enter = androidx.compose.animation.EnterTransition.None,
                        exit = androidx.compose.animation.fadeOut(), modifier = Modifier.matchParentSize()) {
                        Box(Modifier.fillMaxSize().background(MapCover))
                    }
                    if (pistes.isNotEmpty() || trails.isNotEmpty()) OsmAttribution(Modifier.align(Alignment.BottomEnd))
                    mapOverlay?.invoke(camera)
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    // Tap the name (saved activities) to rename it.
                    val canRename = onDelete != null
                    Row(verticalAlignment = Alignment.CenterVertically,
                        modifier = if (canRename) Modifier.clip(RoundedCornerShape(8.dp)).clickable { renaming = true } else Modifier) {
                        Icon(shown.icon(), null, tint = TrackstarAccent, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        RawText(shown.displayTitle, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White,
                            modifier = Modifier.weight(1f, fill = false))
                        if (canRename) {
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Filled.Edit, tr("Rename"), tint = Color.White.copy(alpha = 0.4f), modifier = Modifier.size(17.dp))
                        }
                    }
                    Text(ActivityFormat.dayAndTimes(shown), fontSize = 14.sp, color = Color.White.copy(alpha = 0.5f))
                }
            }
            suggestion?.let { sug ->
                item(key = "suggestion") {
                    SuggestionCard(sug, onApply = {
                        val old = shown
                        val health = com.vasilisneo.trackstar.data.health.HealthConnectManager(context)
                        val editor = com.vasilisneo.trackstar.data.activity.ActivityEditor
                        if (sug.isDrive) {
                            val kept = editor.trimmed(old, sug.trace, sug.cutIndex)
                            ActivityStore.save(kept)
                            scope.launch { health.replaceWorkout(old, listOf(kept)) }
                            shown = kept
                        } else {
                            val (a, b) = editor.split(old, sug.trace, sug.cutIndex, ActivityType.of(sug.firstType),
                                ActivityType.of(sug.secondType ?: "run"))
                            ActivityStore.save(a)
                            ActivityStore.save(b)
                            scope.launch { health.replaceWorkout(old, listOf(a, b)) }
                            shown = a
                            splitDone = true
                        }
                        com.vasilisneo.trackstar.data.activity.ActivitySuggestionStore.remove(sug.clientId)
                        steps = null
                    }, onKeep = { com.vasilisneo.trackstar.data.activity.ActivitySuggestionStore.remove(sug.clientId) })
                }
            }
            if (splitDone) item(key = "splitDone") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CheckCircle, null, tint = Color(0xFF34C759), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Split in two — the other part is in your activities.", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF34C759))
                }
            }
            val slopes = shown.slopes
            if (indoor) {
                // No distance on a bike / rower (or an elliptical / stairs) until it's added from the machine.
                val hasDistance = shown.distanceMeters >= 1
                item {
                    TileGrid(buildList {
                        if (hasDistance) add(Triple(ActivityFormat.distance(shown.distanceMeters), "km", "Distance"))
                        add(Triple(ActivityFormat.duration(shown.movingSeconds), null, "Moving time"))
                        if (hasDistance) add(if (shown.activityType.usesPace) Triple(ActivityFormat.pace(shown.paceSecondsPerKm), "/km", "Avg pace")
                            else Triple(ActivityFormat.speed(shown.speedKmh), "km/h", "Avg speed"))
                        addAll(stepTiles(steps, shown.movingSeconds))
                    })
                }
                if (onDelete != null) item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.07f))
                            .clickable { adjustingDistance = true }.padding(14.dp),
                    ) {
                        Icon(Icons.Filled.Straighten, null, tint = TrackstarAccent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(when {
                                !hasDistance -> "Add the distance from the machine"
                                shown.activityType.indoorDistanceFromSteps -> "Treadmill shows a different distance?"
                                else -> "Machine shows a different distance?"
                            }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            Text("Tap to enter it", fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.size(18.dp))
                    }
                }
                if (justFinished && !promptClosed && communityOn) item { FinishPrompt(onShare = { promptClosed = true; communityGate.require { posting = true } },
                    onClose = { promptClosed = true }) }
                if (shown.splits.orEmpty().isNotEmpty()) item { SplitsSection(shown) }
            } else if (slopes != null) {
                item {
                    TileGrid(listOf(
                        Triple("${slopes.runCount}", null, "Runs"),
                        Triple("${slopes.verticalMeters.toInt()}", "m", "Vertical"),
                        Triple("${slopes.topSpeedKmh.toInt()}", "km/h", "Top speed"),
                        Triple(ActivityFormat.distance(shown.distanceMeters), "km", "Downhill distance"),
                        Triple(ActivityFormat.duration(shown.movingSeconds), null, "Time"),
                        Triple(ActivityFormat.duration(slopes.liftSeconds), null, "On lifts"),
                    ))
                }
                if (justFinished && !promptClosed && communityOn) item { FinishPrompt(onShare = { promptClosed = true; communityGate.require { posting = true } },
                    onClose = { promptClosed = true }) }
                if (slopes.runs.isNotEmpty()) item { SlopeRunsSection(shown, runPistes, convention) }
            } else if (shown.activityType == ActivityType.Hike) {
                // Hikes lead with the climb: up, down and the highest point, then pace.
                item {
                    TileGrid(buildList {
                        add(Triple(ActivityFormat.distance(shown.distanceMeters), "km", "Distance"))
                        add(Triple(ActivityFormat.duration(shown.movingSeconds), null, "Moving time"))
                        add(Triple("${shown.elevationGainMeters.toInt()}", "m", "Ascent"))
                        shown.elevationLossMeters?.let { add(Triple("${it.toInt()}", "m", "Descent")) }
                        shown.elevationProfile?.maxOfOrNull { it.a }?.let { add(Triple("${it.toInt()}", "m", "Highest point")) }
                        add(Triple(ActivityFormat.pace(shown.paceSecondsPerKm), "/km", "Avg pace"))
                        addAll(stepTiles(steps, shown.movingSeconds))
                    })
                }
                if (justFinished && !promptClosed && communityOn) item { FinishPrompt(onShare = { promptClosed = true; communityGate.require { posting = true } },
                    onClose = { promptClosed = true }) }
                shown.elevationProfile?.takeIf { it.size >= 2 }?.let { profile ->
                    item { ElevationProfileCard(profile, shown.elevationGainMeters, shown.elevationLossMeters) }
                }
                if (shown.splits.orEmpty().isNotEmpty()) item { SplitsSection(shown) }
            } else {
                item {
                    TileGrid(listOf(
                        Triple(ActivityFormat.distance(shown.distanceMeters), "km", "Distance"),
                        Triple(ActivityFormat.duration(shown.movingSeconds), null, "Moving time"),
                        if (shown.activityType.usesPace) Triple(ActivityFormat.pace(shown.paceSecondsPerKm), "/km", "Avg pace")
                        else Triple(ActivityFormat.speed(shown.speedKmh), "km/h", "Avg speed"),
                        Triple("${shown.elevationGainMeters.toInt()}", "m", "Elevation gain"),
                    ) + stepTiles(steps, shown.movingSeconds))
                }
                if (justFinished && !promptClosed && communityOn) item { FinishPrompt(onShare = { promptClosed = true; communityGate.require { posting = true } },
                    onClose = { promptClosed = true }) }
                shown.elevationProfile?.takeIf { it.size >= 2 }?.let { profile ->
                    item { ElevationProfileCard(profile, shown.elevationGainMeters, shown.elevationLossMeters) }
                }
                val splits = shown.splits.orEmpty()
                if (splits.isNotEmpty()) item { SplitsSection(shown) }
            }
            // Quiet, at the very bottom, so it isn't tapped by accident (it still asks first).
            if (onDelete != null) {
                item {
                    Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
                        Text("Delete activity", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color(0xFFFF453A).copy(alpha = 0.8f),
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { confirmDelete = true }
                                .padding(horizontal = 16.dp, vertical = 10.dp))
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = LocalBarInsets.current.top).padding(horizontal = 20.dp, vertical = 14.dp)) {
            RoundButton(Icons.Filled.ExpandMore, tr("Close")) { onClose?.invoke() }
            Spacer(Modifier.weight(1f))
            // One Share button: post it to a community, or share the picture. The icon swaps for a
            // loading circle while the image is drawn.
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                // Community off: straight to the picture.
                .clickable { if (communityOn) shareChoice = true else share() },
                contentAlignment = Alignment.Center) {
                if (preparingShare) com.vasilisneo.trackstar.ui.components.LoadingCircle(Color.White, size = 18.dp)
                else Icon(Icons.Filled.IosShare, contentDescription = tr("Share"), tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
        if (sharingImage) ShareImageScreen(shown, shareMapCard, iconPainter, steps) { sharingImage = false }
        if (shareChoice) ShareActivitySheet(
            onPick = { community ->
                shareChoice = false
                if (community) communityGate.require { posting = true } else share()
            },
            onDismiss = { shareChoice = false },
        )
        if (adjustingDistance) {
            var draft by remember { mutableStateOf(if (shown.distanceMeters < 1) "" else String.format(java.util.Locale.US, "%.2f", shown.distanceMeters / 1000)) }
            val km = draft.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it < 200 }
            AlertDialog(
                onDismissRequest = { adjustingDistance = false },
                containerColor = Color(0xFF1A1A26),
                title = { Text("Distance", color = Color.White) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Enter the distance the machine shows. Pace and splits are updated to match.", color = Color.White.copy(alpha = 0.7f))
                        androidx.compose.material3.OutlinedTextField(
                            value = draft, onValueChange = { draft = it }, singleLine = true,
                            label = { Text("Kilometers") },
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                                focusedBorderColor = TrackstarAccent, cursorColor = TrackstarAccent),
                        )
                    }
                },
                confirmButton = {
                    TextButton(enabled = km != null, onClick = {
                        adjustingDistance = false
                        km?.let { ActivityStore.updateDistance(shown, it * 1000)?.let { updated -> shown = updated } }
                    }) { Text("Save", color = if (km != null) TrackstarAccent else Color.White.copy(alpha = 0.3f)) }
                },
                dismissButton = { TextButton(onClick = { adjustingDistance = false }) { Text("Cancel", color = Color.White) } },
            )
        }
        if (renaming) {
            var draft by remember { mutableStateOf(shown.displayTitle) }
            // A blank name (or the default one) goes back to the default ("Morning Run"…).
            fun save() {
                renaming = false
                val trimmed = draft.trim().take(80)
                val title = trimmed.takeUnless {
                    it.isEmpty() || it == ActivityFormat.defaultTitle(shown.activityType, shown.startedAt, shown.isIndoor)
                }
                ActivityStore.rename(shown, title)?.let { shown = it }
            }
            AlertDialog(
                onDismissRequest = { renaming = false },
                containerColor = Color(0xFF1A1A26),
                title = { Text("Rename activity", color = Color.White) },
                text = {
                    androidx.compose.material3.OutlinedTextField(
                        value = draft, onValueChange = { draft = it }, singleLine = true,
                        label = { Text("Name") },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { save() }),
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                            focusedBorderColor = TrackstarAccent, cursorColor = TrackstarAccent),
                    )
                },
                confirmButton = { TextButton(onClick = { save() }) { Text("Save", color = TrackstarAccent) } },
                dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel", color = Color.White) } },
            )
        }
        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                containerColor = Color(0xFF1A1A26),
                title = { Text("Delete this activity?", color = Color.White) },
                text = { Text("This activity will be permanently removed.", color = Color.White.copy(alpha = 0.7f)) },
                confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete?.invoke() }) { Text("Delete", color = Color(0xFFFF453A)) } },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = Color.White) } },
            )
        }
    }
}

/** Steps and cadence tiles, when Health Connect has steps for the activity. */
private fun stepTiles(steps: Int?, movingSeconds: Int): List<Triple<String, String?, String>> = buildList {
    steps ?: return@buildList
    add(Triple(ActivityFormat.steps(steps), null, "Steps"))
    ActivityFormat.cadence(steps, movingSeconds)?.let { add(Triple(it, "spm", "Cadence")) }
}

@Composable
internal fun TileGrid(tiles: List<Triple<String, String?, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (value, unit, label) ->
                    Column(modifier = Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(CardFill).padding(16.dp)) {
                        Text(label, fontSize = 12.sp, color = Color.White.copy(alpha = 0.45f))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            if (unit != null) {
                                Spacer(Modifier.width(3.dp))
                                Text(unit, fontSize = 13.sp, color = Color.White.copy(alpha = 0.45f), modifier = Modifier.padding(bottom = 3.dp))
                            }
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SplitsSection(activity: RecordedActivity) {
    val splits = activity.splits.orEmpty()
    val paces = splits.map { it.seconds / maxOf(it.distanceMeters / 1000, 0.01) }
    val fastest = paces.minOrNull() ?: 1.0
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardFill).padding(16.dp)) {
        Text("Splits", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
        splits.forEachIndexed { i, split ->
            val pace = paces[i]
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (split.distanceMeters >= 999) "${i + 1}" else String.format("%.2f", split.distanceMeters / 1000),
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.width(36.dp))
                Text(if (activity.activityType.usesPace) ActivityFormat.pace(pace) else ActivityFormat.speed(3600 / pace),
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.width(56.dp))
                Box(Modifier.weight(1f).height(8.dp)) {
                    Box(Modifier.fillMaxWidth((fastest / pace).toFloat().coerceIn(0.05f, 1f)).height(8.dp).clip(RoundedCornerShape(50))
                        .background(TrackstarAccent.copy(alpha = if (pace == fastest) 1f else 0.55f)))
                }
            }
        }
    }
}

@Composable
private fun SlopeRunsSection(activity: RecordedActivity, runPistes: Map<Int, com.vasilisneo.trackstar.data.activity.Piste>, convention: String?) {
    val runs = activity.slopes?.runs.orEmpty()
    val best = runs.maxOfOrNull { it.topSpeedKmh } ?: 0.0
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardFill).padding(16.dp)) {
        Text("Runs", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
        runs.forEachIndexed { i, run ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(if (run.topSpeedKmh == best) TrackstarAccent else Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    runPistes[i]?.let { piste ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            DifficultyDot(piste.difficulty ?: "", convention, 9.dp)
                            Spacer(Modifier.width(6.dp))
                            androidx.compose.material3.Text(piste.name ?: piste.difficultyLabel(convention), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.85f), maxLines = 1)
                        }
                    }
                    Text("${ActivityFormat.distance(run.distanceMeters)} km · ↓ ${run.verticalMeters.toInt()} m", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text("${ActivityFormat.duration(run.seconds)} · ${tr("avg")} ${run.avgSpeedKmh.toInt()} km/h", fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("${run.topSpeedKmh.toInt()}", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("km/h", fontSize = 10.sp, color = Color.White.copy(alpha = 0.45f))
                }
            }
        }
    }
}

/** While recording with sharing on: send my position + stats every 10 s, and fetch the groups' live
 *  members every other round. Clears my live position when sharing or the recording ends. */
@Composable
private fun LiveShareLoop(enabled: Boolean, state: ActivityRecorder.State) {
    // The loop lives in LiveShare, so a minimised recording keeps sharing.
    LaunchedEffect(enabled, state) { com.vasilisneo.trackstar.data.activity.LiveShare.set(enabled) }
}

// MARK: - Elevation profile

/** Altitude along the route (distance on x), with ascent / descent in the header. */
@Composable
fun ElevationProfileCard(profile: List<com.vasilisneo.trackstar.data.api.ElevationSample>, gain: Double, loss: Double?) {
    val lo0 = profile.minOf { it.a }; val hi0 = profile.maxOf { it.a }
    // Keep flat walks from looking like cliffs: at least a 40 m tall window.
    val pad = maxOf(40 - (hi0 - lo0), 0.0) / 2 + 5
    val lo = lo0 - pad; val hi = hi0 + pad
    val maxD = profile.last().d.coerceAtLeast(1.0)
    val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
    val labelStyle = androidx.compose.ui.text.TextStyle(color = Color.White.copy(alpha = 0.45f), fontSize = 11.sp)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardFill).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Elevation", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
            androidx.compose.material3.Text("↑ ${gain.toInt()} m", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.75f))
            if (loss != null) {
                Spacer(Modifier.width(10.dp))
                androidx.compose.material3.Text("↓ ${loss.toInt()} m", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.75f))
            }
        }
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            val axisW = 52.dp.toPx(); val axisH = 18.dp.toPx()
            val w = size.width - axisW; val h = size.height - axisH
            fun x(d: Double) = (d / maxD * w).toFloat()
            fun y(a: Double) = (h - (a - lo) / (hi - lo) * h).toFloat()
            // Grid + altitude labels (3 steps).
            val step = niceStep((hi - lo) / 3)
            var g = kotlin.math.ceil(lo / step) * step
            while (g <= hi) {
                drawLine(Color.White.copy(alpha = 0.08f), androidx.compose.ui.geometry.Offset(0f, y(g)), androidx.compose.ui.geometry.Offset(w, y(g)), 1.dp.toPx())
                val t = textMeasurer.measure("${g.toInt()} m", labelStyle)
                drawText(t, topLeft = androidx.compose.ui.geometry.Offset(w + 6.dp.toPx(), y(g) - t.size.height / 2))
                g += step
            }
            // Distance labels.
            val kmStep = niceStep(maxD / 1000 / 3).coerceAtLeast(0.5)
            var k = 0.0
            while (k * 1000 <= maxD) {
                val t = textMeasurer.measure(if (k % 1.0 == 0.0) "${k.toInt()} km" else "$k km", labelStyle)
                drawText(t, topLeft = androidx.compose.ui.geometry.Offset((x(k * 1000) - if (k == 0.0) 0f else t.size.width / 2f).coerceAtMost(w - t.size.width), h + 4.dp.toPx()))
                k += kmStep
            }
            val line = androidx.compose.ui.graphics.Path()
            profile.forEachIndexed { i, p -> if (i == 0) line.moveTo(x(p.d), y(p.a)) else line.lineTo(x(p.d), y(p.a)) }
            val area = androidx.compose.ui.graphics.Path().apply {
                addPath(line); lineTo(x(profile.last().d), h); lineTo(x(profile.first().d), h); close()
            }
            drawPath(area, Brush.verticalGradient(listOf(TrackstarAccent.copy(alpha = 0.45f), TrackstarAccent.copy(alpha = 0.05f)), startY = 0f, endY = h))
            drawPath(line, TrackstarAccent, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
}

/** 1, 2, 5 × 10ⁿ — round axis steps. */
private fun niceStep(raw: Double): Double {
    if (raw <= 0) return 1.0
    val mag = Math.pow(10.0, kotlin.math.floor(kotlin.math.log10(raw)))
    val f = raw / mag
    return mag * when { f <= 1 -> 1.0; f <= 2 -> 2.0; f <= 5 -> 5.0; else -> 10.0 }
}

/** Right after Finish, under the stats: share it with a community (or close the card). */
@Composable
private fun FinishPrompt(onShare: () -> Unit, onClose: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(TrackstarAccent).clickable(onClick = onShare)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp).padding(end = 22.dp)) {
            Box(Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Public, null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Nice work! Share it with your community", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Text("Let them see your route and cheer you on.", fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f))
            }
        }
        Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(30.dp).clip(CircleShape).clickable(onClick = onClose),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Close, tr("Close"), tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(13.dp))
        }
    }
}

/** Share: post it to a community (first, filled), or the picture out of the app. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ShareActivitySheet(onPick: (community: Boolean) -> Unit, onDismiss: () -> Unit) {
    com.vasilisneo.trackstar.ui.components.TrackstarBottomSheet(onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF12121C)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Share activity", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(bottom = 4.dp))
            ShareOption(Icons.Filled.Public, "Post to a community", "Your communities see it in their feed and can like and comment.",
                filled = true) { onPick(true) }
            ShareOption(Icons.Filled.IosShare, "Share image", "Instagram, WhatsApp, Messages…", filled = false) { onPick(false) }
        }
    }
}

@Composable
private fun ShareOption(icon: ImageVector, title: String, subtitle: String, filled: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(if (filled) TrackstarAccent else Color.White.copy(alpha = 0.07f)).clickable(onClick = onClick).padding(14.dp),
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(if (filled) Color.White.copy(alpha = 0.18f) else TrackstarAccent.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (filled) Color.White else TrackstarAccent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(subtitle, fontSize = 13.sp, color = Color.White.copy(alpha = if (filled) 0.8f else 0.5f))
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(18.dp))
    }
}

private val SuggestOrange = Color(0xFFFF9F0A)
private val SuggestCyan = Color(0xFF64D2FF)

/** A drive at the end to cut off, or a walk / run to split: what was seen, and Remove / Split or Keep. */
@Composable
private fun SuggestionCard(s: com.vasilisneo.trackstar.data.activity.ActivitySuggestion, onApply: () -> Unit, onKeep: () -> Unit) {
    val drive = s.isDrive
    val color = if (drive) SuggestOrange else SuggestCyan
    fun km(m: Double) = "${ActivityFormat.distance(m)} km"
    val time = java.time.Instant.ofEpochMilli(s.cutTimeMs).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
        .format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT)
            .withLocale(com.vasilisneo.trackstar.ui.i18n.I18n.locale))
    val second = ActivityType.of(s.secondType ?: "run")
    val title = if (drive) tr("Looks like you drove at the end")
        else trf("Looks like you started %1\$s here", tr(if (second == ActivityType.Run) "running" else "walking"))
    val detail = if (drive) trf("From %1\$s (after %2\$s) it moved at up to %3\$s km/h. Remove the last %4\$s?",
            time, km(s.cutDistance), String.format(java.util.Locale.US, "%.0f", s.topSpeedAfter), km(s.restDistance))
        else trf("At %1\$s (%2\$s) your pace went from %3\$s to %4\$s /km. Split it into a %5\$s and a %6\$s?",
            km(s.cutDistance), time, ActivityFormat.pace(s.paceBefore), ActivityFormat.pace(s.paceAfter),
            tr(if (ActivityType.of(s.firstType) == ActivityType.Walk) "walk" else "run"), tr(if (second == ActivityType.Run) "run" else "walk"))
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(color.copy(alpha = 0.1f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(20.dp)).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Icon(if (drive) Icons.Filled.DirectionsCar else second.icon(), null, tint = color, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                RawText(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                RawText(detail, fontSize = 13.sp, color = Color.White.copy(alpha = 0.65f))
                Text(if (drive) "The part to remove is orange on the map." else "The second part is blue on the map.",
                    fontSize = 12.sp, color = color.copy(alpha = 0.85f))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).height(44.dp).clip(CircleShape).background(color).clickable(onClick = onApply),
                contentAlignment = Alignment.Center) {
                Text(if (drive) "Remove drive" else "Split", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.Black)
            }
            Box(Modifier.weight(1f).height(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable(onClick = onKeep),
                contentAlignment = Alignment.Center) {
                Text("Keep as is", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
        }
    }
}

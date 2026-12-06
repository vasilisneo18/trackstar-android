package com.vasilisneo.trackstar.ui.screens.main.activity

// Popular routes: a searchable list near you (walk / run / hike / ride) and a route's page with its
// map, stats, elevation and busiest hours, and "Start this route" (the line drawn on the recorder).
// Ports iOS RoutesViews.swift.

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text as RawText
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Polyline as MapPolyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.vasilisneo.trackstar.data.activity.ActivityFormat
import com.vasilisneo.trackstar.data.activity.ActivityType
import com.vasilisneo.trackstar.data.activity.PopularRoute
import com.vasilisneo.trackstar.data.activity.RoutePlace
import com.vasilisneo.trackstar.data.activity.RouteStore
import com.vasilisneo.trackstar.ui.components.loadingShimmer
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.theme.trackstarBackground
import kotlinx.coroutines.launch

/** The routes list; `onStart` records along the picked route. */
@Composable
fun RoutesDialog(onClose: () -> Unit, onStart: (PopularRoute) -> Unit) {
    val context = LocalContext.current
    val routes by RouteStore.routes.collectAsState()
    val hasLoaded by RouteStore.hasLoaded.collectAsState()
    val places by RouteStore.places.collectAsState()
    var query by remember { mutableStateOf("") }
    var type by remember { mutableStateOf<ActivityType?>(null) }
    var opened by remember { mutableStateOf<PopularRoute?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Nearest first, when the phone knows where it is (no prompt from here).
    suspend fun load() {
        val here = com.vasilisneo.trackstar.data.location.LocationProvider(context).lastKnown()?.let { (lat, lng) -> LatLng(lat, lng) }
        RouteStore.refresh(context, here)
    }
    LaunchedEffect(Unit) { load() }
    val q = query.trim().lowercase()
    val shown = routes.filter { r ->
        (type == null || r.activityType == type) &&
            (q.isEmpty() || RouteStore.title(r, places).lowercase().contains(q) || places[r.id]?.area?.lowercase()?.contains(q) == true)
    }

    AppSheet(onDismissRequest = onClose) {
        Box(Modifier.fillMaxSize().trackstarBackground()) {
            com.vasilisneo.trackstar.ui.components.LogoPullToRefreshBox(isRefreshing = refreshing, onRefresh = {
                refreshing = true
                scope.launch { load(); refreshing = false }
            }, modifier = Modifier.fillMaxSize().padding(top = LocalBarInsets.current.top + 60.dp)) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(top = 12.dp, bottom = LocalBarInsets.current.bottom + 40.dp)
                    .padding(horizontal = 16.dp)
            ) {
                Text("Routes", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Popular walks, runs, hikes and rides near you, from people's recordings.", fontSize = 14.sp,
                    color = Color.White.copy(alpha = 0.55f))
                // Search by street or area.
                Row(verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Icon(Icons.Filled.Search, null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    BasicTextField(value = query, onValueChange = { query = it }, singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 16.sp), cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            Box { if (query.isEmpty()) RawText(tr("Search by street or area"), fontSize = 16.sp, color = Color.White.copy(alpha = 0.4f)); inner() }
                        })
                    if (query.isNotEmpty()) Icon(Icons.Filled.Cancel, tr("Clear"), tint = Color.White.copy(alpha = 0.4f),
                        modifier = Modifier.size(18.dp).clip(CircleShape).clickable { query = "" })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    (listOf<ActivityType?>(null) + ActivityType.everyday).forEach { t ->
                        val selected = type == t
                        Row(verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clip(CircleShape).background(if (selected) TrackstarAccent else Color.White.copy(alpha = 0.08f))
                                .clickable { type = t }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                            if (t != null) {
                                Icon(t.icon(), null, tint = if (selected) Color.White else Color.White.copy(alpha = 0.6f), modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(5.dp))
                            }
                            Text(t?.label ?: "All", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.6f))
                        }
                    }
                }
                when {
                    !hasLoaded -> repeat(3) {
                        Box(Modifier.fillMaxWidth().height(92.dp).loadingShimmer(true, 20.dp))
                    }
                    shown.isEmpty() -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 12.dp)) {
                        Icon(Icons.Filled.Route, null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(36.dp))
                        Text(if (routes.isEmpty()) "No routes near you yet" else "No routes match", fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.6f))
                        Text("A route shows here once 3 people have done it. The ones you do regularly show for you sooner.",
                            fontSize = 13.sp, color = Color.White.copy(alpha = 0.4f), textAlign = TextAlign.Center)
                    }
                    else -> shown.forEach { r -> RouteRow(r, places) { opened = r } }
                }
            }
            }
            Row(Modifier.fillMaxWidth().padding(top = LocalBarInsets.current.top).padding(horizontal = 20.dp, vertical = 14.dp)) {
                RoundButton(Icons.Filled.Close, tr("Close"), onClose)
            }
        }
        opened?.let { r -> RouteDetailDialog(r, onClose = { opened = null }, onStart = { opened = null; onStart(r) }) }
    }
}

/** A route in the list: its line, name, distance and how popular it is. */
@Composable
private fun RouteRow(route: PopularRoute, places: Map<String, RoutePlace>, onClick: () -> Unit) {
    val points = remember(route.id) { route.coordinates }
    Row(verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.06f))
            .clickable(onClick = onClick).padding(10.dp)) {
        Box(Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.07f))) {
            RouteSketch(points, Modifier.fillMaxSize().padding(10.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            RawText(RouteStore.title(route, places), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            RawText(listOf(tr(route.activityType.label), "${ActivityFormat.distance(route.distanceMeters)} km",
                if (route.isFlat) tr("Flat") else trf("%1\$s m climb", route.elevationGainMeters.toInt())).joinToString(" · "),
                fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            RawText(buildList {
                add(if (route.isPublic) trf("Done %1\$s times", route.recordings) else trf("Your route · %1\$s times", route.recordings))
                route.busiestHours?.let { add(trf("mostly %1\$s", it)) }
            }.joinToString(" · "), fontSize = 12.sp, color = Color.White.copy(alpha = 0.45f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        route.distanceAwayMeters?.let { away ->
            Spacer(Modifier.width(8.dp))
            RawText(if (away < 1000) trf("%1\$s m", away.toInt()) else "${ActivityFormat.distance(away)} km", fontSize = 12.sp,
                fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.45f))
        }
    }
}

/** A route's page: map, name, stats, elevation, when people do it, and Start. */
@Composable
private fun RouteDetailDialog(route: PopularRoute, onClose: () -> Unit, onStart: () -> Unit) {
    val places by RouteStore.places.collectAsState()
    val points = remember(route.id) { route.coordinates }
    val camera = rememberCameraPositionState()
    AppSheet(onDismissRequest = onClose) {
        Box(Modifier.fillMaxSize().trackstarBackground()) {
            Column(
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(top = LocalBarInsets.current.top + 72.dp, bottom = LocalBarInsets.current.bottom + 110.dp)
                    .padding(horizontal = 16.dp)
            ) {
                Box(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(24.dp))) {
                    GoogleMap(
                        modifier = Modifier.fillMaxSize(), cameraPositionState = camera,
                        properties = if (route.activityType == ActivityType.Hike) terrainMapProperties else darkMapProperties,
                        uiSettings = MapUiSettings(zoomControlsEnabled = false, mapToolbarEnabled = false, myLocationButtonEnabled = false),
                        onMapLoaded = {
                            boundsOf(points)?.let { camera.move(CameraUpdateFactory.newLatLngBounds(it, 80)) }
                                ?: camera.move(CameraUpdateFactory.newLatLngZoom(LatLng(route.centerLat, route.centerLng), 14f))
                        },
                    ) {
                        if (points.size > 1) MapPolyline(points = points, color = TrackstarAccent, width = 10f)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(route.activityType.icon(), null, tint = TrackstarAccent, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        RawText(RouteStore.title(route, places), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    places[route.id]?.area?.let { RawText(it, fontSize = 14.sp, color = Color.White.copy(alpha = 0.5f)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                        Tag(tr(route.activityType.label), highlighted = true)
                        Tag(route.shapeLabel)
                        if (route.isFlat) Tag(tr("Flat"))
                        if (!route.isPublic) Tag(tr("Only you see this"))
                    }
                }
                TileGrid(buildList {
                    add(Triple(ActivityFormat.distance(route.distanceMeters), "km",
                        if (route.shape == "outAndBack") trf("Round trip (%1\$s km each way)", ActivityFormat.distance(route.distanceMeters / 2))
                        else tr("Distance")))
                    route.typicalSeconds?.let { add(Triple(trf("~%1\$s min", maxOf(1, Math.round(it / 60.0).toInt())), null, tr("Typical time"))) }
                    add(if (route.isPublic) Triple(trf("%1\$s people", route.people), null, trf("Done it %1\$s times", route.recordings))
                        else Triple(trf("%1\$s times", route.recordings), null, tr("You've done it")))
                    route.typicalPaceSecondsPerKm?.let { pace ->
                        add(if (route.activityType == ActivityType.Ride) Triple(ActivityFormat.speed(3600 / pace), "km/h", tr("Typical speed"))
                            else Triple(ActivityFormat.pace(pace), "/km", tr("Typical pace")))
                    }
                })
                route.elevationProfile?.takeIf { it.size >= 2 }?.let { ElevationProfileCard(it, route.elevationGainMeters, null) }
                if (route.hours.orEmpty().any { it > 0 }) HoursCard(route)
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Filled.Lock, null, tint = Color.White.copy(alpha = 0.4f), modifier = Modifier.size(13.dp).padding(top = 2.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Built from people's recordings. Who recorded it, and where they started and finished, is never shown.",
                        fontSize = 12.sp, color = Color.White.copy(alpha = 0.4f))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = LocalBarInsets.current.top).padding(horizontal = 20.dp, vertical = 14.dp)) {
                RoundButton(Icons.AutoMirrored.Filled.ArrowBack, tr("Back"), onClose)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = LocalBarInsets.current.bottom)
                    .padding(horizontal = 16.dp, vertical = 8.dp).clip(CircleShape).background(TrackstarAccent)
                    .clickable(onClick = onStart).padding(vertical = 16.dp)) {
                Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Start this route", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
        }
    }
}

@Composable
private fun Tag(text: String, highlighted: Boolean = false) {
    RawText(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        color = if (highlighted) TrackstarAccent else Color.White.copy(alpha = 0.75f),
        modifier = Modifier.clip(CircleShape).background(if (highlighted) TrackstarAccent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f))
            .padding(horizontal = 10.dp, vertical = 5.dp))
}

/** Bars for 5 am – 10 pm; the busiest hour in the accent colour. */
@Composable
private fun HoursCard(route: PopularRoute) {
    val hours = route.hours.orEmpty()
    val top = hours.maxOrNull()?.coerceAtLeast(1) ?: 1
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.06f)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row {
            Text("When people do it", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Spacer(Modifier.weight(1f))
            route.busiestHours?.let { RawText(trf("Busiest %1\$s", it), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.5f)) }
        }
        Row(Modifier.fillMaxWidth().height(50.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
            (5..22).forEach { h ->
                val n = hours.getOrElse(h) { 0 }
                Box(Modifier.weight(1f).height(maxOf(4f, 50f * n / top).dp).clip(RoundedCornerShape(3.dp))
                    .background(if (n == top && n > 0) TrackstarAccent else Color.White.copy(alpha = if (n > 0) 0.35f else 0.1f)))
            }
        }
        Row {
            RawText(PopularRoute.hourLabel(6), fontSize = 10.sp, color = Color.White.copy(alpha = 0.4f))
            Spacer(Modifier.weight(1f))
            RawText(PopularRoute.hourLabel(12), fontSize = 10.sp, color = Color.White.copy(alpha = 0.4f))
            Spacer(Modifier.weight(1f))
            RawText(PopularRoute.hourLabel(18), fontSize = 10.sp, color = Color.White.copy(alpha = 0.4f))
        }
    }
}

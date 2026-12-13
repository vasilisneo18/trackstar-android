package com.vasilisneo.trackstar.ui.screens.main.community

// A post in the feed (author, the shared activity / workout, photos and route, text, likes and
// comments), the post page with its comments, and the comments sheet. Mirrors iOS's PostViews.swift.

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.vasilisneo.trackstar.data.activity.ActivityFormat
import com.vasilisneo.trackstar.data.activity.ActivityType
import com.vasilisneo.trackstar.data.api.CommunityPost
import com.vasilisneo.trackstar.data.api.PostAttachment
import com.vasilisneo.trackstar.data.api.PostComment
import com.vasilisneo.trackstar.data.api.PostExercise
import com.vasilisneo.trackstar.data.api.PostSet
import com.vasilisneo.trackstar.data.community.CommunityException
import com.vasilisneo.trackstar.data.community.CommunityStore
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.screens.main.activity.darkMapProperties
import com.vasilisneo.trackstar.ui.screens.main.activity.icon
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.theme.trackstarBackground
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import androidx.compose.material3.Text as RawText

/** Lets a Community page hide the app's floating tab bar (the post page, under its comment field). */
object CommunityChrome {
    val hideTabBar = mutableStateOf(false)
}

/** post / comment / community / user */
data class ReportTarget(val type: String, val id: String)

val CommunityPost.route: List<LatLng>
    get() {
        val a = attachment ?: return emptyList()
        if (!a.isActivity) return emptyList()
        val coords = a.polyline?.let { com.vasilisneo.trackstar.data.activity.Polyline.decode(it) }.orEmpty()
        return if (coords.size > 1) coords else emptyList()
    }

val CommunityPost.hasMedia get() = images.isNotEmpty() || route.isNotEmpty()

/** "80 kg × 8", "Red × 10", "1m 30s", "5 km". */
val PostSet.label: String
    get() {
        val amount = if (kind == "reps") trf("%s reps", value) else value
        weight?.let { return if (kind == "reps") "$it kg × $value" else "$amount · $it kg" }
        band?.let { return if (kind == "reps") "$it × $value" else "$amount · $it" }
        return amount
    }

// MARK: - Post card

/**
 * Author, then the shared activity's stats, the workout's exercises, the photos (and route) edge to
 * edge, the text, and likes / comments. The lists pad their content 16dp; posts reach the edges.
 */
@Composable
fun PostCard(
    post: CommunityPost,
    gate: GuidelinesGate,
    showCommunity: Boolean = false,
    onOpen: (() -> Unit)? = null,
    onOpenCommunity: (() -> Unit)? = null,
    onOpenPerson: (String) -> Unit,
    onChanged: (CommunityPost) -> Unit,
    onDeleted: (String) -> Unit,
    /** The comment button; without one it opens the comments in a sheet. */
    onComments: (() -> Unit)? = null,
    /** On a community's page: lets the owner pin or unpin. */
    onPinChanged: (() -> Unit)? = null,
    /** Shown at the top of its community's page as the pinned post, with an ✕ to put it back in line. */
    pinnedOnTop: Boolean = false,
    onDismissPin: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var liking by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf<ReportTarget?>(null) }
    var viewing by remember { mutableStateOf<Int?>(null) }
    var showComments by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    fun like() {
        if (liking) return
        gate.require {
            liking = true
            // Show it straight away; the server's count replaces it.
            val optimistic = post.copy(likedByMe = !post.likedByMe, likeCount = post.likeCount + if (post.likedByMe) -1 else 1)
            onChanged(optimistic)
            scope.launch {
                val updated = runCatching { CommunityStore.toggleLike(post) }.getOrNull()
                onChanged(updated ?: post)
                liking = false
            }
        }
    }

    val canPin = onPinChanged != null && post.canPin == true
    val canReport = !post.isMine && !post.author.isOfficial
    val hasMenu = canPin || post.canDelete || canReport

    Column(modifier.fillMaxWidth().background(CardFill).padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Header
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            UserAvatar(post.author.avatarUrl, post.author.initials, 38.dp,
                Modifier.clickable(enabled = !post.isMine) { onOpenPerson(post.author.userId) })
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                RawText(post.author.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showCommunity) {
                        RawText(post.communityName, color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).clickable(enabled = onOpenCommunity != null) { onOpenCommunity?.invoke() })
                        RawText(" · ", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
                    }
                    RawText(relativeTime(post.createdAt), color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, maxLines = 1)
                    if (pinnedOnTop) {
                        RawText(" · ", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
                        Icon(Icons.Filled.PushPin, null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(11.dp))
                        RawText(" " + tr("Pinned"), color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
                    }
                }
            }
            if (pinnedOnTop && onDismissPin != null) {
                Box(Modifier.size(34.dp).clickable(onClick = onDismissPin), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, tr("Hide pinned post"), tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
                }
            }
            if (hasMenu) Box {
                Box(Modifier.size(34.dp).clickable { menu = true }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.MoreHoriz, tr("More"), tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(20.dp))
                }
                TrackstarMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (canPin) MenuItem(if (post.isPinned) "Unpin" else "Pin to top", Icons.Filled.PushPin) {
                        menu = false
                        scope.launch {
                            runCatching { CommunityStore.setPinned(post, !post.isPinned) }.getOrNull()?.let(onChanged)
                            onPinChanged?.invoke()
                        }
                    }
                    if (post.canDelete) MenuItem("Delete post", Icons.Filled.Delete, destructive = true) { menu = false; confirmDelete = true }
                    if (canReport) {
                        MenuItem("Report post", Icons.Filled.Flag) { menu = false; reporting = ReportTarget("post", post.id) }
                        MenuItem(trf("Block %s", post.author.name), Icons.Filled.PanTool) { menu = false; onOpenPerson(post.author.userId) }
                    }
                }
            }
        }
        post.attachment?.let { a ->
            PostAttachmentSummary(a, Modifier.padding(horizontal = 16.dp).clickable(enabled = onOpen != null) { onOpen?.invoke() })
            a.exercises?.takeIf { it.isNotEmpty() }?.let { WorkoutExercisePager(it) }
        }
        if (post.hasMedia) PostMedia(post.images, post.route) { viewing = it }
        if (post.text.isNotEmpty()) {
            RawText(post.text, color = Color.White.copy(alpha = 0.92f), fontSize = 15.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable(
                    interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = onOpen != null) { onOpen?.invoke() })
        }
        // Footer
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Row(Modifier.clickable { like() }, verticalAlignment = Alignment.CenterVertically) {
                Icon(if (post.likedByMe) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, tr("Like"),
                    tint = if (post.likedByMe) Color(0xFFFF3B30) else Color.White.copy(alpha = 0.7f), modifier = Modifier.size(21.dp))
                if (post.likeCount > 0) RawText("  ${post.likeCount}", color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
            Row(Modifier.clickable { if (onComments != null) onComments() else showComments = true }, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Outlined.Comment, tr("Comments"), tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
                if (post.commentCount > 0) RawText("  ${post.commentCount}", color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
    }

    if (showComments) CommentsSheet(post.id, post.commentCount, gate, onOpenPerson,
        onCountChanged = { onChanged(post.copy(commentCount = it)) }, onDismiss = { showComments = false })
    if (confirmDelete) ConfirmAlert("Delete this post?", null, tr("Delete"), onConfirm = {
        scope.launch { runCatching { CommunityStore.deletePost(post.id) }; onDeleted(post.id) }
    }, onDismiss = { confirmDelete = false })
    reporting?.let { ReportSheet(it) { reporting = null } }
    viewing?.let { start -> PhotoViewer(post.images, start) { viewing = null } }
}

/** The app's rounded dark menu — the same look as the session and meal menus. */
@Composable
internal fun TrackstarMenu(expanded: Boolean, onDismissRequest: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(16.dp),
        containerColor = Color(0xFF1E1E2A),
        shadowElevation = 16.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
        content = content,
    )
}

@Composable
internal fun MenuItem(title: String, icon: ImageVector, destructive: Boolean = false, onClick: () -> Unit) {
    val color = if (destructive) Color(0xFFFF453A) else Color.White
    // Fills the menu (as wide as its longest row) so every icon lines up on the right.
    Row(Modifier.fillMaxWidth().widthIn(min = 200.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = color, modifier = Modifier.weight(1f, fill = false))
        Spacer(Modifier.weight(1f).widthIn(min = 16.dp))
        Icon(icon, null, tint = color.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
    }
}

// MARK: - Photos and route

/** A post's photos (then its route, for an activity) one per screen width, edge to edge, with dots
 *  under them when there's more than one. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PostMedia(photos: List<String>, route: List<LatLng>, onTapPhoto: (Int) -> Unit) {
    val count = photos.size + if (route.isEmpty()) 0 else 1
    val pager = rememberPagerState { count }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Photos square; a route on its own a little wider than tall.
        HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().aspectRatio(if (photos.isEmpty()) 4f / 3f else 1f)) { i ->
            if (i < photos.size) {
                AsyncImage(model = photos[i], contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.06f)).clickable { onTapPhoto(i) })
            } else {
                RouteMap(route, Modifier.fillMaxSize())
            }
        }
        if (count > 1) PageDots(count, pager.currentPage)
    }
}

@Composable
fun PageDots(count: Int, current: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { i ->
            Box(Modifier.size(6.dp).clip(CircleShape).background(if (i == current) TrackstarAccent else Color.White.copy(alpha = 0.35f)))
        }
    }
}

/** The route on a dark lite map (a cheap bitmap — feeds scroll past the same posts often). */
@Composable
fun RouteMap(points: List<LatLng>, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    val camera = rememberCameraPositionState()
    val bounds = remember(points) { LatLngBounds.builder().apply { points.forEach { include(it) } }.build() }
    // Covered until the route is framed, so it doesn't flash a blank map first.
    var drawn by remember(points) { mutableStateOf(false) }
    Box(modifier.background(Color(0xFF1D2533))) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = camera,
            googleMapOptionsFactory = { GoogleMapOptions().liteMode(true) },
            properties = darkMapProperties,
            uiSettings = MapUiSettings(zoomControlsEnabled = false, mapToolbarEnabled = false, compassEnabled = false,
                myLocationButtonEnabled = false, scrollGesturesEnabled = false, zoomGesturesEnabled = false),
            onMapLoaded = { runCatching { camera.move(CameraUpdateFactory.newLatLngBounds(bounds, 80)) }; drawn = true },
            onMapClick = {},
        ) {
            Polyline(points = points, color = TrackstarAccent, width = 10f)
            com.vasilisneo.trackstar.ui.screens.main.activity.RouteEnds(points)
        }
        androidx.compose.animation.AnimatedVisibility(!drawn, enter = androidx.compose.animation.EnterTransition.None,
            exit = androidx.compose.animation.fadeOut(), modifier = Modifier.matchParentSize()) {
            Box(Modifier.fillMaxSize().background(Color(0xFF1D2533)))
        }
        // Swipes go to the pager, not the map.
        Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick))
    }
}

/** Full-screen photos, swipe across. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhotoViewer(urls: List<String>, start: Int, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val pager = rememberPagerState(initialPage = start) { urls.size }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { i ->
                AsyncImage(model = urls[i], contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
            Box(Modifier.statusBarsPadding().padding(20.dp)) { CloseButton(onClose) }
            if (urls.size > 1) Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp)) { PageDots(urls.size, pager.currentPage) }
        }
    }
}

// MARK: - Shared activity / workout

/** A shared workout's exercises, one page each (swipe across): the sets that were logged. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WorkoutExercisePager(exercises: List<PostExercise>) {
    val maxRows = 5
    // Every page is as tall as the longest one.
    val most = exercises.maxOf { it.sets.size }
    val rows = minOf(most, maxRows) + if (most > maxRows) 1 else 0
    val pager = rememberPagerState { exercises.size }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().height((16 + 22 + 10 + rows * 30 + 16).dp)) { i ->
            val e = exercises[i]
            Column(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.05f)).padding(16.dp)) {
                Row(Modifier.height(22.dp), verticalAlignment = Alignment.CenterVertically) {
                    RawText("${i + 1}/${exercises.size}", color = TrackstarAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Text(e.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    RawText(if (e.sets.size == 1) tr("1 set") else trf("%s sets", "${e.sets.size}"),
                        color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.height(10.dp))
                e.sets.take(maxRows).forEachIndexed { n, set ->
                    Row(Modifier.height(30.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
                            RawText("${n + 1}", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(10.dp))
                        RawText(set.label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                }
                if (e.sets.size > maxRows) {
                    RawText(trf("+%s more", "${e.sets.size - maxRows}"), color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp,
                        fontWeight = FontWeight.Medium, modifier = Modifier.height(30.dp).padding(top = 6.dp))
                }
            }
        }
        if (exercises.size > 1) PageDots(exercises.size, pager.currentPage)
    }
}

/** The shared activity / workout: its name and main stats (the route goes with the photos). */
@Composable
fun PostAttachmentSummary(a: PostAttachment, modifier: Modifier = Modifier) {
    val type = a.activityType?.let { raw -> ActivityType.entries.firstOrNull { it.raw == raw } }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (a.isActivity) (type ?: ActivityType.Run).icon() else Icons.Filled.FitnessCenter, null, tint = TrackstarAccent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            RawText(a.title ?: tr(if (a.isActivity) "Activity" else "Workout"), color = Color.White, fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row {
            attachmentStats(a, type).forEach { (label, value) ->
                Column(Modifier.weight(1f)) {
                    RawText(value, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(label, color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
                }
            }
        }
    }
}

private fun attachmentStats(a: PostAttachment, type: ActivityType?): List<Pair<String, String>> {
    if (!a.isActivity) return buildList {
        a.durationSeconds?.takeIf { it > 0 }?.let { add("Duration" to ActivityFormat.duration(it)) }
        a.exerciseCount?.let { add("Exercises" to "$it") }
        a.setCount?.let { add("Sets" to "$it") }
    }
    if (type?.isSlope == true) return listOf(
        "Runs" to "${a.runs ?: 0}",
        "Vertical" to "${(a.verticalMeters ?: 0.0).toInt()} m",
        "Top speed" to "${ActivityFormat.speed(a.topSpeedKmh ?: 0.0)} km/h",
    )
    val distance = a.distanceMeters ?: 0.0
    val seconds = a.movingSeconds ?: 0
    return buildList {
        add("Distance" to "${ActivityFormat.distance(distance)} km")
        if (type?.usesPace != false) add("Pace" to "${ActivityFormat.pace(if (distance >= 100) seconds / (distance / 1000) else null)} /km")
        else add("Speed" to "${ActivityFormat.speed(if (seconds > 0) distance / seconds * 3.6 else 0.0)} km/h")
        add("Time" to ActivityFormat.duration(seconds))
    }
}

// MARK: - Post page

/** The post as it looks in the feed, then its comments, with the comment field at the bottom. */
@Composable
fun PostDetailScreen(
    postId: String,
    gate: GuidelinesGate,
    onBack: () -> Unit,
    onOpenCommunity: (String) -> Unit,
    onOpenPerson: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    // Already seen this session: show it now, refresh behind it.
    var post by remember { mutableStateOf(CommunityStore.cachedPost(postId)) }
    val cached = remember { CommunityStore.cachedComments(postId) }
    var comments by remember { mutableStateOf(cached.orEmpty()) }
    var commentsLoaded by remember { mutableStateOf(cached != null) }
    var missing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reporting by remember { mutableStateOf<ReportTarget?>(null) }
    var deleting by remember { mutableStateOf<PostComment?>(null) }
    val list = rememberLazyListState()

    suspend fun load() {
        // Post and comments together, not one after the other.
        val fresh = scope.async { runCatching { CommunityStore.post(postId) } }
        val freshComments = scope.async { runCatching { CommunityStore.comments(postId) } }
        fresh.await().onSuccess { post = it; CommunityStore.replace(it) }.onFailure {
            // Keep a cached copy on a network blip; only say it's gone when we had nothing.
            if (post == null || (it as? CommunityException)?.code != "offline") { post = null; missing = true }
        }
        freshComments.await().getOrNull()?.let { comments = it }
        commentsLoaded = true
    }
    LaunchedEffect(postId) { load() }
    // No tab bar under the comment field; it's back when the post page closes.
    androidx.compose.runtime.DisposableEffect(Unit) {
        CommunityChrome.hideTabBar.value = true
        onDispose { CommunityChrome.hideTabBar.value = false }
    }

    fun send() {
        val text = draft.trim()
        if (text.isEmpty()) return
        gate.require {
            sending = true
            scope.launch {
                try {
                    val c = CommunityStore.comment(postId, text)
                    comments = comments + c
                    draft = ""
                    post?.let { p -> val u = p.copy(commentCount = p.commentCount + 1); post = u; CommunityStore.replace(u) }
                    list.animateScrollToItem(maxOf(0, list.layoutInfo.totalItemsCount - 1))
                } catch (e: Exception) {
                    error = communityErrorMessage(e, gate)
                }
                sending = false
            }
        }
    }

    Column(Modifier.fillMaxSize().trackstarBackground().statusBarsPadding().imePadding()) {
        PageBar(title = post?.author?.name ?: "", onBack = onBack)
        LazyColumn(state = list, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            val p = post
            when {
                p != null -> {
                    item {
                        PostCard(p, gate, showCommunity = true, onOpenCommunity = { onOpenCommunity(p.communityId) },
                            onOpenPerson = onOpenPerson,
                            onChanged = { post = it; CommunityStore.replace(it) }, onDeleted = { onBack() }, onComments = {})
                    }
                    item { SectionTitle("Comments", Modifier.padding(start = 16.dp, top = 18.dp, bottom = 8.dp)) }
                    if (!commentsLoaded && p.commentCount > 0) {
                        item { Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp)) } }
                    } else if (comments.isEmpty()) {
                        item { Text("No comments yet.", color = Color.White.copy(alpha = 0.45f), fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp)) }
                    }
                    items(comments, key = { it.id }) { c ->
                        PostCommentRow(c, onOpenPerson, onDelete = { deleting = c }, onReport = { reporting = ReportTarget("comment", c.id) },
                            modifier = Modifier.padding(horizontal = 16.dp))
                    }
                }
                missing -> item {
                    EmptyState(Icons.AutoMirrored.Outlined.Comment, tr("This post is no longer available."), "")
                }
                else -> item { PostSkeleton() }
            }
        }
        if (post != null) CommentInputBar(draft, { draft = it }, sending) { send() }
    }

    reporting?.let { ReportSheet(it) { reporting = null } }
    deleting?.let { c ->
        ConfirmAlert(tr("Delete this comment?"), null, tr("Delete"), onConfirm = {
            scope.launch { runCatching { CommunityStore.deleteComment(c.id) }; load() }
        }, onDismiss = { deleting = null })
    }
    ErrorAlert(error) { error = null }
}

/** Back button and a title, for the pages pushed inside the Community tab. */
@Composable
fun PageBar(title: String, onBack: () -> Unit, titleAlpha: Float = 1f, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, tr("Back"), onClick = onBack)
        RawText(title, color = Color.White.copy(alpha = titleAlpha), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { trailing() }
    }
}

// MARK: - Comments

/** One comment: picture, name, when, the text, and delete / report. */
@Composable
fun PostCommentRow(c: PostComment, onOpenPerson: (String) -> Unit, onDelete: () -> Unit, onReport: () -> Unit, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    val canReport = !c.isMine && !c.author.isOfficial
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        UserAvatar(c.author.avatarUrl, c.author.initials, 32.dp, Modifier.clickable(enabled = !c.isMine) { onOpenPerson(c.author.userId) })
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RawText(c.author.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(6.dp))
                RawText(relativeTime(c.createdAt), color = Color.White.copy(alpha = 0.4f), fontSize = 11.sp)
            }
            RawText(c.text, color = Color.White.copy(alpha = 0.88f), fontSize = 14.sp)
        }
        if (c.canDelete || canReport) Box {
            Box(Modifier.size(28.dp).clickable { menu = true }, contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.MoreHoriz, tr("More"), tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(16.dp))
            }
            TrackstarMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (c.canDelete) MenuItem("Delete comment", Icons.Filled.Delete, destructive = true) { menu = false; onDelete() }
                if (canReport) MenuItem("Report comment", Icons.Filled.Flag) { menu = false; onReport() }
            }
        }
    }
}

/** "Add a comment…" and the send button. */
@Composable
fun CommentInputBar(draft: String, onDraft: (String) -> Unit, sending: Boolean, onSend: () -> Unit) {
    val empty = draft.isBlank()
    Row(Modifier.fillMaxWidth().background(Color(0xFF14141C)).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.08f)).padding(horizontal = 14.dp, vertical = 10.dp)) {
            if (draft.isEmpty()) Text("Add a comment…", color = Color.White.copy(alpha = 0.4f), fontSize = 15.sp)
            BasicTextField(draft, onDraft, textStyle = TextStyle(color = Color.White, fontSize = 15.sp), maxLines = 4,
                cursorBrush = SolidColor(TrackstarAccent), modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(40.dp).clip(CircleShape).background(if (empty) TrackstarAccent.copy(alpha = 0.4f) else TrackstarAccent)
            .clickable(enabled = !empty && !sending, onClick = onSend), contentAlignment = Alignment.Center) {
            if (sending) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            else Icon(Icons.Filled.ArrowUpward, tr("Send"), tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

/** A post's comments in a sheet (from the comment button in the feed), with the field to add one. */
@Composable
fun CommentsSheet(
    postId: String,
    expected: Int,
    gate: GuidelinesGate,
    onOpenPerson: (String) -> Unit,
    onCountChanged: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var comments by remember { mutableStateOf(CommunityStore.cachedComments(postId)) }
    var draft by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reporting by remember { mutableStateOf<ReportTarget?>(null) }
    var deleting by remember { mutableStateOf<PostComment?>(null) }

    suspend fun load() {
        comments = runCatching { CommunityStore.comments(postId) }.getOrNull() ?: comments ?: emptyList()
    }
    LaunchedEffect(postId) { load() }

    CommunitySheet(onDismiss = onDismiss, fullHeight = false) {
        Text("Comments", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp, bottom = 10.dp))
        LazyColumn(Modifier.weight(1f, fill = false).padding(horizontal = 16.dp)) {
            val list = comments
            if (list == null) items(minOf(maxOf(expected, 1), 6)) { RowSkeleton(); Spacer(Modifier.height(8.dp)) }
            else if (list.isEmpty()) item {
                Text("No comments yet.", color = Color.White.copy(alpha = 0.45f), fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 30.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            else items(list, key = { it.id }) { c ->
                PostCommentRow(c, onOpenPerson, onDelete = { deleting = c }, onReport = { reporting = ReportTarget("comment", c.id) })
            }
        }
        CommentInputBar(draft, { draft = it }, sending) {
            val text = draft.trim()
            if (text.isNotEmpty()) gate.require {
                sending = true
                scope.launch {
                    try {
                        val c = CommunityStore.comment(postId, text)
                        comments = comments.orEmpty() + c
                        draft = ""
                        onCountChanged(comments?.size ?: 0)
                    } catch (e: Exception) { error = communityErrorMessage(e, gate) }
                    sending = false
                }
            }
        }
    }
    reporting?.let { ReportSheet(it) { reporting = null } }
    deleting?.let { c ->
        ConfirmAlert(tr("Delete this comment?"), null, tr("Delete"), onConfirm = {
            scope.launch {
                runCatching { CommunityStore.deleteComment(c.id) }
                load()
                comments?.let { onCountChanged(it.size) }
            }
        }, onDismiss = { deleting = null })
    }
    ErrorAlert(error) { error = null }
}

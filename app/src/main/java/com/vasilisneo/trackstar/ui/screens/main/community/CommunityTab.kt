package com.vasilisneo.trackstar.ui.screens.main.community

// The Community tab: Feed (posts from my communities and people I follow), Discover (search
// communities and people, suggestions) and My page, as swipeable pages under glass tab pills. A
// community's page and a post's page open on top inside the tab. Joining, posting and creating ask
// for the community guidelines once first. Mirrors iOS's CommunityTabView.swift / CommunityDetailView.swift.

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import coil.compose.AsyncImage
import com.vasilisneo.trackstar.data.api.CommunityPost
import com.vasilisneo.trackstar.data.api.CommunitySummary
import com.vasilisneo.trackstar.data.api.FollowStatus
import com.vasilisneo.trackstar.data.api.PersonCard
import com.vasilisneo.trackstar.data.community.CommunityException
import com.vasilisneo.trackstar.data.community.CommunityStore
import com.vasilisneo.trackstar.ui.components.ProfileAvatarButton
import com.vasilisneo.trackstar.ui.components.tabBarContentBottomPadding
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.screens.main.activity.icon
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.theme.trackstarBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.material3.Text as RawText

private enum class Section(val title: String) { Feed("Feed"), Discover("Discover"), Mine("My page") }

/** The whole tab: the three pages, with community and post pages pushed on top. */
@Composable
fun CommunityTab(userInitials: String, onProfileClick: () -> Unit) {
    val nav = rememberNavController()
    val gate = remember { GuidelinesGate() }
    var person by remember { mutableStateOf<String?>(null) }
    val pendingRoute by CommunityStore.pendingRoute.collectAsState()
    var selectMine by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        // The guidelines flag from the profile, then my communities and the feed together.
        runCatching { com.vasilisneo.trackstar.data.api.NetworkClient.profileApi.getProfile().body() }.getOrNull()
            ?.communityTermsAccepted?.let { CommunityStore.setTermsAccepted(it) }
        launch { CommunityStore.refreshMine() }
        launch { CommunityStore.refreshFeed() }
    }
    // A tapped push or link: open what it points at.
    LaunchedEffect(pendingRoute) {
        val route = pendingRoute ?: return@LaunchedEffect
        CommunityStore.pendingRoute.value = null
        nav.popBackStack("home", inclusive = false)
        when (route) {
            is CommunityStore.Route.Community -> nav.navigate("community/${route.id}")
            is CommunityStore.Route.Post -> nav.navigate("post/${route.id}")
            is CommunityStore.Route.Person -> person = route.id
            CommunityStore.Route.MyPosts -> selectMine++
        }
    }

    NavHost(nav, startDestination = "home", modifier = Modifier.fillMaxSize()) {
        composable("home") {
            CommunityHome(userInitials, onProfileClick, gate, selectMine,
                onOpenCommunity = { nav.navigate("community/$it") },
                onOpenPost = { nav.navigate("post/$it") },
                onOpenPerson = { person = it })
        }
        composable("community/{id}") { entry ->
            CommunityDetailScreen(entry.arguments?.getString("id").orEmpty(), gate,
                onBack = { nav.popBackStack() }, onOpenPost = { nav.navigate("post/$it") }, onOpenPerson = { person = it })
        }
        composable("post/{id}") { entry ->
            PostDetailScreen(entry.arguments?.getString("id").orEmpty(), gate, onBack = { nav.popBackStack() },
                onOpenCommunity = { nav.navigate("community/$it") }, onOpenPerson = { person = it })
        }
    }
    person?.let { id -> PersonSheet(id, gate, { person = null }, onOpenPost = { person = null; nav.navigate("post/$it") }) }
    GuidelinesHost(gate)
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun CommunityHome(
    userInitials: String,
    onProfileClick: () -> Unit,
    gate: GuidelinesGate,
    selectMine: Int,
    onOpenCommunity: (String) -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenPerson: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState { Section.entries.size }
    val section = Section.entries[pager.currentPage]
    val mine by CommunityStore.mine.collectAsState()
    val hasJoined = mine.any { it.isMember }
    var creating by remember { mutableStateOf(false) }
    var composing by remember { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current

    fun select(s: Section) { scope.launch { pager.animateScrollToPage(s.ordinal) } }
    LaunchedEffect(selectMine) { if (selectMine > 0) select(Section.Mine) }
    LaunchedEffect(pager.currentPage) { focus.clearFocus() }

    Column(Modifier.fillMaxSize().trackstarBackground().statusBarsPadding()) {
        // Top bar: profile, and + (a post in the feed, a community in Discover, either on My page).
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ProfileAvatarButton(initials = userInitials, onClick = onProfileClick)
            Spacer(Modifier.weight(1f))
            Box {
                RoundIconButton(Icons.Filled.Add, tr("Add")) {
                    when (section) {
                        // No community to post in yet: find one first.
                        Section.Feed -> if (hasJoined) gate.require { composing = true } else select(Section.Discover)
                        Section.Discover -> gate.require { creating = true }
                        Section.Mine -> addMenu = true
                    }
                }
                TrackstarMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                    if (hasJoined) MenuItem("New post", Icons.Outlined.Edit) { addMenu = false; gate.require { composing = true } }
                    MenuItem("Create community", CommunityIcon) { addMenu = false; gate.require { creating = true } }
                }
            }
        }
        // Tab pills: they slide away while scrolling down the page (more room for posts) and come
        // back when scrolling up, or on another page.
        var tabsHidden by remember { mutableStateOf(false) }
        LaunchedEffect(pager.currentPage) { tabsHidden = false }
        val hideOnScroll = remember {
            object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                var travel = 0f
                override fun onPreScroll(available: androidx.compose.ui.geometry.Offset,
                                         source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                    val dy = available.y
                    // Reset when the direction changes, so a small wobble doesn't flip them.
                    if ((dy < 0) != (travel < 0)) travel = 0f
                    travel += dy
                    if (travel < -60f && !tabsHidden) tabsHidden = true
                    if (travel > 60f && tabsHidden) tabsHidden = false
                    return androidx.compose.ui.geometry.Offset.Zero
                }
            }
        }
        androidx.compose.animation.AnimatedVisibility(!tabsHidden,
            enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Section.entries.forEach { s ->
                val selected = s == section
                Text(s.title, color = if (selected) Color.White else Color.White.copy(alpha = 0.4f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, modifier = Modifier.clip(CircleShape)
                        .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { select(s) }.padding(horizontal = 16.dp, vertical = 10.dp))
            }
        }
        }
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()
            .nestedScroll(hideOnScroll), beyondViewportPageCount = 1) { page ->
            when (Section.entries[page]) {
                Section.Feed -> FeedPage(gate, hasJoined, onDiscover = { select(Section.Discover) }, onOpenPost, onOpenCommunity, onOpenPerson)
                Section.Discover -> DiscoverPage(gate, onOpenCommunity, onOpenPerson)
                Section.Mine -> MyPage(gate, onOpenPost, onOpenCommunity, onOpenPerson, onDiscover = { select(Section.Discover) })
            }
        }
    }
    if (composing) PostComposerSheet(null, null, gate) { composing = false }
    if (creating) EditCommunitySheet(null, gate, onSaved = { c -> creating = false; onOpenCommunity(c.id) }, onDismiss = { creating = false })
}

/** A page that refreshes when pulled down; content scrolls under the floating tab bar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RefreshingList(onRefresh: suspend () -> Unit, onNearEnd: (() -> Unit)? = null,
                           list: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(), topPadding: androidx.compose.ui.unit.Dp = 8.dp,
                           content: LazyListScope.() -> Unit) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    if (onNearEnd != null) {
        val nearEnd by remember { derivedStateOf {
            val last = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            list.layoutInfo.totalItemsCount > 0 && last >= list.layoutInfo.totalItemsCount - 3
        } }
        LaunchedEffect(nearEnd) { if (nearEnd) onNearEnd() }
    }
    com.vasilisneo.trackstar.ui.components.LogoPullToRefreshBox(isRefreshing = refreshing, onRefresh = {
        refreshing = true
        scope.launch { onRefresh(); refreshing = false }
    }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = topPadding, bottom = tabBarContentBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}

// MARK: - Feed

@Composable
private fun FeedPage(
    gate: GuidelinesGate,
    hasJoined: Boolean,
    onDiscover: () -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenCommunity: (String) -> Unit,
    onOpenPerson: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val feed by CommunityStore.feed.collectAsState()
    val loaded by CommunityStore.hasLoadedFeed.collectAsState()
    RefreshingList(onRefresh = { CommunityStore.refreshFeed() }, onNearEnd = { scope.launch { CommunityStore.loadMoreFeed() } }) {
        if (feed.isEmpty() && loaded) item {
            EmptyState(Icons.AutoMirrored.Outlined.Chat, tr("Nothing here yet"),
                tr(if (hasJoined) "Posts from your communities show up here. Share a run or a workout to get things going."
                   else "Join a community to see its posts here."),
                if (hasJoined) null else tr("Discover communities") to onDiscover)
        } else if (!loaded) {
            item { PostSkeleton() }; item { PostSkeleton(photo = false) }
        }
        items(feed, key = { it.id }) { post ->
            PostCard(post, gate, showCommunity = true, onOpen = { onOpenPost(post.id) }, onOpenCommunity = { onOpenCommunity(post.communityId) },
                onOpenPerson = onOpenPerson, onChanged = { CommunityStore.replace(it) }, onDeleted = {})
        }
    }
}

// MARK: - Discover

@Composable
private fun DiscoverPage(gate: GuidelinesGate, onOpenCommunity: (String) -> Unit, onOpenPerson: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<CommunitySummary>>(emptyList()) }
    var people by remember { mutableStateOf<List<PersonCard>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current

    suspend fun search() {
        searching = true
        val q = query
        val c = runCatching { CommunityStore.discover(q) }.getOrNull()
        val p = if (q.length >= 2) runCatching { CommunityStore.searchPeople(q) }.getOrNull() else emptyList()
        if (q == query) { if (c != null) results = c; people = p.orEmpty() }
        searching = false
    }
    LaunchedEffect(query) { delay(350); search() }

    RefreshingList(onRefresh = { search() }) {
        item {
            Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.08f)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Search, null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Search communities and people", color = Color.White.copy(alpha = 0.4f), fontSize = 16.sp)
                    BasicTextField(query, { query = it }, singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                        cursorBrush = SolidColor(TrackstarAccent), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); scope.launch { search() } }), modifier = Modifier.fillMaxWidth())
                }
                if (query.isNotEmpty()) Icon(Icons.Filled.Cancel, tr("Clear"), tint = Color.White.copy(alpha = 0.4f),
                    modifier = Modifier.size(20.dp).clickable { query = "" })
            }
        }
        if (query.isEmpty()) item { SuggestedPeople(onOpenPerson) }
        else if (people.isNotEmpty()) {
            item { Text("People", color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 16.dp)) }
            items(people, key = { "p-" + it.userId }) { p ->
                Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.05f)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clickable { onOpenPerson(p.userId) }, verticalAlignment = Alignment.CenterVertically) {
                        UserAvatar(p.avatarUrl, p.initials, 42.dp)
                        Spacer(Modifier.width(12.dp))
                        RawText(p.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                    if (!p.isMe) FollowButton(p.follow, compact = true) {
                        scope.launch {
                            toggleFollow(p.userId, p.follow)?.let { u -> people = people.map { if (it.userId == p.userId) it.copy(followStatus = u.followStatus) else it } }
                        }
                    }
                }
            }
        }
        if (query.isNotEmpty() && results.isNotEmpty()) item {
            Text("Communities", color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
        if (searching && results.isEmpty() && people.isEmpty()) {
            item { SkeletonBlock(height = 260.dp, corner = 22.dp, modifier = Modifier.padding(horizontal = 16.dp)) }
        } else if (results.isEmpty() && people.isEmpty()) item {
            EmptyState(Icons.Filled.Search, tr(if (query.isEmpty()) "No communities found" else "Nothing found"),
                tr("Try another name — or create the community yourself."))
        }
        items(results, key = { "c-" + it.id }) { c ->
            Box(Modifier.padding(horizontal = 16.dp)) {
                CommunityCard(c, onClick = { onOpenCommunity(c.id) }) {
                    JoinChip(c) {
                        gate.require {
                            scope.launch {
                                runCatching { CommunityStore.join(c.id) }
                                    .onSuccess { u -> results = results.map { if (it.id == c.id) u else it } }
                                    .onFailure { error = communityErrorMessage(it, gate) }
                            }
                        }
                    }
                }
            }
        }
    }
    ErrorAlert(error) { error = null }
}

/** "Suggested for you" across the top of Discover: your coach / athletes and people from your
 *  communities. Shown only once there are enough people for a row (≥ 10). */
@Composable
private fun SuggestedPeople(onOpen: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var people by remember { mutableStateOf<List<PersonCard>>(emptyList()) }
    val status = remember { androidx.compose.runtime.mutableStateMapOf<String, FollowStatus>() }
    LaunchedEffect(Unit) { runCatching { CommunityStore.suggestions() }.getOrNull()?.let { people = it } }
    if (people.size < 10) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Suggested for you", color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 16.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            people.forEach { p ->
                val s = status[p.userId] ?: p.follow
                Column(Modifier.width(140.dp).clip(RoundedCornerShape(18.dp)).background(CardFill).padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.clickable { onOpen(p.userId) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        UserAvatar(p.avatarUrl, p.initials, 64.dp)
                        RawText(p.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        RawText(when (p.reason) {
                            "coach" -> tr("Your coach")
                            "athlete" -> tr("Your athlete")
                            else -> if (p.sharedCommunities > 1) trf("In %s of your communities", "${p.sharedCommunities}") else tr("In your community")
                        }, color = Color.White.copy(alpha = 0.45f), fontSize = 11.sp, maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.height(28.dp))
                    }
                    FollowButton(s, compact = true) { scope.launch { toggleFollow(p.userId, s)?.let { status[p.userId] = it.follow } } }
                }
            }
        }
    }
}

// MARK: - My page

@Composable
private fun MyPage(gate: GuidelinesGate, onOpenPost: (String) -> Unit, onOpenCommunity: (String) -> Unit,
                   onOpenPerson: (String) -> Unit, onDiscover: () -> Unit) {
    val scope = rememberCoroutineScope()
    val me by CommunityStore.me.collectAsState()
    val mine by CommunityStore.mine.collectAsState()
    val loadedMine by CommunityStore.hasLoadedMine.collectAsState()
    val posts by CommunityStore.myPosts.collectAsState()
    val loadedPosts by CommunityStore.hasLoadedMyPosts.collectAsState()
    var grid by com.vasilisneo.trackstar.ui.util.rememberBooleanPref("myPageGrid", true)
    var list by remember { mutableStateOf<PeopleList?>(null) }
    var savingPhoto by remember { mutableStateOf(false) }
    var photoMenu by remember { mutableStateOf(false) }
    var privacyMenu by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun savePhoto(uri: Uri?) {
        savingPhoto = true
        scope.launch {
            runCatching { CommunityStore.setAvatar(uri) }.onFailure { error = communityErrorMessage(it, null) }
            savingPhoto = false
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) savePhoto(uri) }
    LaunchedEffect(Unit) { launch { CommunityStore.refreshMe() }; launch { CommunityStore.refreshMyPosts() } }

    RefreshingList(onRefresh = {
        CommunityStore.refreshMine(); CommunityStore.refreshMe(); CommunityStore.refreshMyPosts()
    }, onNearEnd = { scope.launch { CommunityStore.loadMoreMyPosts() } }) {
        // Profile row
        item {
            val m = me
            if (m == null) RowSkeleton()
            else Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box {
                    Box(Modifier.clickable { photoMenu = true }) {
                        UserAvatar(m.avatarUrl, m.initials, 76.dp)
                        if (savingPhoto) Box(Modifier.size(76.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        }
                        Box(Modifier.align(Alignment.BottomEnd).size(24.dp).clip(CircleShape).background(TrackstarAccent), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.CameraAlt, tr("Change photo"), tint = Color.White, modifier = Modifier.size(12.dp))
                        }
                    }
                    TrackstarMenu(expanded = photoMenu, onDismissRequest = { photoMenu = false }) {
                        MenuItem(if (m.avatarUrl == null) "Add a photo" else "Change photo", Icons.Filled.Photo) {
                            photoMenu = false; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                        if (m.avatarUrl != null) MenuItem("Remove photo", Icons.Filled.Delete, destructive = true) { photoMenu = false; savePhoto(null) }
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RawText(m.name, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Stat(m.postCount ?: 0, tr("Posts"), null)
                        Stat(m.followerCount ?: 0, tr("Followers")) { list = PeopleList(PeopleList.Kind.Followers, m.userId, m.followerCount) }
                        Stat(m.followingCount ?: 0, followingCountLabel()) { list = PeopleList(PeopleList.Kind.Following, m.userId, m.followingCount) }
                    }
                    // A small Public / Private chip; tapping it switches.
                    val isPrivate = m.isPrivate == true
                    Box {
                        Row(Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).clickable { privacyMenu = true }
                            .padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (isPrivate) Icons.Filled.Lock else Icons.Filled.Public, null, tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(if (isPrivate) "Private" else "Public", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Icon(Icons.Filled.ExpandMore, null, tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(14.dp))
                        }
                        TrackstarMenu(expanded = privacyMenu, onDismissRequest = { privacyMenu = false }) {
                            MenuItem("Public", Icons.Filled.Public) { privacyMenu = false; scope.launch { runCatching { CommunityStore.setPrivate(false) }.onFailure { error = communityErrorMessage(it, null) } } }
                            MenuItem("Private", Icons.Outlined.Lock) { privacyMenu = false; scope.launch { runCatching { CommunityStore.setPrivate(true) }.onFailure { error = communityErrorMessage(it, null) } } }
                        }
                    }
                }
            }
        }
        me?.requestCount?.takeIf { it > 0 }?.let { n ->
            item {
                Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TrackstarAccent.copy(alpha = 0.25f))
                    .clickable { list = PeopleList(PeopleList.Kind.Requests, me!!.userId, n) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.HowToReg, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    RawText(if (n == 1) tr("1 follow request") else trf("%s follow requests", "$n"), color = Color.White, fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, null, tint = Color.White, modifier = Modifier.size(12.dp))
                }
            }
        }
        // My communities
        item { SectionTitle("My communities", Modifier.padding(horizontal = 16.dp).padding(top = 4.dp)) }
        item {
            if (mine.isEmpty() && loadedMine) {
                Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardFill).clickable(onClick = onDiscover).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(CommunityIcon, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Find a community to join", color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(12.dp))
                }
            } else {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (mine.isEmpty()) SkeletonBlock(250.dp, 170.dp, 18.dp)
                    mine.forEach { c -> MiniCommunityCard(c) { onOpenCommunity(c.id) } }
                }
            }
        }
        // My posts
        item {
            Row(Modifier.padding(horizontal = 16.dp).padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("My posts", Modifier.weight(1f))
                Box(Modifier.size(34.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).clickable { grid = !grid }, contentAlignment = Alignment.Center) {
                    Icon(if (grid) Icons.Filled.ViewAgenda else Icons.Filled.GridView, tr(if (grid) "Show as list" else "Show as grid"),
                        tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
                }
            }
        }
        when {
            posts.isEmpty() && loadedPosts -> item {
                EmptyState(Icons.Filled.Edit, tr("No posts yet"), tr("Share a run, a workout or a photo in one of your communities and it shows up here."))
            }
            !loadedPosts -> item { PostGrid((me?.postCount ?: 3).coerceIn(0, 9), null) {} }
            grid -> {
                // Rows of three squares, edge to edge.
                items(posts.chunked(3), key = { row -> row.first().id }) { row -> PostGrid(row.size, row, onOpenPost) }
            }
            else -> items(posts, key = { it.id }) { post ->
                PostCard(post, gate, showCommunity = true, onOpen = { onOpenPost(post.id) }, onOpenCommunity = { onOpenCommunity(post.communityId) },
                    onOpenPerson = onOpenPerson, onChanged = { CommunityStore.replace(it) }, onDeleted = {})
            }
        }
    }
    list?.let { PeopleListSheet(it, gate) { list = null; scope.launch { CommunityStore.refreshMe() } } }
    ErrorAlert(error) { error = null }
}

@Composable
private fun Stat(n: Int, label: String, onClick: (() -> Unit)?) {
    Row(Modifier.clickable(enabled = onClick != null) { onClick?.invoke() }, verticalAlignment = Alignment.Bottom) {
        RawText("$n", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(4.dp))
        RawText(label, color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp)
    }
}

/** One row of the posts grid (three squares); placeholders while `posts` is null. */
@Composable
private fun PostGrid(count: Int, posts: List<CommunityPost>?, onOpen: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(3) { i ->
            Box(Modifier.weight(1f).aspectRatio(1f)) {
                val post = posts?.getOrNull(i)
                when {
                    post != null -> PostTile(post, Modifier.fillMaxSize().clickable { onOpen(post.id) })
                    posts == null && i < count -> SkeletonBlock(height = 200.dp, corner = 0.dp, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}

/** A post as a square in the grid: its first photo, else its route, else what it shared. */
@Composable
private fun PostTile(post: CommunityPost, modifier: Modifier) {
    Box(modifier.background(CardFill), contentAlignment = Alignment.Center) {
        val a = post.attachment
        when {
            post.images.isNotEmpty() -> AsyncImage(model = post.images.first(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            post.route.isNotEmpty() -> com.vasilisneo.trackstar.ui.screens.main.activity.RouteSketch(post.route, Modifier.fillMaxSize().padding(14.dp))
            a != null -> Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val type = a.activityType?.let { raw -> com.vasilisneo.trackstar.data.activity.ActivityType.entries.firstOrNull { it.raw == raw } }
                Icon(if (a.isActivity) (type ?: com.vasilisneo.trackstar.data.activity.ActivityType.Run).icon() else Icons.Filled.FitnessCenter,
                    null, tint = TrackstarAccent, modifier = Modifier.size(24.dp))
                RawText(a.title ?: "", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, textAlign = TextAlign.Center)
            }
            else -> RawText(post.text, color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, maxLines = 6,
                modifier = Modifier.fillMaxSize().padding(8.dp))
        }
        if (post.images.size > 1) Icon(Icons.Filled.GridView, null, tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(7.dp).size(14.dp))
    }
}

// MARK: - Community page

/** A community's page: cover, name, join / request / joined, its wall of posts, and the owner's
 *  tools (edit, members and requests, invite, delete). */
@Composable
fun CommunityDetailScreen(
    communityId: String,
    gate: GuidelinesGate,
    onBack: () -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenPerson: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("trackstar_prefs", android.content.Context.MODE_PRIVATE) }
    // Opened from a list: show what the list had while the page refreshes.
    var community by remember { mutableStateOf(CommunityStore.seen(communityId)) }
    var posts by remember { mutableStateOf<List<CommunityPost>>(emptyList()) }
    var nextBefore by remember { mutableStateOf<String?>(null) }
    var postsLocked by remember { mutableStateOf(false) }
    var loadedPosts by remember { mutableStateOf(false) }
    var missing by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var composing by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var showMembers by remember { mutableStateOf(false) }
    var showInvite by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf<ReportTarget?>(null) }
    var menu by remember { mutableStateOf(false) }
    /** Pinned posts this person closed with ✕: they go back in line by date. */
    var dismissedPins by remember { mutableStateOf(prefs.getString("community.dismissedPins", "")!!.split(',').filter { it.isNotEmpty() }) }

    suspend fun loadPosts(reset: Boolean) {
        if (!reset && nextBefore == null) return
        val before = if (reset) null else nextBefore
        if (!reset) nextBefore = null
        try {
            val page = CommunityStore.wall(communityId, before)
            val fresh = page.posts.orEmpty()
            posts = if (reset) fresh else posts + fresh.filter { p -> posts.none { it.id == p.id } }
            nextBefore = page.nextBefore
            postsLocked = false
        } catch (e: CommunityException) {
            if (e.status == 403 || e.code != "offline") postsLocked = true
        }
        loadedPosts = true
    }
    suspend fun load() {
        runCatching { CommunityStore.detail(communityId) }.onSuccess { community = it; loadPosts(true) }.onFailure { missing = true }
    }
    LaunchedEffect(communityId) { load() }

    // The server puts the pinned post first; once closed it sits among the others by date.
    val shown = remember(posts, dismissedPins) {
        val first = posts.firstOrNull()
        if (first == null || !first.isPinned || first.id !in dismissedPins) posts
        else {
            val rest = posts.drop(1).toMutableList()
            val i = rest.indexOfFirst { it.createdAt < first.createdAt }.let { if (it < 0) rest.size else it }
            rest.add(i, first); rest
        }
    }

    // The bar's buttons: new post, invite, and the ⋯ menu.
    val communityActions: @Composable () -> Unit = {
        community?.let { c ->
            if (c.isMember) RoundIconButton(Icons.Outlined.Edit, tr("New post")) { gate.require { composing = true } }
            if (c.inviteLink != null) RoundIconButton(Icons.Filled.PersonAdd, tr("Invite")) { showInvite = true }
            Box {
                RoundIconButton(Icons.Filled.MoreHoriz, tr("More")) { menu = true }
                TrackstarMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (c.isOwner) MenuItem("Edit community", Icons.Filled.Edit) { menu = false; editing = true }
                    if (c.isMember) {
                        MenuItem("Members", Icons.Filled.Groups) { menu = false; showMembers = true }
                        MenuItem(if (c.notifyPosts) "Turn off post notifications" else "Notify me about new posts",
                            if (c.notifyPosts) Icons.Filled.NotificationsOff else Icons.Filled.Notifications) {
                            menu = false
                            scope.launch { runCatching { CommunityStore.setNotifyPosts(c.id, !c.notifyPosts) }.getOrNull()?.let { community = it } }
                        }
                    }
                    if (!c.isOwner && !c.isOfficial) MenuItem("Report community", Icons.Filled.Flag) { menu = false; reporting = ReportTarget("community", c.id) }
                    if (c.isMember) MenuItem("Leave community", Icons.Filled.Logout, destructive = true) { menu = false; confirmLeave = true }
                    if (c.isOwner) MenuItem("Delete community", Icons.Filled.Delete, destructive = true) { menu = false; confirmDelete = true }
                }
            }
        }
    }
    // A cover runs edge to edge behind the status bar and the bar; the bar fills in and shows the
    // name once the cover has scrolled under it. Without one, the bar sits above the page as usual.
    val list = rememberLazyListState()
    val hasCover = community?.coverUrl != null
    val density = androidx.compose.ui.platform.LocalDensity.current
    var pageWidth by remember { mutableStateOf(0) }
    val barProgress by remember(hasCover) { derivedStateOf {
        if (!hasCover) 1f
        else if (list.firstVisibleItemIndex > 0) 1f
        else {
            val start = pageWidth / 1.15f - with(density) { 150.dp.toPx() }
            ((list.firstVisibleItemScrollOffset - start) / with(density) { 60.dp.toPx() }).coerceIn(0f, 1f)
        }
    } }
    Box(Modifier.fillMaxSize().trackstarBackground().onSizeChanged { pageWidth = it.width }) {
    Column(Modifier.fillMaxSize().then(if (hasCover) Modifier else Modifier.statusBarsPadding())) {
        if (!hasCover) PageBar(community?.name ?: "", onBack) { communityActions() }
        RefreshingList(onRefresh = { load() }, onNearEnd = { scope.launch { loadPosts(false) } }, list = list,
            topPadding = if (hasCover) 0.dp else 8.dp) {
            val c = community
            when {
                c != null -> {
                    c.coverUrl?.let { url ->
                        item {
                            Box(Modifier.fillMaxWidth().aspectRatio(1.15f).background(CardFill)) {
                                AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                // A shade at the top keeps the status bar and the bar's buttons readable.
                                Box(Modifier.fillMaxWidth().height(140.dp).background(
                                    androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent))))
                            }
                        }
                    }
                    item { Header(c, working, onMembers = { showMembers = true }, onJoin = {
                        if (c.isPending) scope.launch { runCatching { CommunityStore.leave(c.id) }; load() }
                        else gate.require {
                            working = true
                            scope.launch {
                                runCatching { CommunityStore.join(communityId) }
                                    .onSuccess { community = it; loadPosts(true) }
                                    .onFailure { error = communityErrorMessage(it, gate) }
                                working = false
                            }
                        }
                    }) }
                    when {
                        !loadedPosts -> { item { PostSkeleton() }; item { PostSkeleton(photo = false) } }
                        postsLocked -> item {
                            EmptyState(Icons.Outlined.Lock, "", tr("Only members can see the posts in this community."))
                        }
                        posts.isEmpty() -> item {
                            Text(if (c.isMember) "No posts yet — be the first." else "No posts yet.", color = Color.White.copy(alpha = 0.45f),
                                fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 30.dp))
                        }
                    }
                    items(shown, key = { it.id }) { post ->
                        val onTop = post.isPinned && post.id == shown.firstOrNull()?.id && post.id !in dismissedPins
                        PostCard(post, gate, onOpen = { onOpenPost(post.id) }, onOpenPerson = onOpenPerson,
                            onChanged = { u -> posts = posts.map { if (it.id == u.id) u else it }; CommunityStore.replace(u) },
                            onDeleted = { id -> posts = posts.filter { it.id != id } },
                            onPinChanged = { scope.launch { loadPosts(true) } },
                            pinnedOnTop = onTop,
                            onDismissPin = {
                                // Keep the list short: only the most recent few matter.
                                dismissedPins = (dismissedPins.filter { it != post.id }.takeLast(49) + post.id)
                                prefs.edit().putString("community.dismissedPins", dismissedPins.joinToString(",")).apply()
                            })
                    }
                }
                missing -> item { EmptyState(CommunityIcon, tr("This community is no longer available."), "") }
                else -> {
                    item { SkeletonBlock(height = 300.dp, corner = 0.dp) }
                    item { Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SkeletonBlock(200.dp, 26.dp); SkeletonBlock(140.dp, 12.dp) } }
                    item { PostSkeleton() }
                }
            }
        }
    }
    if (hasCover) Box(Modifier.fillMaxWidth().background(com.vasilisneo.trackstar.ui.theme.TrackstarBackground.copy(alpha = barProgress * 0.96f)).statusBarsPadding()) {
        PageBar(community?.name ?: "", onBack, titleAlpha = barProgress) { communityActions() }
    }
    }

    val c = community
    if (composing && c != null) PostComposerSheet(c, null, gate) { composing = false; scope.launch { loadPosts(true) } }
    if (editing && c != null) EditCommunitySheet(c, gate, onSaved = { community = it; editing = false }, onDismiss = { editing = false })
    if (showMembers && c != null) CommunityMembersSheet(c, gate) { showMembers = false; scope.launch { load() } }
    if (showInvite && c?.inviteLink != null) CommunityInviteSheet(c, c.inviteLink) { showInvite = false }
    reporting?.let { ReportSheet(it) { reporting = null } }
    if (confirmLeave) ConfirmAlert(tr("Leave this community?"),
        tr(if (c?.isOwner == true) "The member who joined first becomes the owner. If you're the only member, the community is deleted."
           else "You'll stop seeing its posts."), tr("Leave"),
        onConfirm = { scope.launch { runCatching { CommunityStore.leave(communityId) }.onSuccess { onBack() }.onFailure { error = communityErrorMessage(it, gate) } } },
        onDismiss = { confirmLeave = false })
    if (confirmDelete) ConfirmAlert(tr("Delete this community?"), tr("All its posts are deleted too. This can't be undone."), tr("Delete"),
        onConfirm = { scope.launch { runCatching { CommunityStore.delete(communityId) }.onSuccess { onBack() }.onFailure { error = communityErrorMessage(it, gate) } } },
        onDismiss = { confirmDelete = false })
    ErrorAlert(error) { error = null }
}

@Composable
private fun Header(c: CommunitySummary, working: Boolean, onMembers: () -> Unit, onJoin: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            RawText(c.name, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            c.description?.takeIf { it.isNotEmpty() }?.let { RawText(it, color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (c.isClosed) Icons.Filled.Lock else Icons.Filled.Public, null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(6.dp))
                RawText("${tr(if (c.isClosed) "Closed" else "Open")} · ${membersLabel(c.memberCount)}", color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp)
            }
        }
        if (c.isOwner && c.pendingCount > 0) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(TrackstarAccent.copy(alpha = 0.25f)).clickable(onClick = onMembers).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.HowToReg, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                RawText(if (c.pendingCount == 1) tr("1 request to join") else trf("%s requests to join", "${c.pendingCount}"),
                    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, null, tint = Color.White, modifier = Modifier.size(12.dp))
            }
        }
        if (!c.isMember) {
            AccentButton(tr(if (c.isPending) "Cancel request" else if (c.isClosed) "Ask to join" else "Join community"), working = working,
                fill = if (c.isPending) Color.White.copy(alpha = 0.1f) else TrackstarAccent, onClick = onJoin)
            if (c.isPending) Text("The owner will see your request.", color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}

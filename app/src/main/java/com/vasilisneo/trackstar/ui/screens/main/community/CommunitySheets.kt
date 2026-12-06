package com.vasilisneo.trackstar.ui.screens.main.community

// Writing a post, the community guidelines, reporting, someone's profile (follow / block / report),
// creating and editing a community, its members and invite, the people lists and joining from an
// invite link. Mirrors iOS's CommunitySheets.swift, CommunityDetailView.swift (sheets) and PeopleViews.swift.

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.vasilisneo.trackstar.data.api.RecordedActivity
import com.vasilisneo.trackstar.data.api.WorkoutSessionResponse
import com.vasilisneo.trackstar.data.api.ActualPerformance
import com.vasilisneo.trackstar.data.api.PostExercise
import com.vasilisneo.trackstar.data.api.PostSet
import com.vasilisneo.trackstar.data.activity.ActivityFormat
import com.vasilisneo.trackstar.data.activity.activityType
import com.vasilisneo.trackstar.data.activity.displayTitle
import com.vasilisneo.trackstar.data.activity.isIndoor
import com.vasilisneo.trackstar.ui.screens.main.activity.icon
import androidx.compose.material.icons.filled.FitnessCenter
import com.vasilisneo.trackstar.data.api.CommunityMemberList
import com.vasilisneo.trackstar.data.api.CommunityPerson
import com.vasilisneo.trackstar.data.api.CommunityPost
import com.vasilisneo.trackstar.data.api.CommunityProfile
import com.vasilisneo.trackstar.data.api.CommunityRequest
import com.vasilisneo.trackstar.data.api.CommunitySummary
import com.vasilisneo.trackstar.data.api.FollowStatus
import com.vasilisneo.trackstar.data.api.PersonCard
import com.vasilisneo.trackstar.data.api.PostAttachmentRequest
import com.vasilisneo.trackstar.data.api.PostRequest
import com.vasilisneo.trackstar.data.api.ReportRequest
import com.vasilisneo.trackstar.data.auth.AuthTokenHolder
import com.vasilisneo.trackstar.data.community.CommunityStore
import com.vasilisneo.trackstar.ui.components.TrackstarBottomSheet
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.theme.trackstarBackground
import kotlinx.coroutines.launch
import androidx.compose.material3.Text as RawText

private val Orange = Color(0xFFFF9F0A)
private val Red = Color(0xFFFF453A)

/** The Community screens' sheet: full height (forms, profiles) or as tall as its content. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunitySheet(onDismiss: () -> Unit, fullHeight: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = fullHeight)
    TrackstarBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = Color(0xFF14141F)) {
        Column(
            Modifier.fillMaxWidth().let { if (fullHeight) it.fillMaxHeight(0.94f) else it.heightIn(max = 640.dp) }.imePadding(),
            content = content,
        )
    }
}

/** A text field on the dark cards. */
@Composable
fun CommunityField(value: String, onChange: (String) -> Unit, placeholder: String, minLines: Int = 1, maxLines: Int = 1,
                   fontSize: Int = 15, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.08f)).padding(14.dp)) {
        if (value.isEmpty()) Text(placeholder, color = Color.White.copy(alpha = 0.35f), fontSize = fontSize.sp)
        BasicTextField(value, onChange, textStyle = TextStyle(color = Color.White, fontSize = fontSize.sp),
            minLines = minLines, maxLines = maxLines, singleLine = maxLines == 1,
            cursorBrush = SolidColor(TrackstarAccent), modifier = Modifier.fillMaxWidth())
    }
}

/** What can be shared from an activity or workout screen — the composer shows it as a card. */
data class ShareableItem(val attachment: PostAttachmentRequest, val icon: ImageVector, val title: String, val subtitle: String)

// MARK: - Composer

@Composable
fun PostComposerSheet(fixedCommunity: CommunitySummary?, item: ShareableItem?, gate: GuidelinesGate, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val mine by CommunityStore.mine.collectAsState()
    val joined = mine.filter { it.isMember }
    var communityId by remember { mutableStateOf(fixedCommunity?.id ?: joined.singleOrNull()?.id) }
    var text by remember { mutableStateOf("") }
    val photos = remember { mutableStateListOf<Uri>() }
    var attach by remember { mutableStateOf(true) }
    var posting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    val attachment = if (attach) item?.attachment else null
    val canPost = communityId != null && !posting && (text.isNotBlank() || photos.isNotEmpty() || attachment != null)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(4)) { uris ->
        if (uris.isNotEmpty()) { photos.clear(); photos.addAll(uris.take(4)) }
    }
    LaunchedEffect(Unit) { if (fixedCommunity == null && mine.isEmpty()) CommunityStore.refreshMine() }
    LaunchedEffect(joined.size) { if (communityId == null && joined.size == 1) communityId = joined.first().id }

    CommunitySheet(onDismiss) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CloseButton(onDismiss)
                Spacer(Modifier.weight(1f))
                Box(Modifier.clip(CircleShape).background(TrackstarAccent.copy(alpha = if (canPost) 1f else 0.4f))
                    .clickable(enabled = canPost) {
                        val id = communityId ?: return@clickable
                        posting = true
                        scope.launch {
                            try {
                                val ids = photos.map { CommunityStore.upload(it).id }
                                CommunityStore.createPost(id, PostRequest(text.trim(), ids, attachment))
                                onDismiss()
                            } catch (e: Exception) {
                                error = communityErrorMessage(e, gate) ?: tr("Please accept the community guidelines first.")
                            }
                            posting = false
                        }
                    }.padding(horizontal = 20.dp, vertical = 10.dp)) {
                    if (posting) androidx.compose.material3.CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    else Text("Post", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            // Which community
            when {
                fixedCommunity != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(CommunityIcon, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    RawText(fixedCommunity.name, color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                joined.isEmpty() -> Text("Join or create a community first.", color = Orange, fontSize = 14.sp)
                else -> Box {
                    Row(Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).clickable { picking = true }
                        .padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(CommunityIcon, null, tint = if (communityId == null) TrackstarAccent else Color.White.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        RawText(joined.firstOrNull { it.id == communityId }?.name ?: tr("Choose a community"),
                            color = if (communityId == null) TrackstarAccent else Color.White.copy(alpha = 0.85f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Icon(Icons.Filled.ExpandMore, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
                    }
                    TrackstarMenu(expanded = picking, onDismissRequest = { picking = false }) {
                        joined.forEach { c ->
                            androidx.compose.material3.DropdownMenuItem(text = { RawText(c.name, color = Color.White) }, onClick = { communityId = c.id; picking = false })
                        }
                    }
                }
            }
            CommunityField(text, { text = it }, tr("Share something with the community…"), minLines = 4, maxLines = 12, fontSize = 16)
            if (photos.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                photos.forEachIndexed { i, uri ->
                    Box(Modifier.size(110.dp).clip(RoundedCornerShape(14.dp))) {
                        AsyncImage(model = uri, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        Icon(Icons.Filled.Cancel, tr("Remove"), tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                            .size(22.dp).clickable { photos.removeAt(i) })
                    }
                }
            }
            if (item != null && attach) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardFill).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                        Icon(item.icon, null, tint = TrackstarAccent, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        RawText(item.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        RawText(item.subtitle, color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp)
                    }
                    Icon(Icons.Filled.Close, tr("Remove"), tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(18.dp).clickable { attach = false })
                }
                if (item.attachment.kind == "activity") {
                    Text("The start and end of your route are hidden, so others can't see where you live.",
                        color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp)
                }
            }
            Row(Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.1f))
                .clickable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                .padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Photo, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (photos.isEmpty()) "Add photos" else "Change photos", color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    ErrorAlert(error, "Couldn't post") { error = null }
}

// MARK: - Guidelines

@Composable
fun CommunityGuidelinesSheet(onAgree: () -> Unit, onCancel: () -> Unit) {
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val rules = listOf(
        Icons.Filled.ThumbUp to "Be respectful. No harassment, bullying, threats or hate towards anyone.",
        Icons.Filled.VisibilityOff to "Keep it safe. No nudity, sexual content, violence or anything that encourages self-harm.",
        Icons.Filled.Block to "No spam, scams or advertising that nobody asked for.",
        Icons.Filled.Photo to "Only post photos you have the right to share, and never other people's private information.",
        Icons.Filled.HealthAndSafety to "Training and diet tips here come from members, not doctors. Look after yourself.",
        Icons.Filled.Flag to "Report anything that breaks these rules. We review reports within 24 hours and remove content — and people — that break them.",
    )
    CommunitySheet(onCancel) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            CloseButton(onCancel)
            Text("Community guidelines", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("Communities are for training together. To keep them a good place, everyone agrees to these rules:",
                color = Color.White.copy(alpha = 0.65f), fontSize = 15.sp)
            rules.forEach { (icon, rule) ->
                Row {
                    Icon(icon, null, tint = TrackstarAccent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(rule, color = Color.White.copy(alpha = 0.9f), fontSize = 15.sp)
                }
            }
            Text("Breaking them can get your posts removed and you banned from communities. You can block anyone, and they won't see you or your posts.",
                color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp)
            if (failed) Text("Couldn't save — check your connection and try again.", color = Orange, fontSize = 13.sp)
        }
        AccentButton(tr("I agree"), working = saving, modifier = Modifier.padding(20.dp).navigationBarsPadding()) {
            saving = true; failed = false
            scope.launch {
                runCatching { CommunityStore.acceptTerms() }.onSuccess { onAgree() }.onFailure { failed = true }
                saving = false
            }
        }
    }
}

// MARK: - Report

@Composable
fun ReportSheet(target: ReportTarget, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var reason by remember { mutableStateOf<String?>(null) }
    var details by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val reasons = listOf("spam" to "Spam or scam", "harassment" to "Harassment or bullying", "hate" to "Hate speech",
        "nudity" to "Nudity or sexual content", "violence" to "Violence or threats", "self_harm" to "Self-harm", "other" to "Something else")
    val title = when (target.type) { "comment" -> "Report comment"; "community" -> "Report community"; "user" -> "Report person"; else -> "Report post" }

    CommunitySheet(onDismiss) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CloseButton(onDismiss)
            if (sent) {
                Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Filled.CheckCircle, null, tint = Color(0xFF30D158), modifier = Modifier.size(48.dp))
                    Text("Thanks for letting us know", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("We'll review it within 24 hours. You can also block the person so you don't see them any more.",
                        color = Color.White.copy(alpha = 0.6f), fontSize = 15.sp, textAlign = TextAlign.Center)
                    Text("Done", color = TrackstarAccent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp).clickable(onClick = onDismiss))
                }
            } else {
                Text(title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text("What's wrong with it?", color = Color.White.copy(alpha = 0.6f), fontSize = 15.sp)
                reasons.forEach { (key, label) ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardFill).clickable { reason = key }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Icon(if (reason == key) Icons.Filled.CheckCircle else Icons.Outlined.Circle, null,
                            tint = if (reason == key) TrackstarAccent else Color.White.copy(alpha = 0.3f), modifier = Modifier.size(22.dp))
                    }
                }
                CommunityField(details, { details = it }, tr("Anything else we should know? (optional)"), minLines = 2, maxLines = 5)
                error?.let { RawText(it, color = Orange, fontSize = 13.sp) }
                AccentButton(tr("Send report"), enabled = reason != null, working = sending) {
                    val r = reason ?: return@AccentButton
                    sending = true
                    scope.launch {
                        runCatching { CommunityStore.report(ReportRequest(target.type, target.id, r, details.trim().ifEmpty { null })) }
                            .onSuccess { sent = true }.onFailure { error = communityErrorMessage(it, null) }
                        sending = false
                    }
                }
            }
        }
    }
}

// MARK: - Person

/** Someone's profile: picture, counts, Follow, communities you share, their posts, Block / Report. */
@Composable
fun PersonSheet(userId: String, gate: GuidelinesGate, onDismiss: () -> Unit, onOpenPost: ((String) -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    var profile by remember { mutableStateOf<CommunityProfile?>(null) }
    var posts by remember { mutableStateOf<List<CommunityPost>>(emptyList()) }
    var missing by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    var confirmUnfollow by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf<ReportTarget?>(null) }
    var list by remember { mutableStateOf<PeopleList?>(null) }
    var other by remember { mutableStateOf<String?>(null) }

    suspend fun loadPosts() {
        posts = if (profile?.canSeePosts == false) emptyList()
        else runCatching { CommunityStore.personPosts(userId) }.getOrNull()?.posts.orEmpty()
    }
    suspend fun load() {
        runCatching { CommunityStore.profile(userId) }.onSuccess { profile = it; loadPosts() }.onFailure { missing = true }
    }
    LaunchedEffect(userId) { load() }

    fun follow(p: CommunityProfile) {
        scope.launch { toggleFollow(p.userId, p.follow)?.let { profile = it; loadPosts() } }
    }

    CommunitySheet(onDismiss) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            CloseButton(onDismiss)
            RawText(profile?.name ?: "", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 40.dp)) {
            val p = profile
            when {
                p != null -> {
                    item {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            ProfileHeader(p, onFollowers = { list = PeopleList(PeopleList.Kind.Followers, p.userId, p.followerCount) },
                                onFollowing = { list = PeopleList(PeopleList.Kind.Following, p.userId, p.followingCount) }) {
                                UserAvatar(p.avatarUrl, p.initials, 88.dp)
                            }
                            if (p.isMe != true && !p.blocked) FollowButton(p.follow) {
                                if (p.follow == FollowStatus.FOLLOWING) confirmUnfollow = true else follow(p)
                            }
                            val shared = p.sharedCommunities.orEmpty()
                            if (shared.isNotEmpty()) {
                                Text("Communities you share", color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                shared.forEach { CommunityRow(it) }
                            }
                            SectionTitle("Posts")
                            if (p.canSeePosts == false) {
                                Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.Lock, null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.size(26.dp))
                                    Text("This profile is private", color = Color.White.copy(alpha = 0.65f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Follow to see their posts.", color = Color.White.copy(alpha = 0.45f), fontSize = 13.sp)
                                }
                            } else if (posts.isEmpty()) Text("No posts yet", color = Color.White.copy(alpha = 0.45f), fontSize = 14.sp)
                        }
                    }
                    items(posts.size, key = { posts[it].id }) { i ->
                        val post = posts[i]
                        PostCard(post, gate, showCommunity = true, onOpen = onOpenPost?.let { { it(post.id) } },
                            onOpenPerson = { if (it != userId) other = it },
                            onChanged = { u -> posts = posts.map { if (it.id == u.id) u else it }; CommunityStore.replace(u) },
                            onDeleted = { id -> posts = posts.filter { it.id != id } }, modifier = Modifier.padding(bottom = 14.dp))
                    }
                    if (p.isMe != true && p.official != true) item {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SafetyButton(if (p.blocked) "Unblock" else "Block", Icons.Filled.PanTool, if (p.blocked) Color.White else Red) {
                                if (p.blocked) scope.launch { runCatching { CommunityStore.unblock(userId) }; load() } else confirmBlock = true
                            }
                            SafetyButton("Report", Icons.Filled.Flag, Color.White.copy(alpha = 0.8f)) { reporting = ReportTarget("user", p.userId) }
                        }
                    }
                }
                missing -> item { Text("This person isn't available.", color = Color.White.copy(alpha = 0.6f), fontSize = 15.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 60.dp)) }
                else -> item { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { SkeletonBlock(88.dp, 88.dp, 44.dp) }
                    SkeletonBlock(height = 60.dp, corner = 18.dp); RowSkeleton()
                } }
            }
        }
    }
    reporting?.let { ReportSheet(it) { reporting = null } }
    list?.let { PeopleListSheet(it, gate) { list = null } }
    other?.let { PersonSheet(it, gate, { other = null }, onOpenPost) }
    if (confirmBlock) ConfirmAlert(trf("Block %s?", profile?.name ?: ""),
        tr("You won't see each other's posts or comments, and neither of you follows the other. They aren't told."), tr("Block"),
        onConfirm = { scope.launch { runCatching { CommunityStore.block(userId) }; load() } }, onDismiss = { confirmBlock = false })
    if (confirmUnfollow) ConfirmAlert(trf("Unfollow %s?", profile?.name ?: ""), null, tr("Unfollow"),
        onConfirm = { profile?.let { follow(it) } }, onDismiss = { confirmUnfollow = false })
}

@Composable
private fun SafetyButton(title: String, icon: ImageVector, color: Color, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardFill).clickable(onClick = onClick).padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Picture, name and Posts · Followers · Following, for My page and someone's profile. */
@Composable
fun ProfileHeader(profile: CommunityProfile, onFollowers: () -> Unit, onFollowing: () -> Unit, picture: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        picture()
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RawText(profile.name, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                if (profile.isPrivate == true) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Filled.Lock, null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(14.dp))
                }
            }
            if (profile.role == "coach") Text("Coach", color = TrackstarAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (profile.followsMe == true) Text("Follows you", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        val locked = profile.canSeePosts == false
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardFill).padding(vertical = 12.dp)) {
            CountCell(profile.postCount ?: 0, tr("Posts"), null)
            CountCell(profile.followerCount ?: 0, tr("Followers"), if (locked) null else onFollowers)
            // "Following" as a count ("they follow N"), not the button.
            CountCell(profile.followingCount ?: 0, followingCountLabel(), if (locked) null else onFollowing)
        }
    }
}

/** "Following" the count — Greek uses a different word than the button (see iOS count.Following). */
internal fun followingCountLabel(): String = tr("count.Following").let { if (it == "count.Following") tr("Following") else it }

@Composable
private fun androidx.compose.foundation.layout.RowScope.CountCell(n: Int, label: String, onClick: (() -> Unit)?) {
    Column(Modifier.weight(1f).clickable(enabled = onClick != null) { onClick?.invoke() }, horizontalAlignment = Alignment.CenterHorizontally) {
        RawText("$n", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        RawText(label, color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

// MARK: - People lists

data class PeopleList(val kind: Kind, val userId: String, val expected: Int? = null) {
    enum class Kind { Followers, Following, Requests }
    val title: String get() = when (kind) {
        Kind.Followers -> tr("Followers"); Kind.Following -> followingCountLabel(); Kind.Requests -> tr("Follow requests")
    }
}

/** Followers, following, or the requests to follow me (approve / decline). */
@Composable
fun PeopleListSheet(list: PeopleList, gate: GuidelinesGate, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var people by remember { mutableStateOf<List<PersonCard>?>(null) }
    var person by remember { mutableStateOf<String?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    val isMine = list.userId == AuthTokenHolder.userId
    LaunchedEffect(list) {
        people = runCatching {
            when (list.kind) {
                PeopleList.Kind.Followers -> CommunityStore.followers(list.userId)
                PeopleList.Kind.Following -> CommunityStore.following(list.userId)
                PeopleList.Kind.Requests -> CommunityStore.followRequests()
            }
        }.getOrNull().orEmpty()
    }
    CommunitySheet(onDismiss) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            CloseButton(onDismiss)
            RawText(list.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val all = people
            if (all == null) repeat(minOf(list.expected ?: 4, 8)) { RowSkeleton() }
            else if (all.isEmpty()) Text("No one yet", color = Color.White.copy(alpha = 0.5f), fontSize = 15.sp,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 40.dp))
            else all.forEach { p ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.05f)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clickable(enabled = !p.isMe) { person = p.userId }, verticalAlignment = Alignment.CenterVertically) {
                        UserAvatar(p.avatarUrl, p.initials, 42.dp)
                        Spacer(Modifier.width(12.dp))
                        RawText(p.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                    when {
                        list.kind == PeopleList.Kind.Requests -> DecideButtons(
                            onDecline = { scope.launch { runCatching { CommunityStore.answerFollowRequest(p.userId, false) }; people = people?.filter { it.userId != p.userId } } },
                            onApprove = { scope.launch { runCatching { CommunityStore.answerFollowRequest(p.userId, true) }; people = people?.filter { it.userId != p.userId } } })
                        list.kind == PeopleList.Kind.Followers && isMine -> Box {
                            Icon(Icons.Filled.MoreHoriz, tr("More"), tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(30.dp).clickable { menuFor = p.userId }.padding(5.dp))
                            TrackstarMenu(expanded = menuFor == p.userId, onDismissRequest = { menuFor = null }) {
                                MenuItem("Remove follower", Icons.Filled.PersonRemove, destructive = true) {
                                    menuFor = null
                                    scope.launch { runCatching { CommunityStore.removeFollower(p.userId) }; people = people?.filter { it.userId != p.userId } }
                                }
                            }
                        }
                        !p.isMe -> FollowButton(p.follow, compact = true) {
                            scope.launch {
                                toggleFollow(p.userId, p.follow)?.let { u ->
                                    people = people?.map { if (it.userId == p.userId) it.copy(followStatus = u.followStatus) else it }
                                }
                                CommunityStore.refreshMe()
                            }
                        }
                    }
                }
            }
        }
    }
    person?.let { PersonSheet(it, gate, { person = null }) }
}

// MARK: - Create / edit

@Composable
fun EditCommunitySheet(existing: CommunitySummary?, gate: GuidelinesGate, onSaved: (CommunitySummary) -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var about by remember { mutableStateOf(existing?.description ?: "") }
    var closed by remember { mutableStateOf(existing?.isClosed ?: false) }
    var cover by remember { mutableStateOf<Uri?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val valid = name.trim().length >= 3
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) cover = uri }

    CommunitySheet(onDismiss) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            CloseButton(onDismiss)
            Text(if (existing == null) "Create community" else "Edit community", color = Color.White, fontSize = 22.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(20.dp)).background(CardFill)
                .clickable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                contentAlignment = Alignment.Center) {
                val shown: Any? = cover ?: existing?.coverUrl
                if (shown != null) AsyncImage(model = shown, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.AddPhotoAlternate, null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(28.dp))
                    Text("Add a cover photo", color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
            Labeled("Name") { CommunityField(name, { name = it }, tr("e.g. Larnaca Sunday Runners")) }
            Labeled("Description") { CommunityField(about, { about = it }, tr("What's it about? Who's it for?"), minLines = 3, maxLines = 6) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VisibilityOption(!closed, Icons.Filled.Public, "Open", "Anyone can find it, read its posts and join.") { closed = false }
                VisibilityOption(closed, Icons.Filled.Lock, "Closed",
                    "Anyone can find it, but only members see posts. You approve who joins — or share the invite link.") { closed = true }
            }
            AccentButton(tr(if (existing == null) "Create" else "Save"), enabled = valid, working = saving) {
                saving = true
                scope.launch {
                    try {
                        var coverId = existing?.coverUrl?.substringAfterLast('/')
                        cover?.let { coverId = CommunityStore.upload(it).id }
                        val req = CommunityRequest(name.trim(), about.trim(), if (closed) "closed" else "open", coverId)
                        val saved = if (existing == null) CommunityStore.create(req) else CommunityStore.update(existing.id, req)
                        onSaved(saved)
                    } catch (e: Exception) {
                        error = communityErrorMessage(e, gate) ?: tr("Please accept the community guidelines first.")
                    }
                    saving = false
                }
            }
        }
    }
    ErrorAlert(error, "Couldn't save") { error = null }
}

@Composable
private fun Labeled(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        content()
    }
}

@Composable
private fun VisibilityOption(selected: Boolean, icon: ImageVector, title: String, detail: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .border(1.dp, if (selected) TrackstarAccent else Color.White.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
        .clickable(onClick = onClick).padding(14.dp)) {
        Icon(icon, null, tint = TrackstarAccent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(detail, color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp)
        }
        Icon(if (selected) Icons.Filled.CheckCircle else Icons.Outlined.Circle, null,
            tint = if (selected) TrackstarAccent else Color.White.copy(alpha = 0.3f), modifier = Modifier.size(22.dp))
    }
}

// MARK: - Members

@Composable
fun CommunityMembersSheet(community: CommunitySummary, gate: GuidelinesGate, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<CommunityMemberList?>(null) }
    var removing by remember { mutableStateOf<CommunityPerson?>(null) }
    var person by remember { mutableStateOf<String?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    suspend fun load() { list = runCatching { CommunityStore.members(community.id) }.getOrNull() ?: list }
    LaunchedEffect(community.id) { load() }

    /** "Joined 12 Nov 2025" for a member; "Asked 2 days ago" for a request. */
    fun since(p: CommunityPerson, request: Boolean): String? {
        val at = p.joinedAt ?: return null
        if (request) return trf("Asked %s", relativeTime(at))
        val date = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", com.vasilisneo.trackstar.ui.i18n.I18n.locale))
        return trf("Joined %s", date)
    }

    @Composable
    fun row(p: CommunityPerson, request: Boolean, trailing: @Composable () -> Unit) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.05f)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clickable(enabled = !p.isMe) { person = p.userId }, verticalAlignment = Alignment.CenterVertically) {
                UserAvatar(p.avatarUrl, p.initials, 38.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    RawText(if (p.isMe) "${p.name} (${tr("you")})" else p.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    since(p, request)?.let { RawText(it, color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp) }
                }
            }
            trailing()
        }
    }

    CommunitySheet(onDismiss) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            CloseButton(onDismiss)
            Text("Members", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val l = list
            if (l == null) {
                repeat(minOf(maxOf(community.memberCount + if (community.isOwner) community.pendingCount else 0, 1), 8)) { RowSkeleton() }
            } else {
                val requests = l.requests.orEmpty()
                if (requests.isNotEmpty()) {
                    Text("Requests to join", color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    requests.forEach { p ->
                        row(p, true) {
                            DecideButtons(
                                onDecline = { scope.launch { runCatching { CommunityStore.decline(community.id, p.userId) }; load() } },
                                onApprove = { scope.launch { runCatching { CommunityStore.approve(community.id, p.userId) }; load() } })
                        }
                    }
                    Text("Members", color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                l.members.orEmpty().forEach { p ->
                    row(p, false) {
                        if (p.isOwner) Text("Owner", color = TrackstarAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        else if (community.isOwner) Box {
                            Icon(Icons.Filled.MoreHoriz, tr("More"), tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(30.dp).clickable { menuFor = p.userId }.padding(5.dp))
                            TrackstarMenu(expanded = menuFor == p.userId, onDismissRequest = { menuFor = null }) {
                                MenuItem("Remove from community", Icons.Filled.PersonRemove, destructive = true) { menuFor = null; removing = p }
                            }
                        }
                    }
                }
            }
        }
    }
    removing?.let { p ->
        ConfirmAlert(trf("Remove %s?", p.name), tr("They won't be able to rejoin unless you send them the invite link."), tr("Remove"),
            onConfirm = { scope.launch { runCatching { CommunityStore.removeMember(community.id, p.userId) }; load() } },
            onDismiss = { removing = null })
    }
    person?.let { PersonSheet(it, gate, { person = null }) }
}

// MARK: - Invite

@Composable
fun CommunityInviteSheet(community: CommunitySummary, startLink: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf(startLink) }
    var confirmReset by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val qr = remember(link) { com.vasilisneo.trackstar.ui.screens.main.attendance.printableQrBitmap(link, 720)?.asImageBitmap() }

    CommunitySheet(onDismiss) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(Modifier.fillMaxWidth()) { CloseButton(onDismiss) }
            RawText(trf("Invite people to %s", community.name), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(if (community.isClosed) "People who open this link join straight away — no approval needed."
                 else "Friends scan this with their camera or the Trackstar app.",
                color = Color.White.copy(alpha = 0.55f), fontSize = 14.sp, textAlign = TextAlign.Center)
            if (qr != null) Image(qr, null, modifier = Modifier.widthIn(max = 260.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(Color.White).padding(18.dp))
            Row(Modifier.fillMaxWidth().height(52.dp).clip(CircleShape).background(Color.White).clickable {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "${trf("Join \"%s\" on Trackstar", community.name)}\n$link")
                }
                context.startActivity(Intent.createChooser(send, null))
            }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.IosShare, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Share link", color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Row(Modifier.clickable {
                val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                cm?.setPrimaryClip(ClipData.newPlainText("Trackstar", link)); copied = true
            }, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.ContentCopy, null, tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (copied) "Copied" else "Copy link", color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            if (community.isOwner) Text("Reset link", color = Color.White.copy(alpha = 0.45f), fontSize = 13.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable { confirmReset = true })
        }
    }
    if (confirmReset) ConfirmAlert(tr("Reset the invite link?"), tr("The current QR code and link stop working. Members stay in the community."),
        tr("Reset"), onConfirm = {
            scope.launch { runCatching { CommunityStore.resetInvite(community.id) }.getOrNull()?.inviteLink?.let { link = it; copied = false } }
        }, onDismiss = { confirmReset = false })
}

// MARK: - Join from a link

/** A tapped / scanned community link: what it is, and Join (or Open, if already in it). */
@Composable
fun JoinCommunityConfirmSheet(token: String, onJoined: (CommunitySummary) -> Unit, onCancel: () -> Unit) {
    val scope = rememberCoroutineScope()
    val gate = remember { GuidelinesGate() }
    var preview by remember { mutableStateOf<CommunitySummary?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    var joining by remember { mutableStateOf(false) }
    LaunchedEffect(token) {
        runCatching { CommunityStore.preview(token) }.onSuccess { preview = it }.onFailure { failed = tr("This community link is no longer valid.") }
    }
    CommunitySheet(onCancel, fullHeight = false) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            CommunityCover(preview?.coverUrl, 72.dp)
            val p = preview
            when {
                p != null -> {
                    RawText(p.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    RawText(membersLabel(p.memberCount), color = Color.White.copy(alpha = 0.55f), fontSize = 14.sp)
                    AccentButton(tr(if (p.isMember) "Open community" else "Join community"), working = joining) {
                        gate.require {
                            if (p.isMember) { onJoined(p); return@require }
                            joining = true
                            scope.launch {
                                runCatching { CommunityStore.joinWithInvite(token) }.onSuccess(onJoined)
                                    .onFailure { failed = communityErrorMessage(it, gate) }
                                joining = false
                            }
                        }
                    }
                }
                failed != null -> RawText(failed!!, color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp, textAlign = TextAlign.Center)
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SkeletonBlock(200.dp, 22.dp); SkeletonBlock(90.dp, 12.dp)
                }
            }
            Text("Cancel", color = Color.White.copy(alpha = 0.6f), fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clickable(onClick = onCancel))
        }
    }
    GuidelinesHost(gate)
}

// MARK: - Shareable items

/** A recorded activity, for the composer: "5.24 km · 28:41". */
fun shareableActivity(a: RecordedActivity): ShareableItem = ShareableItem(
    PostAttachmentRequest("activity", a.clientId, a.displayTitle, null, null),
    a.icon(),
    a.displayTitle,
    // A machine with no distance: just the time.
    if (a.isIndoor && a.distanceMeters < 1) ActivityFormat.duration(a.movingSeconds)
    else "${ActivityFormat.distance(a.distanceMeters)} km · ${ActivityFormat.duration(a.movingSeconds)}",
)

/** A finished workout, with the sets that were done exercise by exercise (pages on the post). */
fun shareableWorkout(s: WorkoutSessionResponse): ShareableItem? {
    val data = s.sessionData ?: return null
    val refId = s.clientId ?: data.id
    val title = data.title.trim().ifEmpty { tr("Workout") }
    val exercises = data.exercises.mapNotNull { e ->
        val sets = e.sets.mapNotNull { set -> set.actualPerformance?.let(::postSet) }
        if (sets.isEmpty()) null else PostExercise(e.name, sets)
    }
    val done = data.exercises.sumOf { e -> e.sets.count { it.actualPerformance != null } }
    val duration = s.durationSeconds ?: data.durationSeconds
    return ShareableItem(
        PostAttachmentRequest("workout", refId, title, data.exercises.size, done, exercises.ifEmpty { null }),
        Icons.Filled.FitnessCenter, title,
        "${ActivityFormat.duration(duration)} · ${trf("%s exercises", "${data.exercises.size}")}",
    )
}

/** A logged set as it's shown on a post; null when it wasn't done. */
private fun postSet(actual: ActualPerformance): PostSet? {
    val f = actual.frequencyValue
    val (kind, value) = when {
        f.reps != null -> "reps" to "${f.reps}"
        f.duration != null -> "duration" to com.vasilisneo.trackstar.ui.screens.main.plan.compactDuration(f.duration)
        f.distance != null -> "distance" to f.distance
        else -> return null
    }
    val r = actual.resistanceValue
    return PostSet(kind, value, weight = r.weight?.takeIf { it.isNotBlank() }, band = r.bandLevel?.takeIf { it.isNotBlank() })
}

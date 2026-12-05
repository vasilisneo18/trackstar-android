package com.vasilisneo.trackstar.ui.screens.main.community

// Pieces shared across the Community screens: avatars, community cards and covers, the Follow
// button, skeletons, the guidelines gate and error messages. Mirrors iOS's CommunityTabView.swift /
// PeopleViews.swift / CommunitySkeletons.swift helpers.

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.vasilisneo.trackstar.data.api.CommunitySummary
import com.vasilisneo.trackstar.data.api.FollowStatus
import com.vasilisneo.trackstar.data.community.CommunityException
import com.vasilisneo.trackstar.data.community.CommunityStore
import com.vasilisneo.trackstar.ui.components.loadingShimmer
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import androidx.compose.material3.Text as RawText

internal val CardFill = Color.White.copy(alpha = 0.06f)

/** Communities use the globe everywhere (Athletes and activity groups have the people icon). */
internal val CommunityIcon: ImageVector = Icons.Filled.Public

internal fun membersLabel(n: Int) = if (n == 1) tr("1 member") else trf("%s members", "$n")

/** "2h ago", "Yesterday"… in the app's language. */
internal fun relativeTime(epochMs: Long): String =
    android.text.format.DateUtils.getRelativeTimeSpanString(epochMs, System.currentTimeMillis(),
        android.text.format.DateUtils.MINUTE_IN_MILLIS, android.text.format.DateUtils.FORMAT_ABBREV_RELATIVE).toString()

// MARK: - Avatar

/** Someone's profile picture, or their initials while there's none (or it's loading). */
@Composable
fun UserAvatar(url: String?, initials: String, size: Dp = 38.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
        RawText(initials, color = Color.White, fontSize = (size.value * 0.36f).sp, fontWeight = FontWeight.SemiBold)
        if (url != null) AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

// MARK: - Follow

@Composable
fun FollowButton(status: FollowStatus, compact: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val label = when (status) { FollowStatus.FOLLOWING -> "Following"; FollowStatus.PENDING -> "Requested"; FollowStatus.NONE -> "Follow" }
    Box(
        modifier = modifier
            .let { if (compact) it else it.fillMaxWidth() }
            .clip(CircleShape)
            .background(if (status == FollowStatus.NONE) TrackstarAccent else Color.White.copy(alpha = 0.1f))
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 14.dp else 22.dp, vertical = if (compact) 7.dp else 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontSize = if (compact) 13.sp else 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Follows, or (when already following / asked) unfollows. */
suspend fun toggleFollow(userId: String, status: FollowStatus) = runCatching {
    if (status == FollowStatus.NONE) CommunityStore.follow(userId) else CommunityStore.unfollow(userId)
}.getOrNull()

// MARK: - Communities

/** A community's cover photo, or the globe when it has none. */
@Composable
fun CommunityCover(url: String?, size: Dp) {
    val shape = RoundedCornerShape(size * 0.28f)
    Box(Modifier.size(size).clip(shape).background(TrackstarAccent.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
        if (url != null) AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(CommunityIcon, null, tint = TrackstarAccent, modifier = Modifier.size(size * 0.38f))
    }
}

/** Cover art for cards: the photo, or the accent gradient with the globe. */
@Composable
fun CoverArt(url: String?, iconSize: Dp, modifier: Modifier = Modifier) {
    Box(modifier.background(Brush.linearGradient(listOf(TrackstarAccent.copy(alpha = 0.45f), TrackstarAccent.copy(alpha = 0.12f)))),
        contentAlignment = Alignment.Center) {
        if (url != null) AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(CommunityIcon, null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(iconSize))
    }
}

/** One community: the cover across the top, the details below. `action` replaces the chevron
 *  (Discover's Join / Ask to join / Joined). */
@Composable
fun CommunityCard(community: CommunitySummary, onClick: () -> Unit, action: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardFill).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().height(190.dp)) {
            CoverArt(community.coverUrl, 56.dp, Modifier.fillMaxSize())
            val badge: String? = when {
                community.isPending && action == null -> tr("Requested")
                community.isOwner && community.pendingCount > 0 -> trf("%s requests", "${community.pendingCount}")
                else -> null
            }
            if (badge != null) {
                RawText(badge, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).clip(CircleShape)
                        .background(if (community.isPending) Color.Black.copy(alpha = 0.45f) else Color(0xFFFF3B30))
                        .padding(horizontal = 10.dp, vertical = 5.dp))
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RawText(community.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (community.isClosed) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Filled.Lock, null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(14.dp))
                }
                Spacer(Modifier.weight(1f))
                if (action != null) action()
                else Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(13.dp))
            }
            community.description?.trim()?.takeIf { it.isNotEmpty() }?.let {
                RawText(it, color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Groups, null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                RawText(membersLabel(community.memberCount) + if (community.isOwner) " · ${tr("Owner")}" else "",
                    color = Color.White.copy(alpha = 0.45f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** One of my communities in the row across My page. */
@Composable
fun MiniCommunityCard(community: CommunitySummary, onClick: () -> Unit) {
    Column(Modifier.width(250.dp).clip(RoundedCornerShape(18.dp)).background(CardFill).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().height(110.dp)) {
            CoverArt(community.coverUrl, 34.dp, Modifier.fillMaxSize())
            if (community.isOwner && community.pendingCount > 0) {
                RawText("${community.pendingCount}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(CircleShape).background(Color(0xFFFF3B30))
                        .padding(horizontal = 8.dp, vertical = 3.dp))
            }
        }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RawText(community.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (community.isClosed) {
                    Spacer(Modifier.width(5.dp))
                    Icon(Icons.Filled.Lock, null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(11.dp))
                }
            }
            RawText(membersLabel(community.memberCount), color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
        }
    }
}

/** A compact row: cover, name, members (shared communities on someone's profile). */
@Composable
fun CommunityRow(community: CommunitySummary, onClick: (() -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardFill)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(14.dp),
    ) {
        CommunityCover(community.coverUrl, 50.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RawText(community.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (community.isClosed) {
                    Spacer(Modifier.width(5.dp))
                    Icon(Icons.Filled.Lock, null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(11.dp))
                }
            }
            RawText(membersLabel(community.memberCount), color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp)
        }
    }
}

// MARK: - Bits

/** A white-on-accent capsule button with a spinner while working. */
@Composable
fun AccentButton(title: String, enabled: Boolean = true, working: Boolean = false, fill: Color = TrackstarAccent,
                 modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier.fillMaxWidth().clip(CircleShape).background(if (enabled) fill else fill.copy(alpha = 0.4f))
            .clickable(enabled = enabled && !working, onClick = onClick).padding(vertical = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (working) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        else Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** The small round ✕ / … buttons at the top of sheets and pages. */
@Composable
fun RoundIconButton(icon: ImageVector, label: String?, size: Dp = 44.dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.size(size).clip(CircleShape).background(Color.White.copy(alpha = 0.15f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(size * 0.42f))
    }
}

@Composable
fun CloseButton(onClick: () -> Unit) = RoundIconButton(Icons.Filled.Close, tr("Close"), onClick = onClick)

@Composable
fun EmptyState(icon: ImageVector, title: String, message: String, button: Pair<String, () -> Unit>? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(34.dp))
        Text(title, color = Color.White.copy(alpha = 0.6f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(message, color = Color.White.copy(alpha = 0.4f), fontSize = 13.sp, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp))
        if (button != null) {
            Text(button.first, color = TrackstarAccent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp).clickable { button.second() })
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = modifier)

// MARK: - Skeletons

@Composable
fun SkeletonBlock(width: Dp? = null, height: Dp, corner: Dp = 8.dp, modifier: Modifier = Modifier) {
    Box(modifier.let { if (width != null) it.width(width) else it.fillMaxWidth() }.height(height)
        .clip(RoundedCornerShape(corner)).background(Color.White.copy(alpha = 0.08f)).loadingShimmer(true, corner))
}

/** A post while it loads: author, a few lines, maybe a photo. */
@Composable
fun PostSkeleton(photo: Boolean = true) {
    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).loadingShimmer(true, 19.dp))
            Spacer(Modifier.width(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SkeletonBlock(120.dp, 12.dp); SkeletonBlock(80.dp, 10.dp)
            }
        }
        SkeletonBlock(height = 12.dp); SkeletonBlock(220.dp, 12.dp)
        if (photo) SkeletonBlock(height = 240.dp, corner = 0.dp)
    }
}

@Composable
fun RowSkeleton() {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.05f)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).loadingShimmer(true, 19.dp))
        Spacer(Modifier.width(12.dp))
        SkeletonBlock(140.dp, 12.dp)
    }
}

// MARK: - Guidelines gate

/** Joining, posting, liking and commenting need the community guidelines accepted once. `require`
 *  runs the action straight away if they are, or shows the guidelines and runs it after "I agree". */
class GuidelinesGate {
    var showing by mutableStateOf(false)
        private set
    private var pending: (() -> Unit)? = null

    fun require(action: () -> Unit) {
        if (CommunityStore.termsAccepted.value) { action(); return }
        pending = action
        showing = true
    }

    /** The server said the guidelines are needed (e.g. a new version) — ask again. */
    fun ask() { pending = null; showing = true }

    fun accepted() { showing = false; val a = pending; pending = null; a?.invoke() }

    fun cancelled() { showing = false; pending = null }
}

/** Shows the guidelines while the gate asks for them. */
@Composable
fun GuidelinesHost(gate: GuidelinesGate) {
    if (gate.showing) CommunityGuidelinesSheet(onAgree = { gate.accepted() }, onCancel = { gate.cancelled() })
}

/** A readable message for a failed community request; asks for the guidelines when that's the reason. */
fun communityErrorMessage(error: Throwable, gate: GuidelinesGate?): String? {
    val e = error as? CommunityException ?: return error.message
    return when (e.code) {
        "terms_required" -> { gate?.ask(); null }
        "offline" -> tr("No connection. Check your internet and try again.")
        else -> e.message
    }
}

/** The OK alert used across the Community screens. */
@Composable
fun ErrorAlert(message: String?, title: String = "Something went wrong", onDismiss: () -> Unit) {
    if (message == null) return
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("OK") } },
        title = { Text(title) },
        text = { RawText(message) },
    )
}

/** Yes / Cancel confirmation (leave, delete, block…). */
@Composable
fun ConfirmAlert(title: String, message: String?, confirm: String, destructive: Boolean = true,
                 onConfirm: () -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { onDismiss(); onConfirm() }) {
                Text(confirm, color = if (destructive) Color(0xFFFF453A) else TrackstarAccent)
            }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel") } },
        title = { RawText(title) },
        text = message?.let { { Text(it) } },
    )
}

/** "Join" / "Ask to join" / "Joined" / "Requested" for a community in Discover. */
@Composable
fun JoinChip(c: CommunitySummary, onJoin: () -> Unit) {
    when {
        c.isMember -> Text("Joined", color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        c.isPending -> Text("Requested", color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        else -> Text(if (c.isClosed) "Ask to join" else "Join", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(CircleShape).background(TrackstarAccent).clickable(onClick = onJoin)
                .padding(horizontal = 14.dp, vertical = 7.dp))
    }
}

/** Approve / decline round buttons (join and follow requests). */
@Composable
fun DecideButtons(onDecline: () -> Unit, onApprove: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RoundIconButton(Icons.Filled.Close, tr("Decline"), size = 36.dp, onClick = onDecline)
        Box(Modifier.size(36.dp).clip(CircleShape).background(TrackstarAccent).clickable(onClick = onApprove), contentAlignment = Alignment.Center) {
            Icon(androidx.compose.material.icons.Icons.Filled.Done, tr("Approve"), tint = Color.White, modifier = Modifier.size(16.dp))
        }
    }
}

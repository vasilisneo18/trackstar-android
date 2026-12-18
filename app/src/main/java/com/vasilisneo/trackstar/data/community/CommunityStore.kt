package com.vasilisneo.trackstar.data.community

// The Community tab's data: my communities, the combined feed, my page, and every community call
// (join, post, like, comment, report, block, follow). Errors come back as CommunityException — a
// `code` of "terms_required" means the guidelines must be accepted first. Mirrors iOS's
// Store/CommunityStore.swift.

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.vasilisneo.trackstar.data.api.CommunityMemberList
import com.vasilisneo.trackstar.data.api.CommunityPost
import com.vasilisneo.trackstar.data.api.CommunityProfile
import com.vasilisneo.trackstar.data.api.CommunityRequest
import com.vasilisneo.trackstar.data.api.CommunitySummary
import com.vasilisneo.trackstar.data.api.FeedPage
import com.vasilisneo.trackstar.data.api.NetworkClient
import com.vasilisneo.trackstar.data.api.PersonCard
import com.vasilisneo.trackstar.data.api.PostComment
import com.vasilisneo.trackstar.data.api.PostRequest
import com.vasilisneo.trackstar.data.api.ReportRequest
import com.vasilisneo.trackstar.data.api.UploadedImage
import com.vasilisneo.trackstar.data.auth.AuthTokenHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.File

/** A refused community call. `code`: terms_required / banned / rate_limited / blocked_words… */
class CommunityException(val code: String?, message: String, val status: Int = 0) : Exception(message)

object CommunityStore {
    private val api get() = NetworkClient.communityApi
    private lateinit var appContext: Context
    private lateinit var prefs: SharedPreferences
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _mine = MutableStateFlow<List<CommunitySummary>>(emptyList())
    val mine: StateFlow<List<CommunitySummary>> = _mine
    private val _hasLoadedMine = MutableStateFlow(false)
    val hasLoadedMine: StateFlow<Boolean> = _hasLoadedMine
    private val _feed = MutableStateFlow<List<CommunityPost>>(emptyList())
    val feed: StateFlow<List<CommunityPost>> = _feed
    private val _feedNextBefore = MutableStateFlow<String?>(null)
    val feedNextBefore: StateFlow<String?> = _feedNextBefore
    private val _hasLoadedFeed = MutableStateFlow(false)
    val hasLoadedFeed: StateFlow<Boolean> = _hasLoadedFeed
    /** Accepted the community guidelines (from the profile; set when they agree). */
    private val _termsAccepted = MutableStateFlow(false)
    val termsAccepted: StateFlow<Boolean> = _termsAccepted
    /** A tapped push or link waiting for the tab to open it. */
    val pendingRoute = MutableStateFlow<Route?>(null)
    /** An invite link (token) waiting to be shown. */
    val pendingInvite = MutableStateFlow<String?>(null)
    /** My community profile (picture, counts, follow requests waiting). */
    private val _me = MutableStateFlow<CommunityProfile?>(null)
    val me: StateFlow<CommunityProfile?> = _me
    private val _myPosts = MutableStateFlow<List<CommunityPost>>(emptyList())
    val myPosts: StateFlow<List<CommunityPost>> = _myPosts
    private val _myPostsNextBefore = MutableStateFlow<String?>(null)
    val myPostsNextBefore: StateFlow<String?> = _myPostsNextBefore
    private val _hasLoadedMyPosts = MutableStateFlow(false)
    val hasLoadedMyPosts: StateFlow<Boolean> = _hasLoadedMyPosts
    /** Communities as last seen in a list, so a community page opens with its cover and name
     *  straight away while it refreshes. */
    private val seen = HashMap<String, CommunitySummary>()

    sealed interface Route {
        data class Community(val id: String) : Route
        data class Post(val id: String) : Route
        /** Someone's profile (a new follower). */
        data class Person(val id: String) : Route
        /** My page, where follow requests are answered. */
        data object MyPosts : Route
    }

    /** The invite token in a community link or QR, if it is one: trackstar://community/{token} or
     *  https://trackstar.fitness/community.html?token={token}. */
    fun token(link: String): String? {
        val uri = runCatching { Uri.parse(link.trim()) }.getOrNull() ?: return null
        if (uri.scheme.equals("trackstar", true) && uri.host.equals("community", true)) {
            return uri.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() }
        }
        if (uri.host?.lowercase()?.endsWith("trackstar.fitness") == true && (uri.path ?: "").startsWith("/community")) {
            return uri.getQueryParameter("token")?.takeIf { it.isNotBlank() }
        }
        return null
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        prefs = appContext.getSharedPreferences("trackstar_prefs", Context.MODE_PRIVATE)
        _termsAccepted.value = prefs.getBoolean("communityTermsAccepted", false)
    }

    private val userId get() = AuthTokenHolder.userId

    // MARK: Saved on the phone

    // The feed, my communities and my posts as last loaded, in a small file per account in the cache
    // dir, so the tab opens with them straight away (and offline) while fresh ones load. Photos
    // aren't in it, only their links; Coil's disk cache has those.
    private data class Saved(
        val userId: String,
        val savedAt: Long,
        val feed: List<CommunityPost>?,
        val feedNextBefore: String?,
        val mine: List<CommunitySummary>?,
        val myPosts: List<CommunityPost>?,
        val myPostsNextBefore: String?,
    )

    private const val SAVED_MAX_AGE_MS = 7L * 24 * 3600 * 1000
    private const val SAVED_KEEP = 30
    private var restoredFor: String? = null
    private var saveJob: Job? = null

    private val savedDir get() = File(appContext.cacheDir, "Community")
    private fun savedFile(userId: String) = File(savedDir, "feed-$userId.json")

    /** Fills empty lists from this account's file (once per account). A week-old file is ignored. */
    private fun restoreSavedIfNeeded() {
        val id = userId ?: return
        if (restoredFor == id) return
        restoredFor = id
        val saved = runCatching {
            NetworkClient.gson.fromJson(savedFile(id).readText(), Saved::class.java)
        }.getOrNull() ?: return
        if (saved.userId != id || System.currentTimeMillis() - saved.savedAt > SAVED_MAX_AGE_MS) return
        if (_feed.value.isEmpty() && !saved.feed.isNullOrEmpty()) {
            _feed.value = saved.feed; _feedNextBefore.value = saved.feedNextBefore; _hasLoadedFeed.value = true
        }
        if (_mine.value.isEmpty() && !saved.mine.isNullOrEmpty()) {
            _mine.value = saved.mine; remember(saved.mine); _hasLoadedMine.value = true
        }
        if (_myPosts.value.isEmpty() && !saved.myPosts.isNullOrEmpty()) {
            _myPosts.value = saved.myPosts; _myPostsNextBefore.value = saved.myPostsNextBefore; _hasLoadedMyPosts.value = true
        }
    }

    /** Writes the file a moment after the lists stop changing (a like, a new page…). */
    private fun scheduleSave() {
        val id = userId ?: return
        if (restoredFor != id) return
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(1000)
            val feed = _feed.value; val myPosts = _myPosts.value
            val saved = Saved(
                userId = id, savedAt = System.currentTimeMillis(),
                feed = feed.take(SAVED_KEEP),
                feedNextBefore = if (feed.size > SAVED_KEEP) feed[SAVED_KEEP - 1].id else _feedNextBefore.value,
                mine = _mine.value,
                myPosts = myPosts.take(SAVED_KEEP),
                myPostsNextBefore = if (myPosts.size > SAVED_KEEP) myPosts[SAVED_KEEP - 1].id else _myPostsNextBefore.value,
            )
            withContext(Dispatchers.IO) {
                runCatching {
                    savedDir.mkdirs()
                    val tmp = File(savedDir, "feed-$id.json.tmp")
                    tmp.writeText(NetworkClient.gson.toJson(saved))
                    tmp.renameTo(savedFile(id))
                }
            }
        }
    }

    private fun setFeed(list: List<CommunityPost>) { _feed.value = list; scheduleSave() }
    private fun setMine(list: List<CommunitySummary>) { _mine.value = list; scheduleSave() }
    private fun setMyPosts(list: List<CommunityPost>) { _myPosts.value = list; scheduleSave() }

    private suspend fun <T> call(block: suspend () -> retrofit2.Response<T>): T {
        val r = runCatching { block() }.getOrElse { throw CommunityException("offline", it.message ?: "network") }
        if (!r.isSuccessful) {
            // {"message": "...", "code": "terms_required"}
            val body = runCatching { r.errorBody()?.string() }.getOrNull()
            val json = runCatching { NetworkClient.gson.fromJson(body, Map::class.java) }.getOrNull()
            throw CommunityException(json?.get("code") as? String, (json?.get("message") as? String) ?: "HTTP ${r.code()}", r.code())
        }
        return r.body() ?: throw CommunityException(null, "empty", r.code())
    }

    // MARK: Guidelines

    fun setTermsAccepted(v: Boolean) {
        _termsAccepted.value = v
        prefs.edit().putBoolean("communityTermsAccepted", v).apply()
    }

    suspend fun acceptTerms() { call { api.acceptTerms() }; setTermsAccepted(true) }

    // MARK: Communities

    suspend fun refreshMine() {
        restoreSavedIfNeeded()
        runCatching { call { api.mine() } }.getOrNull()?.let { setMine(it); remember(it) }
        _hasLoadedMine.value = true
    }

    suspend fun discover(q: String): List<CommunitySummary> = call { api.discover(q) }.also { remember(it) }

    private fun remember(list: List<CommunitySummary>) { list.forEach { seen[it.id] = it } }

    fun seen(id: String): CommunitySummary? = seen[id] ?: _mine.value.firstOrNull { it.id == id }

    suspend fun create(req: CommunityRequest): CommunitySummary = call { api.create(req) }.also { refreshMine() }

    suspend fun update(id: String, req: CommunityRequest): CommunitySummary = call { api.update(id, req) }.also { refreshMine() }

    suspend fun delete(id: String) {
        call { api.delete(id) }
        setMine(_mine.value.filter { it.id != id })
        setFeed(_feed.value.filter { it.communityId != id })
    }

    suspend fun detail(id: String): CommunitySummary = call { api.detail(id) }.also { remember(listOf(it)) }

    suspend fun preview(token: String): CommunitySummary = call { api.preview(token) }

    suspend fun joinWithInvite(token: String): CommunitySummary =
        call { api.joinWithInvite(token) }.also { refreshMine(); refreshFeed() }

    suspend fun join(id: String): CommunitySummary = call { api.join(id) }.also {
        refreshMine()
        if (it.isMember) refreshFeed()
    }

    suspend fun leave(id: String) {
        call { api.leave(id) }
        setMine(_mine.value.filter { it.id != id })
        setFeed(_feed.value.filter { it.communityId != id })
    }

    suspend fun members(id: String): CommunityMemberList = call { api.members(id) }

    suspend fun approve(communityId: String, userId: String) { call { api.approve(communityId, userId) } }

    suspend fun decline(communityId: String, userId: String) { call { api.decline(communityId, userId) } }

    suspend fun removeMember(communityId: String, userId: String) { call { api.removeMember(communityId, userId) } }

    suspend fun resetInvite(id: String): CommunitySummary = call { api.resetInvite(id) }

    suspend fun setNotifyPosts(id: String, on: Boolean): CommunitySummary = call { api.setNotifyPosts(id, mapOf("notifyPosts" to on)) }

    suspend fun profile(userId: String): CommunityProfile = call { api.profile(userId) }

    // MARK: People and following

    suspend fun refreshMe() { runCatching { call { api.me() } }.getOrNull()?.let { _me.value = it } }

    suspend fun refreshMyPosts() {
        restoreSavedIfNeeded()
        val id = userId ?: return
        runCatching { personPosts(id) }.getOrNull()?.let {
            setMyPosts(it.posts.orEmpty())
            _myPostsNextBefore.value = it.nextBefore
        }
        _hasLoadedMyPosts.value = true
    }

    suspend fun loadMoreMyPosts() {
        val id = userId ?: return
        val before = _myPostsNextBefore.value ?: return
        _myPostsNextBefore.value = null   // no double loads while this one runs
        val page = runCatching { personPosts(id, before) }.getOrNull()
        if (page == null) { _myPostsNextBefore.value = before; return }
        val known = _myPosts.value.map { it.id }.toSet()
        setMyPosts(_myPosts.value + page.posts.orEmpty().filter { it.id !in known })
        _myPostsNextBefore.value = page.nextBefore
    }

    suspend fun personPosts(userId: String, before: String? = null): FeedPage = call { api.personPosts(userId, before) }

    /** A new profile picture (shrunk to 800 px), or null to remove it. */
    suspend fun setAvatar(image: Uri?) {
        val imageId = image?.let { upload(it, maxSide = 800).id }
        _me.value = call { api.setAvatar(mapOf("imageId" to imageId)) }
    }

    suspend fun setPrivate(on: Boolean) { _me.value = call { api.setPrivate(mapOf("private" to on)) } }

    suspend fun follow(userId: String): CommunityProfile = call { api.follow(userId) }.also { refreshFeed() }

    suspend fun unfollow(userId: String): CommunityProfile = call { api.unfollow(userId) }.also { refreshFeed() }

    suspend fun removeFollower(userId: String) { call { api.removeFollower(userId) }; refreshMe() }

    suspend fun searchPeople(q: String): List<PersonCard> = call { api.searchPeople(q) }

    suspend fun suggestions(): List<PersonCard> = call { api.suggestions() }

    suspend fun followRequests(): List<PersonCard> = call { api.followRequests() }

    suspend fun answerFollowRequest(userId: String, approve: Boolean) {
        call { api.answerFollowRequest(userId, if (approve) "approve" else "decline") }
        refreshMe()
    }

    suspend fun followers(userId: String): List<PersonCard> = call { api.followers(userId) }

    suspend fun following(userId: String): List<PersonCard> = call { api.following(userId) }

    // MARK: Feed and posts

    /** Pinned posts already shown at the top of the feed (on this phone). */
    private var welcomeShown: Set<String>
        get() = prefs.getString("community.feedWelcomeShown", "")!!.split(',').filter { it.isNotEmpty() }.toSet()
        set(v) { prefs.edit().putString("community.feedWelcomeShown", v.toList().takeLast(100).joinToString(",")).apply() }

    suspend fun refreshFeed() {
        restoreSavedIfNeeded()
        runCatching { call { api.feed(null) } }.getOrNull()?.let { page ->
            // A community's pinned post leads the feed once after joining; next time it's in line by date.
            val shown = welcomeShown
            val fresh = page.welcome.orEmpty().filter { it.id !in shown }
            val ids = fresh.map { it.id }.toSet()
            setFeed(fresh + page.posts.orEmpty().filter { it.id !in ids })
            welcomeShown = shown + ids
            _feedNextBefore.value = page.nextBefore
        }
        _hasLoadedFeed.value = true
    }

    suspend fun loadMoreFeed() {
        val before = _feedNextBefore.value ?: return
        _feedNextBefore.value = null   // no double loads while this one runs
        val page = runCatching { call { api.feed(before) } }.getOrNull()
        if (page == null) { _feedNextBefore.value = before; return }
        val known = _feed.value.map { it.id }.toSet()
        setFeed(_feed.value + page.posts.orEmpty().filter { it.id !in known })
        _feedNextBefore.value = page.nextBefore
    }

    suspend fun wall(communityId: String, before: String? = null): FeedPage =
        call { api.wall(communityId, before) }.also { page -> page.posts.orEmpty().forEach { postCache[it.id] = it } }

    suspend fun post(id: String): CommunityPost = call { api.post(id) }.also { postCache[it.id] = it }

    // Posts and comments seen this session, so opening a post shows it straight away while the
    // fresh copy loads. Memory only; cleared on sign-out.
    private val postCache = HashMap<String, CommunityPost>()
    private val commentCache = HashMap<String, List<PostComment>>()

    fun cachedPost(id: String): CommunityPost? =
        postCache[id] ?: _feed.value.firstOrNull { it.id == id } ?: _myPosts.value.firstOrNull { it.id == id }

    fun cachedComments(postId: String): List<PostComment>? = commentCache[postId]

    suspend fun createPost(communityId: String, req: PostRequest): CommunityPost =
        call { api.createPost(communityId, req) }.also {
            setFeed(listOf(it) + _feed.value)
            setMyPosts(listOf(it) + _myPosts.value)
        }

    suspend fun deletePost(id: String) {
        call { api.deletePost(id) }
        setFeed(_feed.value.filter { it.id != id })
        setMyPosts(_myPosts.value.filter { it.id != id })
        postCache.remove(id); commentCache.remove(id)
    }

    /** Pins a post to the top of its community's page, or unpins it (owner only). */
    suspend fun setPinned(post: CommunityPost, pin: Boolean): CommunityPost =
        call { if (pin) api.pin(post.id) else api.unpin(post.id) }

    /** Likes or unlikes; returns the post with the new count. */
    suspend fun toggleLike(post: CommunityPost): CommunityPost =
        call { if (post.likedByMe) api.unlike(post.id) else api.like(post.id) }.also { replace(it) }

    fun replace(post: CommunityPost) {
        postCache[post.id] = post
        if (_myPosts.value.any { it.id == post.id }) setMyPosts(_myPosts.value.map { if (it.id == post.id) post else it })
        if (_feed.value.any { it.id == post.id }) setFeed(_feed.value.map { if (it.id == post.id) post else it })
    }

    suspend fun comments(postId: String): List<PostComment> =
        call { api.comments(postId) }.also { commentCache[postId] = it }

    suspend fun comment(postId: String, text: String): PostComment =
        call { api.comment(postId, mapOf("text" to text)) }.also { commentCache[postId] = commentCache[postId].orEmpty() + it }

    suspend fun deleteComment(id: String) {
        call { api.deleteComment(id) }
        for (key in commentCache.keys.toList()) commentCache[key] = commentCache[key].orEmpty().filter { it.id != id }
    }

    // MARK: Safety

    suspend fun report(req: ReportRequest) { call { api.report(req) } }

    suspend fun block(userId: String) {
        call { api.block(userId) }
        setFeed(_feed.value.filter { it.author.userId != userId })
    }

    suspend fun unblock(userId: String) { call { api.unblock(userId) }; refreshFeed() }

    // MARK: Photos

    /** Shrinks a photo (longest side 1600 px, JPEG) and uploads it. */
    suspend fun upload(image: Uri, maxSide: Int = 1600): UploadedImage {
        val jpeg = withContext(Dispatchers.IO) { jpeg(appContext, image, maxSide) }
            ?: throw CommunityException(null, "Couldn't read that photo")
        val part = MultipartBody.Part.createFormData("file", "photo.jpg", jpeg.toRequestBody("image/jpeg".toMediaType()))
        return call { api.uploadImage(part) }
    }

    /** The photo at `uri`, upright (EXIF), longest side ≤ maxSide, as JPEG. */
    internal fun jpeg(context: Context, uri: Uri, maxSide: Int): ByteArray? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // A bounds-only decode always returns null, so only a missing stream means "can't read it".
        (resolver.openInputStream(uri) ?: return null).use { BitmapFactory.decodeStream(it, null, bounds) }
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null
        var sample = 1
        while (longest / (sample * 2) >= maxSide) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val rotation = runCatching {
            resolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }
        }.getOrNull() ?: 0f
        val scale = minOf(1f, maxSide.toFloat() / maxOf(decoded.width, decoded.height))
        val matrix = Matrix().apply { postScale(scale, scale); postRotate(rotation) }
        val bitmap = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        return ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
            out.toByteArray()
        }
    }

    /** Signing out: forget the previous account's communities. */
    fun reset() {
        saveJob?.cancel(); saveJob = null
        restoredFor = null
        if (::appContext.isInitialized) runCatching { savedDir.deleteRecursively() }
        _mine.value = emptyList(); _feed.value = emptyList(); _feedNextBefore.value = null
        _hasLoadedMine.value = false; _hasLoadedFeed.value = false
        _me.value = null; _myPosts.value = emptyList(); _myPostsNextBefore.value = null; _hasLoadedMyPosts.value = false
        postCache.clear(); commentCache.clear(); seen.clear()
        pendingRoute.value = null; pendingInvite.value = null
        if (::prefs.isInitialized) setTermsAccepted(false)
    }
}

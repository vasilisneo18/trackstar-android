package com.vasilisneo.trackstar.data.api

import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

// Communities: walls of posts shared by their members. Open (anyone can join) or closed (join by
// request or the invite link https://trackstar.fitness/community.html?token=… → trackstar://community/…).
// Plus profiles and following. /api/communities, /api/feed, /api/posts… on the backend (CommunityController,
// PostController). Mirrors iOS's Model/Community.swift.
//
// Gson skips Kotlin defaults, so anything an older server may leave out is nullable here.
interface CommunityApi {
    @POST("communities/terms")
    suspend fun acceptTerms(): Response<Map<String, Boolean>>

    @GET("communities")
    suspend fun mine(): Response<List<CommunitySummary>>

    @GET("communities/discover")
    suspend fun discover(@Query("q") q: String): Response<List<CommunitySummary>>

    @POST("communities")
    suspend fun create(@Body body: CommunityRequest): Response<CommunitySummary>

    @PUT("communities/{id}")
    suspend fun update(@Path("id") id: String, @Body body: CommunityRequest): Response<CommunitySummary>

    @DELETE("communities/{id}")
    suspend fun delete(@Path("id") id: String): Response<Map<String, Boolean>>

    @GET("communities/{id}")
    suspend fun detail(@Path("id") id: String): Response<CommunitySummary>

    @GET("communities/invite/{token}")
    suspend fun preview(@Path("token") token: String): Response<CommunitySummary>

    @POST("communities/invite/{token}/join")
    suspend fun joinWithInvite(@Path("token") token: String): Response<CommunitySummary>

    @POST("communities/{id}/join")
    suspend fun join(@Path("id") id: String): Response<CommunitySummary>

    @POST("communities/{id}/leave")
    suspend fun leave(@Path("id") id: String): Response<Map<String, Boolean>>

    @GET("communities/{id}/members")
    suspend fun members(@Path("id") id: String): Response<CommunityMemberList>

    @POST("communities/{id}/requests/{userId}/approve")
    suspend fun approve(@Path("id") id: String, @Path("userId") userId: String): Response<Map<String, Boolean>>

    @POST("communities/{id}/requests/{userId}/decline")
    suspend fun decline(@Path("id") id: String, @Path("userId") userId: String): Response<Map<String, Boolean>>

    @DELETE("communities/{id}/members/{userId}")
    suspend fun removeMember(@Path("id") id: String, @Path("userId") userId: String): Response<Map<String, Boolean>>

    @POST("communities/{id}/invite/reset")
    suspend fun resetInvite(@Path("id") id: String): Response<CommunitySummary>

    @PUT("communities/{id}/notifications")
    suspend fun setNotifyPosts(@Path("id") id: String, @Body body: Map<String, Boolean>): Response<CommunitySummary>

    // People and following

    @GET("communities/people/{userId}")
    suspend fun profile(@Path("userId") userId: String): Response<CommunityProfile>

    @GET("communities/me")
    suspend fun me(): Response<CommunityProfile>

    @GET("communities/people/{userId}/posts")
    suspend fun personPosts(@Path("userId") userId: String, @Query("before") before: String?): Response<FeedPage>

    @PUT("communities/me/avatar")
    suspend fun setAvatar(@Body body: Map<String, String?>): Response<CommunityProfile>   // no imageId = no picture

    @PUT("communities/me/privacy")
    suspend fun setPrivate(@Body body: Map<String, Boolean>): Response<CommunityProfile>

    @POST("communities/people/{userId}/follow")
    suspend fun follow(@Path("userId") userId: String): Response<CommunityProfile>

    @DELETE("communities/people/{userId}/follow")
    suspend fun unfollow(@Path("userId") userId: String): Response<CommunityProfile>

    @DELETE("communities/people/{userId}/follower")
    suspend fun removeFollower(@Path("userId") userId: String): Response<Map<String, Boolean>>

    @GET("communities/people-search")
    suspend fun searchPeople(@Query("q") q: String): Response<List<PersonCard>>

    @GET("communities/suggested-people")
    suspend fun suggestions(): Response<List<PersonCard>>

    @GET("communities/follow-requests")
    suspend fun followRequests(): Response<List<PersonCard>>

    @POST("communities/follow-requests/{userId}/{answer}")
    suspend fun answerFollowRequest(@Path("userId") userId: String, @Path("answer") answer: String): Response<Map<String, Boolean>>

    @GET("communities/people/{userId}/followers")
    suspend fun followers(@Path("userId") userId: String): Response<List<PersonCard>>

    @GET("communities/people/{userId}/following")
    suspend fun following(@Path("userId") userId: String): Response<List<PersonCard>>

    // Feed and posts

    @GET("feed")
    suspend fun feed(@Query("before") before: String?): Response<FeedPage>

    @GET("communities/{id}/posts")
    suspend fun wall(@Path("id") id: String, @Query("before") before: String?): Response<FeedPage>

    @GET("posts/{id}")
    suspend fun post(@Path("id") id: String): Response<CommunityPost>

    @POST("communities/{id}/posts")
    suspend fun createPost(@Path("id") communityId: String, @Body body: PostRequest): Response<CommunityPost>

    @DELETE("posts/{id}")
    suspend fun deletePost(@Path("id") id: String): Response<Map<String, Boolean>>

    @PUT("posts/{id}/pin")
    suspend fun pin(@Path("id") id: String): Response<CommunityPost>

    @DELETE("posts/{id}/pin")
    suspend fun unpin(@Path("id") id: String): Response<CommunityPost>

    @POST("posts/{id}/like")
    suspend fun like(@Path("id") id: String): Response<CommunityPost>

    @DELETE("posts/{id}/like")
    suspend fun unlike(@Path("id") id: String): Response<CommunityPost>

    @GET("posts/{id}/comments")
    suspend fun comments(@Path("id") postId: String): Response<List<PostComment>>

    @POST("posts/{id}/comments")
    suspend fun comment(@Path("id") postId: String, @Body body: Map<String, String>): Response<PostComment>

    @DELETE("post-comments/{id}")
    suspend fun deleteComment(@Path("id") id: String): Response<Map<String, Boolean>>

    // Safety

    @POST("reports")
    suspend fun report(@Body body: ReportRequest): Response<Map<String, Boolean>>

    @POST("blocks/{userId}")
    suspend fun block(@Path("userId") userId: String): Response<Map<String, Boolean>>

    @DELETE("blocks/{userId}")
    suspend fun unblock(@Path("userId") userId: String): Response<Map<String, Boolean>>

    // Photos

    @Multipart
    @POST("images")
    suspend fun uploadImage(@Part file: MultipartBody.Part): Response<UploadedImage>
}

data class CommunitySummary(
    val id: String,
    val name: String,
    val description: String?,
    val visibility: String,
    val coverUrl: String?,
    val memberCount: Int,
    /** null (not a member), "active" or "pending" (asked to join). */
    val myStatus: String?,
    val isOwner: Boolean,
    val notifyPosts: Boolean,
    val inviteLink: String?,
    val pendingCount: Int,
    val lastPostAt: Long?,
    /** Owned by Trackstar: no Report. */
    val official: Boolean?,
) {
    val isClosed get() = visibility == "closed"
    val isMember get() = myStatus == "active"
    val isPending get() = myStatus == "pending"
    val isOfficial get() = official == true
}

data class CommunityPerson(
    val userId: String,
    val name: String,
    val initials: String,
    val isOwner: Boolean,
    val isMe: Boolean,
    /** When they joined (or asked to, for a request), epoch ms. */
    val joinedAt: Long?,
    val avatarUrl: String?,
)

data class CommunityMemberList(
    val members: List<CommunityPerson>?,
    val requests: List<CommunityPerson>?,
)

enum class FollowStatus { NONE, PENDING, FOLLOWING;
    companion object {
        fun of(raw: String?) = when (raw) { "pending" -> PENDING; "following" -> FOLLOWING; else -> NONE }
    }
}

data class CommunityProfile(
    val userId: String,
    val name: String,
    val initials: String,
    val role: String?,
    val sharedCommunities: List<CommunitySummary>?,
    val blocked: Boolean,
    val avatarUrl: String?,
    val isMe: Boolean?,
    val isPrivate: Boolean?,
    /** none / pending / following — mine towards them. */
    val followStatus: String?,
    val followsMe: Boolean?,
    val followerCount: Int?,
    val followingCount: Int?,
    val postCount: Int?,
    val canSeePosts: Boolean?,
    /** People asking to follow me (my own profile). */
    val requestCount: Int?,
    /** A Trackstar account: no Block / Report. */
    val official: Boolean?,
) {
    val follow get() = FollowStatus.of(followStatus)
    val isOfficial get() = official == true
}

/** Someone in a list: followers, following, follow requests, suggestions. */
data class PersonCard(
    val userId: String,
    val name: String,
    val initials: String,
    val avatarUrl: String?,
    val followStatus: String?,
    val isMe: Boolean,
    /** Why they're suggested: coach / athlete / community. */
    val reason: String?,
    val sharedCommunities: Int,
) {
    val follow get() = FollowStatus.of(followStatus)
}

data class PostAuthor(
    val userId: String,
    val name: String,
    val initials: String,
    val avatarUrl: String?,
    /** A Trackstar account: its posts and comments can't be reported, nor it blocked. */
    val official: Boolean?,
) {
    val isOfficial get() = official == true
}

/** The activity or workout shared with a post (a snapshot taken when it was posted). */
data class PostAttachment(
    val kind: String,
    val refId: String?,
    val title: String?,
    val activityType: String?,
    val distanceMeters: Double?,
    val movingSeconds: Int?,
    val elevationGainMeters: Double?,
    val polyline: String?,
    val verticalMeters: Double?,
    val runs: Int?,
    val topSpeedKmh: Double?,
    val durationSeconds: Int?,
    val exerciseCount: Int?,
    val setCount: Int?,
    /** A shared workout's exercises and logged sets (older posts don't have them). */
    val exercises: List<PostExercise>?,
) {
    val isActivity get() = kind == "activity"
}

/** One exercise of a shared workout, with the sets that were logged. */
data class PostExercise(val name: String, val sets: List<PostSet>)

/** A logged set: value + kind ("reps" | "duration" | "distance") and the weight (kg) or band. */
data class PostSet(val kind: String, val value: String, val weight: String? = null, val band: String? = null)

data class CommunityPost(
    val id: String,
    val communityId: String,
    val communityName: String,
    val author: PostAuthor,
    val text: String,
    val imageUrls: List<String>?,
    val attachment: PostAttachment?,
    val likeCount: Int,
    val commentCount: Int,
    val likedByMe: Boolean,
    val createdAt: Long,
    val isMine: Boolean,
    val canDelete: Boolean,
    /** Pinned to the top of its community's page. */
    val pinned: Boolean?,
    val canPin: Boolean?,
) {
    val images get() = imageUrls.orEmpty()
    val isPinned get() = pinned == true
}

data class FeedPage(
    val posts: List<CommunityPost>?,
    val nextBefore: String?,
    /** First feed page: pinned posts of communities I just joined (shown once, on top). */
    val welcome: List<CommunityPost>?,
)

data class PostComment(
    val id: String,
    val postId: String,
    val author: PostAuthor,
    val text: String,
    val createdAt: Long,
    val isMine: Boolean,
    val canDelete: Boolean,
)

data class UploadedImage(val id: String, val url: String)

// Requests

data class CommunityRequest(
    val name: String,
    val description: String,
    /** "open" | "closed" */
    val visibility: String,
    val coverImageId: String?,
)

data class PostAttachmentRequest(
    /** "activity" | "workout" */
    val kind: String,
    /** The activity's / workout's client id. */
    val refId: String,
    val title: String?,
    val exerciseCount: Int?,
    val setCount: Int?,
    val exercises: List<PostExercise>? = null,
)

data class PostRequest(val text: String, val imageIds: List<String>, val attachment: PostAttachmentRequest?)

data class ReportRequest(
    /** post / comment / community / user */
    val targetType: String,
    val targetId: String,
    val reason: String,
    val details: String?,
)

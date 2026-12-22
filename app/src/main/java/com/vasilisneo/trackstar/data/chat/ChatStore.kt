package com.vasilisneo.trackstar.data.chat

import com.vasilisneo.trackstar.data.api.NetworkClient
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.auth.apiCall
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

// The chat between an athlete and their coach (ChatController on the backend). The athlete's
// exercise comments and set notes can be copied in by the server (My Coach → Notes in chat), each
// with a `ref` to the exercise or set it's about. iOS: Store/ChatStore.swift.
interface ChatApi {
    @GET("chat/threads")
    suspend fun threads(): Response<List<ChatThread>>

    @GET("chat/{otherId}/messages")
    suspend fun messages(
        @Path("otherId") otherId: String,
        @Query("before") before: Long? = null,
        @Query("after") after: Long? = null,
    ): Response<List<ChatMessage>>

    @POST("chat/{otherId}/messages")
    suspend fun send(@Path("otherId") otherId: String, @Body body: SendBody): Response<ChatMessage>

    @POST("chat/{otherId}/read")
    suspend fun read(@Path("otherId") otherId: String): Response<Map<String, Any>>

    @DELETE("chat/messages/{id}")
    suspend fun delete(@Path("id") id: String): Response<Map<String, Any>>
}

data class SendBody(val text: String)

/** What a message is about: kind "exercise" (a plan exercise's comment) or "set" (a logged set's note). */
data class ChatRef(
    val kind: String = "exercise",
    val exerciseId: String? = null,
    val exerciseName: String? = null,
    val weekIdentifier: String? = null,
    val sessionId: String? = null,
    val setId: String? = null,
    val setIndex: Int? = null,
    val detail: String? = null,   // what the set logged, e.g. "8 reps @ 80 kg"
    val date: String? = null,     // the workout's (set) or the plan session's (exercise) day, yyyy-MM-dd
    val sessionTitle: String? = null,
) {
    val isSet: Boolean get() = kind == "set"
}

data class ChatMessage(
    val id: String = "",
    val senderId: String = "",
    val senderName: String? = null,
    val text: String = "",
    val createdAt: Long = 0,   // epoch ms
    val readAt: Long? = null,
    val ref: ChatRef? = null,
)

data class ChatThread(
    val userId: String = "",
    val name: String = "",
    val avatarUrl: String? = null,
    val isCoach: Boolean = false,   // the other person is my coach (otherwise one of my athletes)
    val lastMessage: ChatMessage? = null,
    val unread: Int = 0,
) {
    val initials: String get() = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }.uppercase()
}

object ChatStore {
    private val api: ChatApi get() = NetworkClient.chatApi

    private val _threads = MutableStateFlow<List<ChatThread>>(emptyList())
    val threads: StateFlow<List<ChatThread>> = _threads
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded

    /** A tapped chat push: the person to open, on Home (my coach) or the coach tab (an athlete). */
    val pendingCoachChat = MutableStateFlow<String?>(null)
    val pendingAthleteChat = MutableStateFlow<String?>(null)
    /** The person whose conversation is on screen — their pushes don't notify. */
    @Volatile var openConversation: String? = null

    private val _arrived = MutableSharedFlow<String>(extraBufferCapacity = 8)
    /** A chat push arrived from this person: an open conversation fetches at once. */
    val arrived = _arrived.asSharedFlow()
    fun messageArrived(fromId: String) { _arrived.tryEmit(fromId) }

    fun coachThread(list: List<ChatThread>) = list.firstOrNull { it.isCoach }
    fun unreadFromAthletes(list: List<ChatThread>) = list.filterNot { it.isCoach }.sumOf { it.unread }

    suspend fun refresh() {
        (apiCall { api.threads() } as? ApiResult.Success)?.let { _threads.value = it.data }
        _loaded.value = true
    }

    /** The latest page, the page before [before], or everything after [after] — oldest first. */
    suspend fun messages(otherId: String, before: Long? = null, after: Long? = null) =
        apiCall { api.messages(otherId, before, after) }

    suspend fun send(otherId: String, text: String) = apiCall { api.send(otherId, SendBody(text)) }.also { r ->
        if (r is ApiResult.Success) _threads.value = _threads.value.map { if (it.userId == otherId) it.copy(lastMessage = r.data) else it }
    }

    suspend fun markRead(otherId: String) {
        _threads.value = _threads.value.map { if (it.userId == otherId) it.copy(unread = 0) else it }
        apiCall { api.read(otherId) }
    }

    suspend fun delete(id: String) = apiCall { api.delete(id) }

    fun reset() {
        _threads.value = emptyList(); _loaded.value = false
        pendingCoachChat.value = null; pendingAthleteChat.value = null; openConversation = null
    }
}

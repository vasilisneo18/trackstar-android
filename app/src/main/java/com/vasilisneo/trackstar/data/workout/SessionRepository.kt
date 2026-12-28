package com.vasilisneo.trackstar.data.workout

import com.vasilisneo.trackstar.data.api.NetworkClient
import com.vasilisneo.trackstar.data.api.WorkoutSessionRequest
import com.vasilisneo.trackstar.data.api.WorkoutSessionResponse
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.auth.AuthTokenHolder
import com.vasilisneo.trackstar.data.auth.apiCall
import com.vasilisneo.trackstar.data.local.LocalStore
import com.vasilisneo.trackstar.data.local.Outbox
import com.vasilisneo.trackstar.data.local.WorkoutSessionEntity
import java.util.UUID

// Fetches completed sessions (GET /api/sessions) and saves a finished session
// (POST /api/sessions, upserted by clientId on the backend).
//
// getSessions() is cache-then-network: a successful fetch refreshes the Room cache, and a network
// failure falls back to the last cached set so history/stats keep working offline (mirrors iOS's
// SessionHistoryStore Realm fallback). saveSession() stays online-only in this phase — offline
// writes come with the pending-sync outbox (Phase 3).
// `open` so tests can substitute a fake getSessions() when constructor-injected into a view model
// (no mocking framework in the project).
open class SessionRepository {
    private val api = NetworkClient.sessionApi

    open suspend fun getSessions(): ApiResult<List<WorkoutSessionResponse>> {
        val userId = AuthTokenHolder.userId
        return when (val result = apiCall { api.getSessions() }) {
            is ApiResult.Success -> {
                if (userId != null) cacheSessions(userId, result.data)
                result
            }
            is ApiResult.Error -> {
                // Only serve stale sessions on a genuine connectivity failure, not a server error.
                val cached = if (userId != null && result.offline) loadCached(userId) else emptyList()
                if (cached.isNotEmpty()) ApiResult.Success(cached) else result
            }
        }
    }

    // Saves a finished session; if offline, queues it in the outbox (replayed on reconnect) and
    // optimistically adds it to the local cache + returns Success echoing the request, so history/
    // stats reflect the workout immediately and it's never lost.
    suspend fun saveSession(request: WorkoutSessionRequest): ApiResult<WorkoutSessionResponse> {
        val result = apiCall { api.saveSession(request) }
        // Offline, or the login died: kept on the phone and sent later, so the workout isn't lost.
        if (result is ApiResult.Error && (result.offline || result.signedOut)) {
            Outbox.enqueueSessionSave(request)
            AuthTokenHolder.userId?.let { cacheOne(it, request.toEcho()) }
            com.vasilisneo.trackstar.data.wear.WearBridge.sendToday()
            return ApiResult.Success(request.toEcho())
        }
        // Kept with the cached history at once, and the watch's Today shows it done.
        if (result is ApiResult.Success) {
            AuthTokenHolder.userId?.let { cacheOne(it, result.data.copy(clientId = result.data.clientId ?: request.clientId)) }
            com.vasilisneo.trackstar.data.wear.WearBridge.sendToday()
        }
        return result
    }

    /** Deletes a finished session (the report's bin button) and drops it from the local cache.
     *  Needs a connection — returns false otherwise. iOS: SessionHistoryStore.delete. */
    suspend fun deleteSession(clientId: String): Boolean {
        val ok = apiCall { api.deleteSession(clientId) } is ApiResult.Success
        if (ok) AuthTokenHolder.userId?.let { userId ->
            if (LocalStore.isReady) runCatching { LocalStore.db.workoutSessionDao().delete(userId, clientId) }
        }
        return ok
    }

    private fun WorkoutSessionRequest.toEcho() = WorkoutSessionResponse(
        id = null,
        clientId = clientId,
        date = date,
        durationSeconds = durationSeconds,
        sessionData = sessionData,
    )

    private suspend fun cacheOne(userId: String, session: WorkoutSessionResponse) {
        if (!LocalStore.isReady) return
        runCatching {
            LocalStore.db.workoutSessionDao().insertAll(
                listOf(
                    WorkoutSessionEntity(
                        userId = userId,
                        cacheKey = session.clientId ?: session.id ?: UUID.randomUUID().toString(),
                        date = session.date,
                        json = LocalStore.gson.toJson(session),
                    ),
                ),
            )
        }
    }

    // --- cache helpers -------------------------------------------------------

    private suspend fun cacheSessions(userId: String, sessions: List<WorkoutSessionResponse>) {
        if (!LocalStore.isReady) return
        runCatching {
            val gson = LocalStore.gson
            val rows = sessions.map { s ->
                WorkoutSessionEntity(
                    userId = userId,
                    cacheKey = s.clientId ?: s.id ?: UUID.randomUUID().toString(),
                    date = s.date,
                    json = gson.toJson(s),
                )
            }
            LocalStore.db.workoutSessionDao().replaceUser(userId, rows)
        }
    }

    private suspend fun loadCached(userId: String): List<WorkoutSessionResponse> {
        if (!LocalStore.isReady) return emptyList()
        return runCatching {
            val gson = LocalStore.gson
            LocalStore.db.workoutSessionDao().loadJson(userId)
                .mapNotNull { runCatching { gson.fromJson(it, WorkoutSessionResponse::class.java) }.getOrNull() }
        }.getOrDefault(emptyList())
    }

    // Cache-only peek (no network) of the locally stored sessions — for instant paint of the
    // workout/history/stats screens before the network refresh lands. Null when nothing is cached.
    open suspend fun cachedSessions(): List<WorkoutSessionResponse>? =
        AuthTokenHolder.userId?.let { loadCached(it).ifEmpty { null } }
}

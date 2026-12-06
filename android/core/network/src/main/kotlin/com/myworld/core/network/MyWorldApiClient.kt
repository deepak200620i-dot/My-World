package com.myworld.core.network

import com.myworld.core.common.DispatcherProvider
import com.myworld.core.model.AppSessionState
import com.myworld.core.model.CoupleSpace
import com.myworld.core.model.CoupleStatus
import com.myworld.core.model.CreatedInvite
import com.myworld.core.model.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

@Singleton
class MyWorldApiClient @Inject constructor(
    @Named("authed") private val client: OkHttpClient,
    private val config: BackendEndpointConfig,
    private val json: Json,
    private val dispatchers: DispatcherProvider,
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val baseUrl get() = config.apiBaseUrl.trimEnd('/')

    suspend fun signInWithGoogle(idToken: String, deviceId: String): AuthTokensResponseDto =
        post("/api/v1/auth/google", GoogleSignInRequestDto(idToken, deviceId))

    suspend fun logout(refreshToken: String?) {
        postUnit("/api/v1/auth/logout", LogoutRequestDto(refreshToken))
    }

    suspend fun getMe(): UserProfileDto = get("/api/v1/users/me")

    suspend fun updateDisplayName(displayName: String): UserProfileDto =
        patch("/api/v1/users/me", UpdateProfileRequestDto(displayName))

    suspend fun deleteAccount() = delete("/api/v1/users/me")

    suspend fun getCurrentCouple(): CoupleSpaceDto? =
        getNullable("/api/v1/couples/current")

    suspend fun createCoupleSpace(): CoupleSpaceDto =
        postEmpty("/api/v1/couples")

    suspend fun createInvite(coupleId: String): CreatedInviteResponseDto =
        postEmpty("/api/v1/couples/$coupleId/invites")

    suspend fun revokeInvite(coupleId: String, inviteId: String) =
        delete("/api/v1/couples/$coupleId/invites/$inviteId")

    suspend fun joinCouple(inviteCode: String): CoupleSpaceDto =
        post("/api/v1/couples/join", JoinCoupleRequestDto(inviteCode))

    suspend fun unlinkCouple(coupleId: String) {
        postUnit("/api/v1/couples/$coupleId/unlink", UnlinkCoupleRequestDto(confirm = true))
    }

    private suspend inline fun <reified Res> get(path: String): Res = withContext(dispatchers.io) {
        executeJson(Request.Builder().url("$baseUrl$path").get().build())
    }

    private suspend inline fun <reified Res> getNullable(path: String): Res? = withContext(dispatchers.io) {
        val request = Request.Builder().url("$baseUrl$path").get().build()
        client.newCall(request).execute().use { resp ->
            if (resp.code == 404) return@withContext null
            parseOrThrow(resp.code, resp.body?.string().orEmpty())
        }
    }

    private suspend inline fun <reified Req, reified Res> post(path: String, body: Req): Res =
        withContext(dispatchers.io) {
            val payload = json.encodeToString(body).toRequestBody(jsonMedia)
            executeJson(Request.Builder().url("$baseUrl$path").post(payload).build())
        }

    private suspend inline fun <reified Res> postEmpty(path: String): Res =
        withContext(dispatchers.io) {
            val empty = "".toRequestBody(jsonMedia)
            executeJson(Request.Builder().url("$baseUrl$path").post(empty).build())
        }

    private suspend inline fun <reified Req> postUnit(path: String, body: Req): Unit =
        withContext(dispatchers.io) {
            val payload = json.encodeToString(body).toRequestBody(jsonMedia)
            val request = Request.Builder().url("$baseUrl$path").post(payload).build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) throw toApiException(resp.code, resp.body?.string().orEmpty())
            }
        }

    private suspend inline fun <reified Req, reified Res> patch(path: String, body: Req): Res =
        withContext(dispatchers.io) {
            val payload = json.encodeToString(body).toRequestBody(jsonMedia)
            executeJson(Request.Builder().url("$baseUrl$path").patch(payload).build())
        }

    private suspend fun delete(path: String): Unit = withContext(dispatchers.io) {
        val request = Request.Builder().url("$baseUrl$path").delete().build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw toApiException(resp.code, resp.body?.string().orEmpty())
        }
    }

    private inline fun <reified Res> executeJson(request: Request): Res {
        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            return parseOrThrow(resp.code, raw)
        }
    }

    private inline fun <reified Res> parseOrThrow(code: Int, raw: String): Res {
        if (code !in 200..299) {
            throw toApiException(code, raw)
        }
        return json.decodeFromString(raw)
    }

    private fun toApiException(code: Int, raw: String): ApiException {
        val parsed = runCatching { json.decodeFromString<ApiErrorDto>(raw) }.getOrNull()
        return ApiException(
            httpStatus = code,
            errorCode = parsed?.code ?: "HTTP_$code",
            message = parsed?.message ?: "Request failed ($code)",
        )
    }
}

@Singleton
class SessionRepository @Inject constructor(
    private val api: MyWorldApiClient,
    private val tokenStore: TokenStore,
    authenticator: TokenRefreshAuthenticator,
) {
    private val _state = MutableStateFlow<AppSessionState>(AppSessionState.Loading)
    val state: StateFlow<AppSessionState> = _state.asStateFlow()

    init {
        authenticator.onSessionExpired = {
            _state.value = AppSessionState.SignedOut
        }
    }

    suspend fun bootstrapSession() {
        val tokens = tokenStore.read()
        if (tokens == null) {
            _state.value = AppSessionState.SignedOut
            return
        }
        runCatching {
            val user = api.getMe().toDomain()
            val couple = api.getCurrentCouple()?.toDomain()
            applyState(user, couple)
        }.onFailure { err ->
            if (err is ApiException && err.httpStatus == 401) {
                tokenStore.clear()
                _state.value = AppSessionState.SignedOut
            } else {
                // Keep tokens on transient network errors; surface signed-out only if unauthenticated.
                _state.value = AppSessionState.SignedOut
            }
        }
    }

    suspend fun signInWithGoogle(idToken: String) {
        val deviceId = tokenStore.getOrCreateDeviceId()
        val tokens = api.signInWithGoogle(idToken, deviceId)
        tokenStore.write(
            StoredAuthTokens(
                accessToken = tokens.accessToken,
                refreshToken = tokens.refreshToken,
                deviceId = deviceId,
            ),
        )
        val couple = api.getCurrentCouple()?.toDomain()
        applyState(tokens.user.toDomain(), couple)
    }

    suspend fun createCoupleSpace(): CoupleSpace {
        val created = api.createCoupleSpace().toDomain()
        val user = currentUserOrFetch()
        applyState(user, created)
        return created
    }

    suspend fun createInvite(coupleId: String): CreatedInvite {
        val invite = api.createInvite(coupleId).toDomain()
        refreshCoupleState()
        return invite
    }

    suspend fun revokeInvite(coupleId: String, inviteId: String) {
        api.revokeInvite(coupleId, inviteId)
        refreshCoupleState()
    }

    suspend fun joinCouple(inviteCode: String) {
        val couple = api.joinCouple(inviteCode).toDomain()
        val user = currentUserOrFetch()
        applyState(user, couple)
    }

    suspend fun refreshCoupleState() {
        val user = currentUserOrFetch()
        val couple = api.getCurrentCouple()?.toDomain()
        applyState(user, couple)
    }

    suspend fun updateDisplayName(displayName: String): UserProfile {
        val updated = api.updateDisplayName(displayName).toDomain()
        val couple = api.getCurrentCouple()?.toDomain()
        applyState(updated, couple)
        return updated
    }

    suspend fun unlinkCouple(coupleId: String) {
        api.unlinkCouple(coupleId)
        val user = currentUserOrFetch()
        _state.value = AppSessionState.NeedsCoupleLinking(user = user, pendingSpace = null)
    }

    suspend fun signOut() {
        val refreshToken = tokenStore.read()?.refreshToken
        runCatching { api.logout(refreshToken) }
        tokenStore.clear()
        _state.value = AppSessionState.SignedOut
    }

    suspend fun deleteAccount() {
        api.deleteAccount()
        tokenStore.clear()
        _state.value = AppSessionState.SignedOut
    }

    private suspend fun currentUserOrFetch(): UserProfile {
        return when (val current = _state.value) {
            is AppSessionState.NeedsCoupleLinking -> current.user
            is AppSessionState.Linked -> current.user
            else -> api.getMe().toDomain()
        }
    }

    private fun applyState(user: UserProfile, couple: CoupleSpace?) {
        _state.value = if (couple != null && couple.status == CoupleStatus.ACTIVE && couple.members.size >= 2) {
            AppSessionState.Linked(user = user, couple = couple)
        } else {
            AppSessionState.NeedsCoupleLinking(user = user, pendingSpace = couple)
        }
    }
}

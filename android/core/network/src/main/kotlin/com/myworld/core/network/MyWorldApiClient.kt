package com.myworld.core.network

import com.myworld.core.common.DispatcherProvider
import com.myworld.core.database.dao.HomeCacheDao
import com.myworld.core.database.entity.CachedCoupleEntity
import com.myworld.core.database.entity.CachedMoodEntity
import com.myworld.core.model.AppSessionState
import com.myworld.core.model.CoupleSpace
import com.myworld.core.model.CoupleStatus
import com.myworld.core.model.CreatedInvite
import com.myworld.core.model.DeleteMessageScope
import com.myworld.core.model.MoodExpiryOption
import com.myworld.core.model.MoodPreset
import com.myworld.core.model.MoodStatus
import com.myworld.core.model.NotificationPreference
import com.myworld.core.model.PrivacySettings
import com.myworld.core.model.UpdateCoupleSettingsInput
import com.myworld.core.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

@Serializable
private data class CachedSessionSnapshotDto(
    val user: UserProfileDto,
    val couple: CoupleSpaceDto? = null,
)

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

    suspend fun updateCoupleSettings(
        coupleId: String,
        input: UpdateCoupleSettingsInput,
    ): CoupleSpaceDto = patch(
        "/api/v1/couples/$coupleId/settings",
        UpdateCoupleSettingsRequestDto.fromInput(input),
    )

    suspend fun getActiveMoods(coupleId: String): List<MoodStatusDto> =
        get("/api/v1/couples/$coupleId/mood")

    suspend fun upsertMood(
        coupleId: String,
        mood: MoodPreset,
        optionalText: String?,
        expiry: MoodExpiryOption,
        timezoneId: String = ZoneId.systemDefault().id,
    ): MoodStatusDto = put(
        "/api/v1/couples/$coupleId/mood",
        UpdateMoodRequestDto(
            moodCode = mood.name,
            optionalText = optionalText,
            expiryOption = expiry.name,
            timezone = timezoneId,
        ),
    )

    suspend fun clearMood(coupleId: String) =
        delete("/api/v1/couples/$coupleId/mood")

    suspend fun sendTextMessage(
        coupleId: String,
        clientMessageId: String,
        body: String,
        replyToMessageId: String? = null,
    ): ChatMessageDto = post(
        "/api/v1/couples/$coupleId/messages",
        SendMessageRequestDto(
            clientMessageId = clientMessageId,
            messageType = "TEXT",
            body = body,
            replyToMessageId = replyToMessageId,
        ),
    )

    suspend fun sendTypedMessage(
        coupleId: String,
        clientMessageId: String,
        messageType: String,
        body: String? = null,
        replyToMessageId: String? = null,
        mediaObjectId: String? = null,
        stickerId: String? = null,
    ): ChatMessageDto = post(
        "/api/v1/couples/$coupleId/messages",
        SendMessageRequestDto(
            clientMessageId = clientMessageId,
            messageType = messageType,
            body = body,
            replyToMessageId = replyToMessageId,
            mediaObjectId = mediaObjectId,
            stickerId = stickerId,
        ),
    )

    suspend fun initiateMediaUpload(
        coupleId: String,
        mimeType: String,
        sizeBytes: Long,
        fileName: String?,
        durationMs: Long?,
    ): UploadIntentResponseDto = post(
        "/api/v1/couples/$coupleId/media/upload-intent",
        UploadIntentRequestDto(mimeType, sizeBytes, fileName, durationMs),
    )

    suspend fun completeMediaUpload(
        coupleId: String,
        mediaId: String,
        parts: List<UploadedPartReceiptDto>,
    ): CompleteUploadResponseDto = post(
        "/api/v1/couples/$coupleId/media/$mediaId/complete",
        CompleteUploadRequestDto(parts = parts),
    )

    suspend fun getMediaDownloadUrl(
        coupleId: String,
        mediaId: String,
    ): MediaDownloadResponseDto = get("/api/v1/couples/$coupleId/media/$mediaId/download-url")

    suspend fun getExpressionsCatalog(
        coupleId: String,
        category: String? = null,
        query: String? = null,
    ): ExpressionsSearchResponseDto {
        val params = buildList {
            if (!category.isNullOrBlank()) add("category=${java.net.URLEncoder.encode(category, "UTF-8")}")
            if (!query.isNullOrBlank()) add("query=${java.net.URLEncoder.encode(query, "UTF-8")}")
        }
        val suffix = if (params.isEmpty()) "" else "?${params.joinToString("&")}"
        return get("/api/v1/couples/$coupleId/expressions/catalog$suffix")
    }

    suspend fun getExpressionFavorites(coupleId: String): List<String> =
        get("/api/v1/couples/$coupleId/expressions/favorites")

    suspend fun addExpressionFavorite(coupleId: String, assetId: String) {
        putEmpty("/api/v1/couples/$coupleId/expressions/favorites/$assetId")
    }

    suspend fun removeExpressionFavorite(coupleId: String, assetId: String) {
        delete("/api/v1/couples/$coupleId/expressions/favorites/$assetId")
    }

    suspend fun startCall(coupleId: String, callType: String): CallSessionJoinResponseDto =
        post("/api/v1/couples/$coupleId/calls", StartCallRequestDto(callType))

    suspend fun getActiveCall(coupleId: String): CallSessionJoinResponseDto? {
        val request = Request.Builder().url("$baseUrl/api/v1/couples/$coupleId/calls/active").get().build()
        return withContext(dispatchers.io) {
            client.newCall(request).execute().use { resp ->
                if (resp.code == 204 || resp.code == 404) return@withContext null
                parseOrThrow(resp.code, resp.body?.string().orEmpty())
            }
        }
    }

    suspend fun answerCall(coupleId: String, callId: String): CallSessionJoinResponseDto =
        postEmpty("/api/v1/couples/$coupleId/calls/$callId/answer")

    suspend fun rejectCall(coupleId: String, callId: String): CallSessionDto =
        postEmpty("/api/v1/couples/$coupleId/calls/$callId/reject")

    suspend fun endCall(coupleId: String, callId: String, reason: String? = null): CallSessionDto =
        post("/api/v1/couples/$coupleId/calls/$callId/end", EndCallRequestDto(reason))

    suspend fun relayCallSignal(coupleId: String, callId: String, signalType: String, payload: String?) {
        postUnit(
            "/api/v1/couples/$coupleId/calls/$callId/signal",
            RelayCallSignalRequestDto(signalType, payload),
        )
    }

    suspend fun syncMessagesAfter(
        coupleId: String,
        afterSeq: Long,
        limit: Int = 50,
    ): MessageSyncPageDto = get("/api/v1/couples/$coupleId/messages?afterSeq=$afterSeq&limit=$limit")

    suspend fun historyMessagesBefore(
        coupleId: String,
        beforeSeq: Long? = null,
        limit: Int = 30,
    ): MessageSyncPageDto {
        val query = if (beforeSeq != null) "beforeSeq=$beforeSeq&limit=$limit" else "limit=$limit"
        return get("/api/v1/couples/$coupleId/messages?$query")
    }

    suspend fun ackDelivered(coupleId: String, messageIds: List<String>) {
        if (messageIds.isEmpty()) return
        postUnit("/api/v1/couples/$coupleId/messages/ack-delivered", AckMessagesRequestDto(messageIds))
    }

    suspend fun ackRead(coupleId: String, messageIds: List<String>) {
        if (messageIds.isEmpty()) return
        postUnit("/api/v1/couples/$coupleId/messages/ack-read", AckMessagesRequestDto(messageIds))
    }

    suspend fun deleteMessage(coupleId: String, serverMessageId: String, scope: DeleteMessageScope) {
        delete("/api/v1/couples/$coupleId/messages/$serverMessageId?scope=${scope.name}")
    }

    suspend fun updatePrivacy(
        readReceiptsEnabled: Boolean?,
        typingIndicatorsEnabled: Boolean?,
    ): PrivacySettingsDto = patch(
        "/api/v1/users/me/privacy",
        UpdatePrivacyRequestDto(readReceiptsEnabled, typingIndicatorsEnabled),
    )

    suspend fun registerFcmToken(fcmToken: String) {
        putUnit("/api/v1/devices/fcm-token", RegisterFcmTokenRequestDto(fcmToken))
    }

    suspend fun getNotificationPreferences(): List<NotificationPreferenceDto> =
        get("/api/v1/notifications/preferences")

    suspend fun updateNotificationPreference(pref: NotificationPreference): NotificationPreferenceDto =
        put(
            "/api/v1/notifications/preferences",
            UpdateNotificationPreferenceRequestDto(
                category = pref.category,
                enabled = pref.enabled,
                previewMode = pref.previewMode,
                quietHoursStart = pref.quietHoursStart,
                quietHoursEnd = pref.quietHoursEnd,
            ),
        )

    suspend fun listCalendarEvents(coupleId: String, timezoneId: String): List<CalendarEventDto> =
        get("/api/v1/couples/$coupleId/calendar-events?timezone=${java.net.URLEncoder.encode(timezoneId, "UTF-8")}")

    suspend fun createCalendarEvent(
        coupleId: String,
        request: CreateCalendarEventRequestDto,
    ): CalendarEventDto = post("/api/v1/couples/$coupleId/calendar-events", request)

    suspend fun updateCalendarEvent(
        coupleId: String,
        eventId: String,
        request: UpdateCalendarEventRequestDto,
    ): CalendarEventDto = patch("/api/v1/couples/$coupleId/calendar-events/$eventId", request)

    suspend fun deleteCalendarEvent(coupleId: String, eventId: String) {
        delete("/api/v1/couples/$coupleId/calendar-events/$eventId")
    }

    suspend fun listVirtualDates(coupleId: String): List<VirtualDateDto> =
        get("/api/v1/couples/$coupleId/virtual-dates")

    suspend fun createVirtualDate(
        coupleId: String,
        request: CreateVirtualDateRequestDto,
    ): VirtualDateDto = post("/api/v1/couples/$coupleId/virtual-dates", request)

    suspend fun updateVirtualDate(
        coupleId: String,
        dateId: String,
        request: UpdateVirtualDateRequestDto,
    ): VirtualDateDto = patch("/api/v1/couples/$coupleId/virtual-dates/$dateId", request)

    suspend fun startVirtualDate(coupleId: String, dateId: String): VirtualDateDto =
        postEmpty("/api/v1/couples/$coupleId/virtual-dates/$dateId/start")

    suspend fun completeVirtualDate(coupleId: String, dateId: String): VirtualDateDto =
        postEmpty("/api/v1/couples/$coupleId/virtual-dates/$dateId/complete")

    suspend fun cancelVirtualDate(coupleId: String, dateId: String): VirtualDateDto =
        postEmpty("/api/v1/couples/$coupleId/virtual-dates/$dateId/cancel")

    suspend fun deleteVirtualDate(coupleId: String, dateId: String) {
        delete("/api/v1/couples/$coupleId/virtual-dates/$dateId")
    }

    suspend fun getVirtualDateActivityBank(): List<ActivityDeckDto> =
        get("/api/v1/virtual-dates/activity-bank")

    suspend fun listGameSessions(coupleId: String): List<GameSessionDto> =
        get("/api/v1/couples/$coupleId/games")

    suspend fun createGameSession(coupleId: String, gameType: String): GameSessionDto =
        post("/api/v1/couples/$coupleId/games", CreateGameSessionRequestDto(gameType))

    suspend fun getGameSession(coupleId: String, sessionId: String): GameSessionDto =
        get("/api/v1/couples/$coupleId/games/$sessionId")

    suspend fun submitGameMove(
        coupleId: String,
        sessionId: String,
        request: SubmitGameMoveRequestDto,
    ): GameSessionDto = post("/api/v1/couples/$coupleId/games/$sessionId/moves", request)

    suspend fun forfeitGameSession(coupleId: String, sessionId: String): GameSessionDto =
        postEmpty("/api/v1/couples/$coupleId/games/$sessionId/forfeit")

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

    private suspend inline fun <reified Req, reified Res> put(path: String, body: Req): Res =
        withContext(dispatchers.io) {
            val payload = json.encodeToString(body).toRequestBody(jsonMedia)
            executeJson(Request.Builder().url("$baseUrl$path").put(payload).build())
        }

    private suspend inline fun <reified Req> putUnit(path: String, body: Req): Unit =
        withContext(dispatchers.io) {
            val payload = json.encodeToString(body).toRequestBody(jsonMedia)
            val request = Request.Builder().url("$baseUrl$path").put(payload).build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) throw toApiException(resp.code, resp.body?.string().orEmpty())
            }
        }

    private suspend fun putEmpty(path: String): Unit = withContext(dispatchers.io) {
        val empty = "".toRequestBody(jsonMedia)
        val request = Request.Builder().url("$baseUrl$path").put(empty).build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw toApiException(resp.code, resp.body?.string().orEmpty())
        }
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
    private val homeCacheDao: HomeCacheDao,
    private val json: Json,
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

        // Render cached session/couple immediately if available so cold-start works offline.
        val cached = homeCacheDao.getCouple()?.let { entity ->
            runCatching { json.decodeFromString<CachedSessionSnapshotDto>(entity.payloadJson) }.getOrNull()
        }
        if (cached != null) {
            applyState(cached.user.toDomain(), cached.couple?.toDomain())
        }

        runCatching {
            val userDto = api.getMe()
            val coupleDto = api.getCurrentCouple()
            cacheSnapshot(userDto, coupleDto)
            applyState(userDto.toDomain(), coupleDto?.toDomain())
        }.onFailure { err ->
            if (err is ApiException && err.httpStatus == 401) {
                tokenStore.clear()
                homeCacheDao.clearCouple()
                _state.value = AppSessionState.SignedOut
            } else if (cached == null) {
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
        val coupleDto = api.getCurrentCouple()
        cacheSnapshot(tokens.user, coupleDto)
        applyState(tokens.user.toDomain(), coupleDto?.toDomain())
    }

    suspend fun createCoupleSpace(): CoupleSpace {
        val createdDto = api.createCoupleSpace()
        val userDto = currentUserDtoOrFetch()
        cacheSnapshot(userDto, createdDto)
        val created = createdDto.toDomain()
        applyState(userDto.toDomain(), created)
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
        val coupleDto = api.joinCouple(inviteCode)
        val userDto = currentUserDtoOrFetch()
        cacheSnapshot(userDto, coupleDto)
        applyState(userDto.toDomain(), coupleDto.toDomain())
    }

    suspend fun refreshCoupleState() {
        val userDto = currentUserDtoOrFetch()
        val coupleDto = api.getCurrentCouple()
        cacheSnapshot(userDto, coupleDto)
        applyState(userDto.toDomain(), coupleDto?.toDomain())
    }

    suspend fun updateCoupleSettings(
        coupleId: String,
        input: UpdateCoupleSettingsInput,
    ): CoupleSpace {
        return try {
            val updatedDto = api.updateCoupleSettings(coupleId, input)
            val userDto = currentUserDtoOrFetch()
            cacheSnapshot(userDto, updatedDto)
            val domain = updatedDto.toDomain()
            applyState(userDto.toDomain(), domain)
            domain
        } catch (err: ApiException) {
            if (err.httpStatus == 409) {
                runCatching { refreshCoupleState() }
            }
            throw err
        }
    }

    suspend fun updateDisplayName(displayName: String): UserProfile {
        val updatedDto = api.updateDisplayName(displayName)
        val coupleDto = api.getCurrentCouple()
        cacheSnapshot(updatedDto, coupleDto)
        val updated = updatedDto.toDomain()
        applyState(updated, coupleDto?.toDomain())
        return updated
    }

    suspend fun updatePrivacySettings(
        readReceiptsEnabled: Boolean? = null,
        typingIndicatorsEnabled: Boolean? = null,
    ): PrivacySettings {
        val res = api.updatePrivacy(readReceiptsEnabled, typingIndicatorsEnabled).toDomain()
        val currentUser = currentUserDtoOrFetch().copy(
            readReceiptsEnabled = res.readReceiptsEnabled,
            typingIndicatorsEnabled = res.typingIndicatorsEnabled,
        )
        val currentCouple = (_state.value as? AppSessionState.Linked)?.couple
        if (currentCouple != null) {
            refreshCoupleState()
        } else {
            applyState(currentUser.toDomain(), null)
        }
        return res
    }

    suspend fun unlinkCouple(coupleId: String) {
        api.unlinkCouple(coupleId)
        homeCacheDao.clearMoodsForCouple(coupleId)
        val userDto = currentUserDtoOrFetch()
        cacheSnapshot(userDto, null)
        _state.value = AppSessionState.NeedsCoupleLinking(user = userDto.toDomain(), pendingSpace = null)
    }

    suspend fun signOut() {
        val refreshToken = tokenStore.read()?.refreshToken
        runCatching { api.logout(refreshToken) }
        tokenStore.clear()
        homeCacheDao.clearCouple()
        _state.value = AppSessionState.SignedOut
    }

    suspend fun deleteAccount() {
        api.deleteAccount()
        tokenStore.clear()
        homeCacheDao.clearCouple()
        _state.value = AppSessionState.SignedOut
    }

    private suspend fun currentUserDtoOrFetch(): UserProfileDto {
        return when (val current = _state.value) {
            is AppSessionState.NeedsCoupleLinking -> current.user.toDto()
            is AppSessionState.Linked -> current.user.toDto()
            else -> api.getMe()
        }
    }

    private suspend fun cacheSnapshot(user: UserProfileDto, couple: CoupleSpaceDto?) {
        val key = couple?.id ?: "user_${user.id}"
        homeCacheDao.clearCouple()
        homeCacheDao.saveCouple(
            CachedCoupleEntity(
                coupleId = key,
                payloadJson = json.encodeToString(CachedSessionSnapshotDto(user = user, couple = couple)),
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    private fun UserProfile.toDto() = UserProfileDto(
        id = id,
        email = email,
        displayName = displayName,
        avatarObjectKey = avatarObjectKey,
    )

    private fun applyState(user: UserProfile, couple: CoupleSpace?) {
        _state.value = if (couple != null && couple.status == CoupleStatus.ACTIVE && couple.members.size >= 2) {
            AppSessionState.Linked(user = user, couple = couple)
        } else {
            AppSessionState.NeedsCoupleLinking(user = user, pendingSpace = couple)
        }
    }
}

@Singleton
class MoodRepository @Inject constructor(
    private val api: MyWorldApiClient,
    private val homeCacheDao: HomeCacheDao,
) {
    fun observeActiveMoods(coupleId: String): Flow<List<MoodStatus>> {
        return homeCacheDao.observeMoods(coupleId).map { entities ->
            val now = Instant.now()
            entities.mapNotNull { entity ->
                val expires = entity.expiresAtIso?.let { runCatching { Instant.parse(it) }.getOrNull() }
                if (expires != null && !expires.isAfter(now)) {
                    null
                } else {
                    MoodStatus(
                        userId = entity.userId,
                        mood = MoodPreset.fromCode(entity.moodCode),
                        optionalText = entity.optionalText,
                        expiresAtIso = entity.expiresAtIso,
                        updatedAtIso = entity.updatedAtIso,
                    )
                }
            }
        }
    }

    suspend fun refreshMoods(coupleId: String) {
        val remote = api.getActiveMoods(coupleId)
        homeCacheDao.clearMoodsForCouple(coupleId)
        homeCacheDao.upsertMoods(
            remote.map { dto ->
                CachedMoodEntity(
                    coupleId = coupleId,
                    userId = dto.userId,
                    moodCode = dto.moodCode,
                    optionalText = dto.optionalText,
                    expiresAtIso = dto.expiresAt,
                    updatedAtIso = dto.updatedAt,
                )
            },
        )
    }

    suspend fun setMood(
        coupleId: String,
        mood: MoodPreset,
        optionalText: String?,
        expiry: MoodExpiryOption,
    ): MoodStatus {
        val dto = api.upsertMood(coupleId, mood, optionalText, expiry)
        homeCacheDao.upsertMoods(
            listOf(
                CachedMoodEntity(
                    coupleId = coupleId,
                    userId = dto.userId,
                    moodCode = dto.moodCode,
                    optionalText = dto.optionalText,
                    expiresAtIso = dto.expiresAt,
                    updatedAtIso = dto.updatedAt,
                ),
            ),
        )
        return dto.toDomain()
    }

    suspend fun clearMood(coupleId: String, userId: String) {
        api.clearMood(coupleId)
        homeCacheDao.deleteMood(coupleId, userId)
    }
}

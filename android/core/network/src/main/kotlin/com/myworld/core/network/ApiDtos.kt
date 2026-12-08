package com.myworld.core.network

import com.myworld.core.model.ActivityDeck
import com.myworld.core.model.ActivityPrompt
import com.myworld.core.model.CallSession
import com.myworld.core.model.CallType
import com.myworld.core.model.CalendarEvent
import com.myworld.core.model.ChecklistItem
import com.myworld.core.model.CoupleMember
import com.myworld.core.model.CoupleSpace
import com.myworld.core.model.CoupleStatus
import com.myworld.core.model.CreatedInvite
import com.myworld.core.model.ExpressionsCatalog
import com.myworld.core.model.GameBoardSnapshot
import com.myworld.core.model.GameMoveRecord
import com.myworld.core.model.GameSession
import com.myworld.core.model.GameType
import com.myworld.core.model.GifItem
import com.myworld.core.model.IceServerConfig
import com.myworld.core.model.LoveClockDateMode
import com.myworld.core.model.MoodPreset
import com.myworld.core.model.MoodStatus
import com.myworld.core.model.NotificationPreference
import com.myworld.core.model.PendingInviteSummary
import com.myworld.core.model.PrivacySettings
import com.myworld.core.model.RecurrenceRule
import com.myworld.core.model.StickerItem
import com.myworld.core.model.UpdateCoupleSettingsInput
import com.myworld.core.model.UserProfile
import com.myworld.core.model.VirtualDate
import com.myworld.core.model.VirtualDateActivityType
import com.myworld.core.model.VirtualDateStatus
import kotlinx.serialization.Serializable

data class BackendEndpointConfig(
    val apiBaseUrl: String,
    val googleWebClientId: String,
)

@Serializable
data class ApiErrorDto(
    val code: String = "UNKNOWN",
    val message: String = "Request failed",
)

@Serializable
data class GoogleSignInRequestDto(
    val idToken: String,
    val deviceId: String,
)

@Serializable
data class RefreshTokenRequestDto(
    val refreshToken: String,
)

@Serializable
data class LogoutRequestDto(
    val refreshToken: String? = null,
)

@Serializable
data class UpdateProfileRequestDto(
    val displayName: String,
)

@Serializable
data class UserProfileDto(
    val id: String,
    val email: String,
    val displayName: String,
    val avatarObjectKey: String? = null,
    val readReceiptsEnabled: Boolean = true,
    val typingIndicatorsEnabled: Boolean = true,
) {
    fun toDomain() = UserProfile(
        id = id,
        email = email,
        displayName = displayName,
        avatarObjectKey = avatarObjectKey,
        readReceiptsEnabled = readReceiptsEnabled,
        typingIndicatorsEnabled = typingIndicatorsEnabled,
    )
}

@Serializable
data class AuthTokensResponseDto(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long,
    val user: UserProfileDto,
)

@Serializable
data class CoupleMemberDto(
    val userId: String,
    val displayName: String,
    val avatarObjectKey: String? = null,
    val role: String,
    val sharedNickname: String? = null,
    val joinedAt: String,
) {
    fun toDomain() = CoupleMember(
        userId = userId,
        displayName = displayName,
        avatarObjectKey = avatarObjectKey,
        role = role,
        sharedNickname = sharedNickname,
        joinedAtIso = joinedAt,
    )
}

@Serializable
data class PendingInviteSummaryDto(
    val inviteId: String,
    val expiresAt: String,
    val createdAt: String,
) {
    fun toDomain() = PendingInviteSummary(
        inviteId = inviteId,
        expiresAtIso = expiresAt,
        createdAtIso = createdAt,
    )
}

@Serializable
data class CoupleSpaceDto(
    val id: String,
    val status: String,
    val relationshipStartAt: String? = null,
    val relationshipDateMode: String = "DATE_ONLY",
    val relationshipTimezone: String = "UTC",
    val sharedThemeId: String = "pastel_rose",
    val loveClockThemeId: String = "pastel_dream",
    val version: Long = 0,
    val members: List<CoupleMemberDto> = emptyList(),
    val activeInvite: PendingInviteSummaryDto? = null,
) {
    fun toDomain() = CoupleSpace(
        id = id,
        status = runCatching { CoupleStatus.valueOf(status) }.getOrDefault(CoupleStatus.PENDING_PARTNER),
        relationshipStartAtIso = relationshipStartAt,
        relationshipDateMode = runCatching { LoveClockDateMode.valueOf(relationshipDateMode) }
            .getOrDefault(LoveClockDateMode.DATE_ONLY),
        relationshipTimezone = relationshipTimezone,
        sharedThemeId = sharedThemeId,
        loveClockThemeId = loveClockThemeId,
        version = version,
        members = members.map { it.toDomain() },
        activeInvite = activeInvite?.toDomain(),
    )
}

@Serializable
data class CreatedInviteResponseDto(
    val inviteId: String,
    val coupleId: String,
    val inviteCode: String,
    val expiresAt: String,
) {
    fun toDomain() = CreatedInvite(
        inviteId = inviteId,
        coupleId = coupleId,
        inviteCode = inviteCode,
        expiresAtIso = expiresAt,
    )
}

@Serializable
data class JoinCoupleRequestDto(
    val inviteCode: String,
)

@Serializable
data class UnlinkCoupleRequestDto(
    val confirm: Boolean,
)

@Serializable
data class UpdateCoupleSettingsRequestDto(
    val expectedVersion: Long,
    val relationshipStartAt: String? = null,
    val clearRelationshipStart: Boolean = false,
    val relationshipDateMode: String? = null,
    val relationshipTimezone: String? = null,
    val loveClockThemeId: String? = null,
    val sharedThemeId: String? = null,
    val memberNicknames: Map<String, String?>? = null,
) {
    companion object {
        fun fromInput(input: UpdateCoupleSettingsInput) = UpdateCoupleSettingsRequestDto(
            expectedVersion = input.expectedVersion,
            relationshipStartAt = input.relationshipStartAtIso,
            clearRelationshipStart = input.clearRelationshipStart,
            relationshipDateMode = input.relationshipDateMode?.name,
            relationshipTimezone = input.relationshipTimezone,
            loveClockThemeId = input.loveClockThemeId?.wireId,
            sharedThemeId = input.sharedThemeId?.wireId,
            memberNicknames = input.memberNicknames,
        )
    }
}

@Serializable
data class MoodStatusDto(
    val userId: String,
    val moodCode: String,
    val optionalText: String? = null,
    val expiresAt: String? = null,
    val updatedAt: String,
) {
    fun toDomain() = MoodStatus(
        userId = userId,
        mood = MoodPreset.fromCode(moodCode),
        optionalText = optionalText,
        expiresAtIso = expiresAt,
        updatedAtIso = updatedAt,
    )
}

@Serializable
data class UpdateMoodRequestDto(
    val moodCode: String,
    val optionalText: String? = null,
    val expiryOption: String,
    val timezone: String,
)

@Serializable
data class SendMessageRequestDto(
    val clientMessageId: String,
    val messageType: String = "TEXT",
    val body: String? = null,
    val replyToMessageId: String? = null,
    val mediaObjectId: String? = null,
    val stickerId: String? = null,
)

@Serializable
data class ChatMessageDto(
    val id: String,
    val coupleId: String,
    val senderId: String,
    val clientMessageId: String,
    val serverSequence: Long,
    val messageType: String,
    val body: String? = null,
    val replyToMessageId: String? = null,
    val mediaObjectId: String? = null,
    val mimeType: String? = null,
    val fileName: String? = null,
    val sizeBytes: Long? = null,
    val durationMs: Long? = null,
    val stickerId: String? = null,
    val createdAt: String,
    val deliveredAt: String? = null,
    val readAt: String? = null,
    val deletedForEveryoneAt: String? = null,
)

@Serializable
data class MessageSyncPageDto(
    val messages: List<ChatMessageDto> = emptyList(),
    val latestCoupleSequence: Long = 0,
    val hasMore: Boolean = false,
)

@Serializable
data class AckMessagesRequestDto(
    val messageIds: List<String>,
)

@Serializable
data class RegisterFcmTokenRequestDto(
    val fcmToken: String,
)

@Serializable
data class NotificationPreferenceDto(
    val category: String,
    val enabled: Boolean,
    val previewMode: String,
    val quietHoursStart: String? = null,
    val quietHoursEnd: String? = null,
) {
    fun toDomain() = NotificationPreference(
        category = category,
        enabled = enabled,
        previewMode = previewMode,
        quietHoursStart = quietHoursStart,
        quietHoursEnd = quietHoursEnd,
    )
}

@Serializable
data class UpdateNotificationPreferenceRequestDto(
    val category: String,
    val enabled: Boolean,
    val previewMode: String = "GENERIC",
    val quietHoursStart: String? = null,
    val quietHoursEnd: String? = null,
)

@Serializable
data class UpdatePrivacyRequestDto(
    val readReceiptsEnabled: Boolean? = null,
    val typingIndicatorsEnabled: Boolean? = null,
)

@Serializable
data class PrivacySettingsDto(
    val readReceiptsEnabled: Boolean,
    val typingIndicatorsEnabled: Boolean,
) {
    fun toDomain() = PrivacySettings(
        readReceiptsEnabled = readReceiptsEnabled,
        typingIndicatorsEnabled = typingIndicatorsEnabled,
    )
}

@Serializable
data class UploadIntentRequestDto(
    val mimeType: String,
    val sizeBytes: Long,
    val fileName: String? = null,
    val durationMs: Long? = null,
)

@Serializable
data class UploadPartUrlDto(
    val partNumber: Int,
    val url: String,
)

@Serializable
data class UploadIntentResponseDto(
    val mediaId: String,
    val multipart: Boolean,
    val partSizeBytes: Long,
    val singlePutUrl: String? = null,
    val parts: List<UploadPartUrlDto> = emptyList(),
    val expiresInSeconds: Long,
)

@Serializable
data class UploadedPartReceiptDto(
    val partNumber: Int,
    val eTag: String,
)

@Serializable
data class CompleteUploadRequestDto(
    val parts: List<UploadedPartReceiptDto> = emptyList(),
    val checksumSha256: String? = null,
)

@Serializable
data class CompleteUploadResponseDto(
    val mediaId: String,
    val uploadStatus: String,
    val mimeType: String,
    val sizeBytes: Long,
)

@Serializable
data class MediaDownloadResponseDto(
    val mediaId: String,
    val mimeType: String,
    val sizeBytes: Long,
    val fileName: String? = null,
    val durationMs: Long? = null,
    val url: String,
    val expiresInSeconds: Long,
)

@Serializable
data class StickerItemDto(
    val id: String,
    val packId: String,
    val category: String,
    val label: String,
    val emojiFallback: String,
    val tags: List<String> = emptyList(),
) {
    fun toDomain() = StickerItem(id, packId, category, label, emojiFallback, tags)
}

@Serializable
data class GifItemDto(
    val id: String,
    val title: String,
    val previewUrl: String,
    val fullUrl: String,
    val source: String,
) {
    fun toDomain() = GifItem(id, title, previewUrl, fullUrl, source)
}

@Serializable
data class ExpressionsSearchResponseDto(
    val stickers: List<StickerItemDto> = emptyList(),
    val gifs: List<GifItemDto> = emptyList(),
    val gifProviderConfigured: Boolean = false,
) {
    fun toDomain() = ExpressionsCatalog(
        stickers = stickers.map { it.toDomain() },
        gifs = gifs.map { it.toDomain() },
        gifProviderConfigured = gifProviderConfigured,
    )
}

@Serializable
data class IceServerDto(
    val urls: List<String> = emptyList(),
    val username: String? = null,
    val credential: String? = null,
) {
    fun toDomain() = IceServerConfig(urls = urls, username = username, credential = credential)
}

@Serializable
data class CallSessionDto(
    val id: String,
    val coupleId: String,
    val callerId: String,
    val calleeId: String,
    val callType: String,
    val status: String,
    val startedAt: String? = null,
    val answeredAt: String? = null,
    val endedAt: String? = null,
    val endReason: String? = null,
) {
    fun toDomain() = CallSession(
        id = id,
        coupleId = coupleId,
        callerId = callerId,
        calleeId = calleeId,
        callType = runCatching { CallType.valueOf(callType) }.getOrDefault(CallType.AUDIO),
        status = status,
    )
}

@Serializable
data class CallSessionJoinResponseDto(
    val session: CallSessionDto,
    val iceServers: List<IceServerDto> = emptyList(),
)

@Serializable
data class StartCallRequestDto(
    val callType: String,
)

@Serializable
data class EndCallRequestDto(
    val reason: String? = null,
)

@Serializable
data class RelayCallSignalRequestDto(
    val signalType: String,
    val payload: String? = null,
)

@Serializable
data class CalendarEventDto(
    val id: String,
    val coupleId: String,
    val creatorId: String,
    val updatedBy: String? = null,
    val title: String,
    val description: String? = null,
    val allDay: Boolean = false,
    val localDate: String? = null,
    val startAt: String? = null,
    val endAt: String? = null,
    val recurrenceRule: String = "NONE",
    val reminderMinutesBefore: Int? = null,
    val nextOccurrenceDate: String? = null,
    val nextOccurrenceAt: String? = null,
    val version: Long = 1L,
    val createdAt: String,
    val updatedAt: String,
) {
    fun toDomain() = CalendarEvent(
        id = id,
        coupleId = coupleId,
        creatorId = creatorId,
        updatedBy = updatedBy,
        title = title,
        description = description,
        allDay = allDay,
        localDate = localDate,
        startAtIso = startAt,
        endAtIso = endAt,
        recurrenceRule = runCatching { RecurrenceRule.valueOf(recurrenceRule) }.getOrDefault(RecurrenceRule.NONE),
        reminderMinutesBefore = reminderMinutesBefore,
        nextOccurrenceDate = nextOccurrenceDate,
        nextOccurrenceAtIso = nextOccurrenceAt,
        version = version,
        createdAtIso = createdAt,
        updatedAtIso = updatedAt,
    )
}

@Serializable
data class CreateCalendarEventRequestDto(
    val title: String,
    val description: String? = null,
    val allDay: Boolean = false,
    val localDate: String? = null,
    val startAt: String? = null,
    val endAt: String? = null,
    val recurrenceRule: String = "NONE",
    val reminderMinutesBefore: Int? = null,
    val timezone: String? = null,
)

@Serializable
data class UpdateCalendarEventRequestDto(
    val expectedVersion: Long,
    val title: String? = null,
    val description: String? = null,
    val allDay: Boolean? = null,
    val localDate: String? = null,
    val startAt: String? = null,
    val endAt: String? = null,
    val recurrenceRule: String? = null,
    val reminderMinutesBefore: Int? = null,
    val clearReminder: Boolean = false,
    val timezone: String? = null,
)

@Serializable
data class ChecklistItemDto(
    val id: String,
    val label: String,
    val checked: Boolean = false,
) {
    fun toDomain() = ChecklistItem(id = id, label = label, checked = checked)
}

@Serializable
data class VirtualDateDto(
    val id: String,
    val coupleId: String,
    val creatorId: String,
    val updatedBy: String? = null,
    val title: String,
    val scheduledAt: String,
    val activityType: String,
    val description: String? = null,
    val status: String = "PLANNED",
    val checklistItems: List<ChecklistItemDto> = emptyList(),
    val completedAt: String? = null,
    val version: Long = 1L,
    val createdAt: String,
    val updatedAt: String,
) {
    fun toDomain() = VirtualDate(
        id = id,
        coupleId = coupleId,
        creatorId = creatorId,
        updatedBy = updatedBy,
        title = title,
        scheduledAtIso = scheduledAt,
        activityType = runCatching { VirtualDateActivityType.valueOf(activityType) }
            .getOrDefault(VirtualDateActivityType.CONVERSATION_PROMPTS),
        description = description,
        status = runCatching { VirtualDateStatus.valueOf(status) }.getOrDefault(VirtualDateStatus.PLANNED),
        checklistItems = checklistItems.map { it.toDomain() },
        completedAtIso = completedAt,
        version = version,
        createdAtIso = createdAt,
        updatedAtIso = updatedAt,
    )
}

@Serializable
data class CreateVirtualDateRequestDto(
    val title: String,
    val scheduledAt: String,
    val activityType: String,
    val description: String? = null,
    val checklistItems: List<ChecklistItemDto>? = null,
)

@Serializable
data class UpdateVirtualDateRequestDto(
    val expectedVersion: Long,
    val title: String? = null,
    val scheduledAt: String? = null,
    val activityType: String? = null,
    val description: String? = null,
    val checklistItems: List<ChecklistItemDto>? = null,
)

@Serializable
data class ActivityPromptDto(
    val id: String,
    val prompt: String,
    val followUp: String? = null,
    val options: List<String> = emptyList(),
) {
    fun toDomain() = ActivityPrompt(id = id, prompt = prompt, followUp = followUp, options = options)
}

@Serializable
data class ActivityDeckDto(
    val activityType: String,
    val title: String,
    val subtitle: String,
    val items: List<ActivityPromptDto> = emptyList(),
) {
    fun toDomain() = ActivityDeck(
        activityType = runCatching { VirtualDateActivityType.valueOf(activityType) }
            .getOrDefault(VirtualDateActivityType.CONVERSATION_PROMPTS),
        title = title,
        subtitle = subtitle,
        items = items.map { it.toDomain() },
    )
}

@Serializable
data class ChessBoardWireDto(
    val rows: List<String> = emptyList(),
    val whiteTurn: Boolean = true,
    val castlingRights: String = "KQkq",
    val enPassantSquare: String? = null,
    val inCheck: Boolean = false,
    val lastMove: String? = null,
)

@Serializable
data class CheckersBoardWireDto(
    val rows: List<String> = emptyList(),
    val redTurn: Boolean = true,
    val forcedFrom: String? = null,
    val lastMove: String? = null,
)

@Serializable
data class SnakesLaddersWireDto(
    val playerOnePos: Int = 0,
    val playerTwoPos: Int = 0,
    val turnSeat: Int = 1,
    val lastRoll: Int? = null,
    val lastEvent: String? = null,
)

@Serializable
data class LudoWireDto(
    val p1Tokens: List<Int> = listOf(-1, -1, -1, -1),
    val p2Tokens: List<Int> = listOf(-1, -1, -1, -1),
    val turnSeat: Int = 1,
    val phase: String = "ROLL",
    val currentRoll: Int? = null,
    val lastEvent: String? = null,
)

@Serializable
data class GameMoveDto(
    val id: String,
    val sequence: Long,
    val playerId: String,
    val moveIdempotencyKey: String,
    val summary: String,
    val createdAt: String,
) {
    fun toDomain() = GameMoveRecord(id, sequence, playerId, moveIdempotencyKey, summary, createdAt)
}

@Serializable
data class GameSessionDto(
    val id: String,
    val coupleId: String,
    val gameType: String,
    val status: String,
    val stateVersion: Long,
    val currentTurnUserId: String? = null,
    val playerOneId: String? = null,
    val playerTwoId: String? = null,
    val boardStateJson: String,
    val winnerUserId: String? = null,
    val moveCount: Int = 0,
    val endedReason: String? = null,
    val finishedAt: String? = null,
    val createdAt: String,
    val updatedAt: String,
    val recentMoves: List<GameMoveDto> = emptyList(),
) {
    fun toDomain(json: kotlinx.serialization.json.Json): GameSession {
        val type = runCatching { GameType.valueOf(gameType) }.getOrDefault(GameType.CHESS)
        val board: GameBoardSnapshot? = runCatching {
            when (type) {
                GameType.CHESS -> {
                    val b = json.decodeFromString<ChessBoardWireDto>(boardStateJson)
                    GameBoardSnapshot.Chess(b.rows, b.whiteTurn, b.castlingRights, b.enPassantSquare, b.inCheck, b.lastMove)
                }
                GameType.CHECKERS -> {
                    val b = json.decodeFromString<CheckersBoardWireDto>(boardStateJson)
                    GameBoardSnapshot.Checkers(b.rows, b.redTurn, b.forcedFrom, b.lastMove)
                }
                GameType.SNAKES_AND_LADDERS -> {
                    val b = json.decodeFromString<SnakesLaddersWireDto>(boardStateJson)
                    GameBoardSnapshot.SnakesLadders(b.playerOnePos, b.playerTwoPos, b.turnSeat, b.lastRoll, b.lastEvent)
                }
                GameType.LUDO -> {
                    val b = json.decodeFromString<LudoWireDto>(boardStateJson)
                    GameBoardSnapshot.Ludo(b.p1Tokens, b.p2Tokens, b.turnSeat, b.phase, b.currentRoll, b.lastEvent)
                }
            }
        }.getOrNull()

        return GameSession(
            id = id,
            coupleId = coupleId,
            gameType = type,
            status = status,
            stateVersion = stateVersion,
            currentTurnUserId = currentTurnUserId,
            playerOneId = playerOneId,
            playerTwoId = playerTwoId,
            boardStateJson = boardStateJson,
            board = board,
            winnerUserId = winnerUserId,
            moveCount = moveCount,
            endedReason = endedReason,
            finishedAtIso = finishedAt,
            createdAtIso = createdAt,
            updatedAtIso = updatedAt,
            recentMoves = recentMoves.map { it.toDomain() },
        )
    }
}

@Serializable
data class CreateGameSessionRequestDto(
    val gameType: String,
)

@Serializable
data class SubmitGameMoveRequestDto(
    val expectedStateVersion: Long,
    val moveIdempotencyKey: String,
    val action: String? = null,
    val from: String? = null,
    val to: String? = null,
    val promotion: String? = null,
    val tokenIndex: Int? = null,
)

class ApiException(
    val httpStatus: Int,
    val errorCode: String,
    override val message: String,
) : RuntimeException(message)

package com.myworld.core.model

data class UserProfile(
    val id: String,
    val email: String,
    val displayName: String,
    val avatarObjectKey: String? = null,
    val readReceiptsEnabled: Boolean = true,
    val typingIndicatorsEnabled: Boolean = true,
)

enum class CoupleStatus {
    PENDING_PARTNER,
    ACTIVE,
    UNLINKED,
}

data class CoupleMember(
    val userId: String,
    val displayName: String,
    val avatarObjectKey: String?,
    val role: String,
    val sharedNickname: String?,
    val joinedAtIso: String,
)

data class PendingInviteSummary(
    val inviteId: String,
    val expiresAtIso: String,
    val createdAtIso: String,
)

data class CoupleSpace(
    val id: String,
    val status: CoupleStatus,
    val relationshipStartAtIso: String?,
    val relationshipDateMode: LoveClockDateMode,
    val relationshipTimezone: String,
    val sharedThemeId: String,
    val loveClockThemeId: String,
    val version: Long,
    val members: List<CoupleMember>,
    val activeInvite: PendingInviteSummary?,
)

data class CreatedInvite(
    val inviteId: String,
    val coupleId: String,
    val inviteCode: String,
    val expiresAtIso: String,
)

sealed interface AppSessionState {
    data object Loading : AppSessionState
    data object SignedOut : AppSessionState
    data class NeedsCoupleLinking(
        val user: UserProfile,
        val pendingSpace: CoupleSpace? = null,
    ) : AppSessionState
    data class Linked(
        val user: UserProfile,
        val couple: CoupleSpace,
    ) : AppSessionState
}

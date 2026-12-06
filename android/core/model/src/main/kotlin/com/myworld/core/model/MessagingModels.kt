package com.myworld.core.model

enum class MessageSyncState(val rank: Int) {
    PENDING(0),
    SENDING(1),
    SENT(2),
    DELIVERED(3),
    READ(4),
    FAILED(0),
    DELETED_FOR_EVERYONE(5),
    ;

    fun canUpgradeTo(next: MessageSyncState): Boolean = next.rank >= this.rank
}

enum class MessageType {
    TEXT,
    IMAGE,
    VIDEO,
    VOICE,
    FILE,
    STICKER,
    GIF,
    SYSTEM,
}

enum class LoveClockDateMode {
    DATE_ONLY,
    EXACT_INSTANT,
}

enum class LoveClockThemeId(val displayName: String) {
    PASTEL_DREAM("Pastel Dream"),
    MIDNIGHT_VELVET("Midnight Velvet"),
    MINIMAL_IVORY("Minimal Ivory"),
    FLORAL_BLOOM("Floral Bloom"),
    STARLIGHT("Starlight"),
    PLAYFUL_CORAL("Playful Coral"),
}

data class ChatMessage(
    val clientMessageId: String,
    val serverMessageId: String?,
    val coupleId: String,
    val senderId: String,
    val serverSequence: Long?,
    val type: MessageType,
    val body: String?,
    val syncState: MessageSyncState,
    val createdAtEpochMs: Long,
    val deliveredAtEpochMs: Long? = null,
    val readAtEpochMs: Long? = null,
)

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

enum class LoveClockThemeId(val wireId: String, val displayName: String) {
    PASTEL_DREAM("pastel_dream", "Pastel Dream"),
    MIDNIGHT_VELVET("midnight_velvet", "Midnight Velvet"),
    MINIMAL_IVORY("minimal_ivory", "Minimal Ivory"),
    FLORAL_BLOOM("floral_bloom", "Floral Bloom"),
    STARLIGHT("starlight", "Starlight"),
    PLAYFUL_CORAL("playful_coral", "Playful Coral"),
    ;

    companion object {
        fun fromWireId(id: String?): LoveClockThemeId =
            entries.firstOrNull { it.wireId == id } ?: PASTEL_DREAM
    }
}

enum class SharedChatThemeId(val wireId: String, val displayName: String) {
    PASTEL_ROSE("pastel_rose", "Pastel Rose"),
    MIDNIGHT_INK("midnight_ink", "Midnight Ink"),
    SAGE_GARDEN("sage_garden", "Sage Garden"),
    WARM_AMBER("warm_amber", "Warm Amber"),
    LAVENDER_MIST("lavender_mist", "Lavender Mist"),
    ;

    companion object {
        fun fromWireId(id: String?): SharedChatThemeId =
            entries.firstOrNull { it.wireId == id } ?: PASTEL_ROSE
    }
}

data class ChatMessage(
    val clientMessageId: String,
    val serverMessageId: String?,
    val coupleId: String,
    val senderId: String,
    val serverSequence: Long?,
    val type: MessageType,
    val body: String?,
    val replyToMessageId: String? = null,
    val replyPreviewBody: String? = null,
    val localMediaUri: String? = null,
    val mediaObjectId: String? = null,
    val mimeType: String? = null,
    val fileName: String? = null,
    val sizeBytes: Long? = null,
    val durationMs: Long? = null,
    val uploadProgress: Int? = null,
    val stickerId: String? = null,
    val syncState: MessageSyncState,
    val createdAtEpochMs: Long,
    val deliveredAtEpochMs: Long? = null,
    val readAtEpochMs: Long? = null,
    val deletedForEveryoneAtEpochMs: Long? = null,
)

data class StickerItem(
    val id: String,
    val packId: String,
    val category: String,
    val label: String,
    val emojiFallback: String,
    val tags: List<String> = emptyList(),
)

data class GifItem(
    val id: String,
    val title: String,
    val previewUrl: String,
    val fullUrl: String,
    val source: String,
)

data class ExpressionsCatalog(
    val stickers: List<StickerItem>,
    val gifs: List<GifItem>,
    val gifProviderConfigured: Boolean,
)

enum class DeleteMessageScope {
    SELF,
    EVERYONE,
}

data class PrivacySettings(
    val readReceiptsEnabled: Boolean,
    val typingIndicatorsEnabled: Boolean,
)

data class NotificationPreference(
    val category: String,
    val enabled: Boolean,
    val previewMode: String,
    val quietHoursStart: String? = null,
    val quietHoursEnd: String? = null,
)

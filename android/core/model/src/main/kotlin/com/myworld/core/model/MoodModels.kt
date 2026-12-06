package com.myworld.core.model

enum class MoodPreset(val label: String, val emoji: String) {
    HAPPY("Happy", "😊"),
    MISSING_YOU("Missing you", "🥺"),
    TIRED("Tired", "😴"),
    STRESSED("Stressed", "😵‍💫"),
    EXCITED("Excited", "🤩"),
    CALM("Calm", "🌿"),
    SAD("Sad", "😢"),
    PLAYFUL("Playful", "😜"),
    BUSY("Busy", "💻"),
    ;

    companion object {
        fun fromCode(code: String?): MoodPreset =
            entries.firstOrNull { it.name == code } ?: HAPPY
    }
}

enum class MoodExpiryOption(val label: String) {
    HOURS_4("4 hours"),
    HOURS_8("8 hours"),
    END_OF_DAY("Until end of day"),
    NEVER("Until cleared"),
}

data class MoodStatus(
    val userId: String,
    val mood: MoodPreset,
    val optionalText: String?,
    val expiresAtIso: String?,
    val updatedAtIso: String,
)

data class UpdateCoupleSettingsInput(
    val expectedVersion: Long,
    val relationshipStartAtIso: String? = null,
    val clearRelationshipStart: Boolean = false,
    val relationshipDateMode: LoveClockDateMode? = null,
    val relationshipTimezone: String? = null,
    val loveClockThemeId: LoveClockThemeId? = null,
    val sharedThemeId: SharedChatThemeId? = null,
    val memberNicknames: Map<String, String?>? = null,
)

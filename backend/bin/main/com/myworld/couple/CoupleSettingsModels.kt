package com.myworld.couple

import java.time.Instant
import java.util.UUID

object CoupleThemes {
    val LOVE_CLOCK_THEMES = setOf(
        "pastel_dream",
        "midnight_velvet",
        "minimal_ivory",
        "floral_bloom",
        "starlight",
        "playful_coral",
    )

    val CHAT_THEMES = setOf(
        "pastel_rose",
        "midnight_ink",
        "sage_garden",
        "warm_amber",
        "lavender_mist",
    )

    val DATE_MODES = setOf("DATE_ONLY", "EXACT_INSTANT")
}

data class UpdateCoupleSettingsRequest(
    val expectedVersion: Long,
    val relationshipStartAt: Instant? = null,
    val clearRelationshipStart: Boolean = false,
    val relationshipDateMode: String? = null,
    val relationshipTimezone: String? = null,
    val loveClockThemeId: String? = null,
    val sharedThemeId: String? = null,
    val memberNicknames: Map<UUID, String?>? = null,
)

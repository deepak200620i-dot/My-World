package com.myworld.mood

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant
import java.util.UUID

enum class MoodPreset {
    HAPPY,
    MISSING_YOU,
    TIRED,
    STRESSED,
    EXCITED,
    CALM,
    SAD,
    PLAYFUL,
    BUSY,
}

enum class MoodExpiryOption {
    HOURS_4,
    HOURS_8,
    END_OF_DAY,
    NEVER,
}

@Entity
@Table(name = "mood_statuses")
class MoodStatusEntity(
    @Id
    val id: UUID,
    @Column(name = "user_id", nullable = false)
    val userId: UUID,
    @Column(name = "couple_id", nullable = false)
    val coupleId: UUID,
    @Column(name = "mood_code", nullable = false, length = 32)
    var moodCode: String,
    @Column(name = "optional_text", length = 160)
    var optionalText: String? = null,
    @Column(name = "expires_at")
    var expiresAt: Instant? = null,
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now(),
)

interface MoodStatusRepository : JpaRepository<MoodStatusEntity, UUID> {
    fun findByCoupleIdAndUserId(coupleId: UUID, userId: UUID): MoodStatusEntity?
    fun findAllByCoupleId(coupleId: UUID): List<MoodStatusEntity>
}

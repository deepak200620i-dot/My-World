package com.myworld.mood

import com.myworld.couple.CoupleAuthorizationService
import com.myworld.realtime.RealtimeEventPublisher
import com.myworld.shared.BadRequestException
import org.springframework.lang.Nullable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

data class MoodStatusDto(
    val userId: UUID,
    val moodCode: String,
    val optionalText: String?,
    val expiresAt: Instant?,
    val updatedAt: Instant,
)

@Service
class MoodService(
    private val moodStatusRepository: MoodStatusRepository,
    private val coupleAuthorizationService: CoupleAuthorizationService,
    private val clock: Clock,
    @Nullable private val realtimeEventPublisher: RealtimeEventPublisher? = null,
) {

    @Transactional(readOnly = true)
    fun getActiveMoods(userId: UUID, coupleId: UUID): List<MoodStatusDto> {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val now = clock.instant()
        return moodStatusRepository.findAllByCoupleId(coupleId)
            .filter { it.expiresAt == null || it.expiresAt!!.isAfter(now) }
            .map { it.toDto() }
    }

    @Transactional
    fun upsertMood(
        userId: UUID,
        coupleId: UUID,
        moodCodeRaw: String,
        optionalText: String?,
        expiryOptionRaw: String,
        timezoneId: String,
    ): MoodStatusDto {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)

        val preset = try {
            MoodPreset.valueOf(moodCodeRaw.uppercase().trim())
        } catch (_: Exception) {
            throw BadRequestException("INVALID_MOOD", "Unsupported mood preset")
        }

        val expiry = try {
            MoodExpiryOption.valueOf(expiryOptionRaw.uppercase().trim())
        } catch (_: Exception) {
            throw BadRequestException("INVALID_EXPIRY", "Unsupported mood expiry option")
        }

        val zone = try {
            ZoneId.of(timezoneId)
        } catch (_: Exception) {
            throw BadRequestException("INVALID_TIMEZONE", "Invalid timezone ID")
        }

        val now = clock.instant()
        val expiresAt = when (expiry) {
            MoodExpiryOption.HOURS_4 -> now.plusSeconds(4 * 3600)
            MoodExpiryOption.HOURS_8 -> now.plusSeconds(8 * 3600)
            MoodExpiryOption.END_OF_DAY -> LocalDate.ofInstant(now, zone)
                .plusDays(1)
                .atStartOfDay(zone)
                .toInstant()
            MoodExpiryOption.NEVER -> null
        }

        val cleanedText = optionalText?.trim()?.takeIf { it.isNotEmpty() }?.take(160)
        val existing = moodStatusRepository.findByCoupleIdAndUserId(coupleId, userId)
        val entity = if (existing != null) {
            existing.moodCode = preset.name
            existing.optionalText = cleanedText
            existing.expiresAt = expiresAt
            existing.updatedAt = now
            existing
        } else {
            MoodStatusEntity(
                id = UUID.randomUUID(),
                userId = userId,
                coupleId = coupleId,
                moodCode = preset.name,
                optionalText = cleanedText,
                expiresAt = expiresAt,
                updatedAt = now,
            )
        }
        val saved = moodStatusRepository.save(entity).toDto()
        realtimeEventPublisher?.publishToCouple(coupleId, "MOOD_UPDATED", saved)
        return saved
    }

    @Transactional
    fun clearMood(userId: UUID, coupleId: UUID) {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val existing = moodStatusRepository.findByCoupleIdAndUserId(coupleId, userId)
        if (existing != null) {
            moodStatusRepository.delete(existing)
            realtimeEventPublisher?.publishToCouple(coupleId, "MOOD_CLEARED", mapOf("userId" to userId))
        }
    }

    private fun MoodStatusEntity.toDto() = MoodStatusDto(
        userId = userId,
        moodCode = moodCode,
        optionalText = optionalText,
        expiresAt = expiresAt,
        updatedAt = updatedAt,
    )
}

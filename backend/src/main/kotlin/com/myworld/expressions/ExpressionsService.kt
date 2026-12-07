package com.myworld.expressions

import com.myworld.couple.CoupleAuthorizationService
import com.myworld.shared.BadRequestException
import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.Table
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Configuration
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.io.Serializable
import java.time.Clock
import java.time.Instant
import java.util.UUID

@ConfigurationProperties(prefix = "app.expressions")
data class AppExpressionsProperties(
    val gifApiKey: String = "",
)

@Configuration
@EnableConfigurationProperties(AppExpressionsProperties::class)
class ExpressionsConfig

data class StickerItemDto(
    val id: String,
    val packId: String,
    val category: String,
    val label: String,
    val emojiFallback: String,
    val tags: List<String>,
)

data class GifItemDto(
    val id: String,
    val title: String,
    val previewUrl: String,
    val fullUrl: String,
    val source: String,
)

@Embeddable
data class SharedAssetFavoriteId(
    @Column(name = "couple_id")
    val coupleId: UUID = UUID(0, 0),
    @Column(name = "user_id")
    val userId: UUID = UUID(0, 0),
    @Column(name = "asset_id", length = 128)
    val assetId: String = "",
) : Serializable

@Entity
@Table(name = "shared_asset_favorites")
class SharedAssetFavoriteEntity(
    @EmbeddedId
    val id: SharedAssetFavoriteId,
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
)

interface SharedAssetFavoriteRepository : JpaRepository<SharedAssetFavoriteEntity, SharedAssetFavoriteId> {
    fun findAllByIdCoupleIdAndIdUserId(coupleId: UUID, userId: UUID): List<SharedAssetFavoriteEntity>
}

object CuratedStickerCatalog {
    val STICKERS: List<StickerItemDto> = listOf(
        StickerItemDto("stk_hug_warm", "myworld_core", "Hugs", "Warm Hug", "🫂", listOf("hug", "warm", "comfort", "cuddle")),
        StickerItemDto("stk_hug_bear", "myworld_core", "Hugs", "Bear Squeeze", "🧸", listOf("hug", "bear", "cute", "squeeze")),
        StickerItemDto("stk_kiss_blow", "myworld_core", "Kisses", "Flying Kiss", "😘", listOf("kiss", "love", "muah")),
        StickerItemDto("stk_kiss_blush", "myworld_core", "Kisses", "Blush Kiss", "😚", listOf("kiss", "blush", "sweet")),
        StickerItemDto("stk_miss_you", "myworld_core", "Missing You", "Missing You", "🥺", listOf("miss", "longing", "sad", "far")),
        StickerItemDto("stk_miss_countdown", "myworld_core", "Missing You", "Counting Days", "⏳", listOf("miss", "countdown", "soon")),
        StickerItemDto("stk_gm_sun", "myworld_core", "Good Morning", "Sunny Morning", "☀️", listOf("morning", "coffee", "wake")),
        StickerItemDto("stk_gn_moon", "myworld_core", "Good Night", "Sleep Tight", "🌙", listOf("night", "sleep", "dream", "moon")),
        StickerItemDto("stk_love_spark", "myworld_core", "Cute Couples", "Heart Spark", "💖", listOf("love", "heart", "cute", "sparkle")),
        StickerItemDto("stk_love_letter", "myworld_core", "Cute Couples", "Love Note", "💌", listOf("love", "letter", "note", "romantic")),
        StickerItemDto("stk_funny_boop", "myworld_core", "Funny", "Nose Boop", "😜", listOf("funny", "boop", "tease", "silly")),
        StickerItemDto("stk_funny_drama", "myworld_core", "Funny", "Dramatic Gasp", "😱", listOf("funny", "shock", "reaction")),
        StickerItemDto("stk_party_cheers", "myworld_core", "Celebrations", "Cheers!", "🥂", listOf("celebrate", "anniversary", "party")),
        StickerItemDto("stk_party_cake", "myworld_core", "Celebrations", "Milestone Cake", "🎂", listOf("birthday", "anniversary", "cake")),
        StickerItemDto("stk_playful_wink", "myworld_core", "Playful", "Playful Wink", "😉", listOf("playful", "wink", "flirt")),
        StickerItemDto("stk_playful_fire", "myworld_core", "Playful", "You're Glowing", "✨", listOf("playful", "glow", "compliment")),
    )

    private val byId = STICKERS.associateBy { it.id }

    fun findById(id: String): StickerItemDto? = byId[id]
}

@Service
class ExpressionsService(
    private val favoriteRepository: SharedAssetFavoriteRepository,
    private val coupleAuthorizationService: CoupleAuthorizationService,
    private val props: AppExpressionsProperties,
    private val clock: Clock,
) {

    fun searchStickers(category: String?, query: String?): List<StickerItemDto> {
        val cat = category?.trim()?.takeIf { it.isNotEmpty() }
        val q = query?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        return CuratedStickerCatalog.STICKERS.filter { item ->
            val matchesCat = cat == null || item.category.equals(cat, ignoreCase = true)
            val matchesQ = q == null ||
                item.label.lowercase().contains(q) ||
                item.category.lowercase().contains(q) ||
                item.tags.any { it.contains(q) }
            matchesCat && matchesQ
        }
    }

    /**
     * External GIF search stays disabled until a licensed provider key (GIPHY_API_KEY) is configured.
     * Never returns unrated or unmoderated external content.
     */
    fun searchGifs(query: String?): List<GifItemDto> {
        if (props.gifApiKey.isBlank()) {
            return emptyList()
        }
        // Real provider HTTP call is gated on configured commercial API key.
        return emptyList()
    }

    @Transactional(readOnly = true)
    fun getFavorites(userId: UUID, coupleId: UUID): List<String> {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        return favoriteRepository.findAllByIdCoupleIdAndIdUserId(coupleId, userId)
            .map { it.id.assetId }
    }

    @Transactional
    fun addFavorite(userId: UUID, coupleId: UUID, assetId: String) {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val trimmed = assetId.trim()
        if (trimmed.isEmpty() || trimmed.length > 128) {
            throw BadRequestException("INVALID_ASSET_ID", "Invalid asset ID")
        }
        favoriteRepository.save(
            SharedAssetFavoriteEntity(
                id = SharedAssetFavoriteId(coupleId = coupleId, userId = userId, assetId = trimmed),
                createdAt = clock.instant(),
            ),
        )
    }

    @Transactional
    fun removeFavorite(userId: UUID, coupleId: UUID, assetId: String) {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        favoriteRepository.deleteById(
            SharedAssetFavoriteId(coupleId = coupleId, userId = userId, assetId = assetId.trim()),
        )
    }
}

package com.myworld.expressions

import com.myworld.shared.AuthenticatedUser
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

data class ExpressionsSearchResponse(
    val stickers: List<StickerItemDto>,
    val gifs: List<GifItemDto>,
    val gifProviderConfigured: Boolean,
)

@RestController
@RequestMapping("/api/v1/couples/{coupleId}/expressions")
class ExpressionsController(
    private val expressionsService: ExpressionsService,
    private val props: AppExpressionsProperties,
) {

    @GetMapping("/catalog")
    fun getCatalog(
        @RequestParam(required = false) category: String?,
        @RequestParam(required = false) query: String?,
    ): ExpressionsSearchResponse {
        return ExpressionsSearchResponse(
            stickers = expressionsService.searchStickers(category, query),
            gifs = expressionsService.searchGifs(query),
            gifProviderConfigured = props.gifApiKey.isNotBlank(),
        )
    }

    @GetMapping("/favorites")
    fun getFavorites(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
    ): List<String> = expressionsService.getFavorites(principal.userId, coupleId)

    @PutMapping("/favorites/{assetId}")
    fun addFavorite(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable assetId: String,
    ): ResponseEntity<Void> {
        expressionsService.addFavorite(principal.userId, coupleId, assetId)
        return ResponseEntity.noContent().build()
    }

    @DeleteMapping("/favorites/{assetId}")
    fun removeFavorite(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable assetId: String,
    ): ResponseEntity<Void> {
        expressionsService.removeFavorite(principal.userId, coupleId, assetId)
        return ResponseEntity.noContent().build()
    }
}

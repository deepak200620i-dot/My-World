package com.myworld.media

import com.myworld.shared.AuthenticatedUser
import com.myworld.shared.RateLimiter
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Positive
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

data class UploadIntentRequest(
    @field:NotBlank
    val mimeType: String,
    @field:Positive
    val sizeBytes: Long,
    val fileName: String? = null,
    val durationMs: Long? = null,
)

data class CompleteUploadRequest(
    val parts: List<UploadedPartReceipt> = emptyList(),
    val checksumSha256: String? = null,
)

data class CompleteUploadResponse(
    val mediaId: UUID,
    val uploadStatus: String,
    val mimeType: String,
    val sizeBytes: Long,
)

@RestController
@RequestMapping("/api/v1/couples/{coupleId}/media")
class MediaController(
    private val mediaService: MediaService,
    private val rateLimiter: RateLimiter,
) {

    @PostMapping("/upload-intent")
    fun initiateUpload(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @Valid @RequestBody request: UploadIntentRequest,
    ): UploadIntentResponse {
        rateLimiter.checkAllowed(key = "media:intent:${principal.userId}", maxRequests = 30, windowSeconds = 600)
        return mediaService.initiateUpload(
            userId = principal.userId,
            coupleId = coupleId,
            mimeTypeRaw = request.mimeType,
            sizeBytes = request.sizeBytes,
            fileName = request.fileName,
            durationMs = request.durationMs,
        )
    }

    @PostMapping("/{mediaId}/complete")
    fun completeUpload(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable mediaId: UUID,
        @RequestBody(required = false) request: CompleteUploadRequest?,
    ): CompleteUploadResponse {
        val saved = mediaService.completeUpload(
            userId = principal.userId,
            coupleId = coupleId,
            mediaId = mediaId,
            parts = request?.parts ?: emptyList(),
            checksumSha256 = request?.checksumSha256,
        )
        return CompleteUploadResponse(
            mediaId = saved.id,
            uploadStatus = saved.uploadStatus,
            mimeType = saved.mimeType,
            sizeBytes = saved.sizeBytes,
        )
    }

    @GetMapping("/{mediaId}/download-url")
    fun getDownloadUrl(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable mediaId: UUID,
    ): MediaDownloadResponse = mediaService.getDownloadUrl(principal.userId, coupleId, mediaId)
}

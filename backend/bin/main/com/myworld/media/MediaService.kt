package com.myworld.media

import com.myworld.couple.CoupleAuthorizationService
import com.myworld.shared.BadRequestException
import com.myworld.shared.ForbiddenException
import com.myworld.shared.NotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.util.UUID
import kotlin.math.ceil

data class UploadPartUrlDto(
    val partNumber: Int,
    val url: String,
)

data class UploadIntentResponse(
    val mediaId: UUID,
    val multipart: Boolean,
    val partSizeBytes: Long,
    val singlePutUrl: String?,
    val parts: List<UploadPartUrlDto>,
    val expiresInSeconds: Long,
)

data class MediaDownloadResponse(
    val mediaId: UUID,
    val mimeType: String,
    val sizeBytes: Long,
    val fileName: String?,
    val durationMs: Long?,
    val url: String,
    val expiresInSeconds: Long,
)

@Service
class MediaService(
    private val mediaRepository: MediaObjectRepository,
    private val coupleAuthorizationService: CoupleAuthorizationService,
    private val objectStorage: ObjectStoragePort,
    private val props: AppMediaProperties,
    private val clock: Clock,
) {

    @Transactional
    fun initiateUpload(
        userId: UUID,
        coupleId: UUID,
        mimeTypeRaw: String,
        sizeBytes: Long,
        fileName: String?,
        durationMs: Long?,
    ): UploadIntentResponse {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)

        val mimeType = mimeTypeRaw.lowercase().trim()
        if (!MagicByteValidator.isAllowedMimeType(mimeType)) {
            throw BadRequestException("UNSUPPORTED_MEDIA_TYPE", "File type '$mimeType' is not permitted")
        }
        if (sizeBytes <= 0 || sizeBytes > props.maxFileSizeBytes) {
            throw BadRequestException(
                "FILE_TOO_LARGE",
                "File size must be between 1 byte and ${props.maxFileSizeBytes} bytes (200 MB)",
            )
        }

        val mediaId = UUID.randomUUID()
        val objectKey = "couples/$coupleId/$mediaId"
        val cleanName = MagicByteValidator.sanitizeFileName(fileName)
        val useMultipart = sizeBytes > props.multipartPartSizeBytes

        var uploadId: String? = null
        var singlePutUrl: String? = null
        val partUrls = mutableListOf<UploadPartUrlDto>()

        if (useMultipart) {
            uploadId = objectStorage.initiateMultipart(objectKey, mimeType)
            val totalParts = ceil(sizeBytes.toDouble() / props.multipartPartSizeBytes.toDouble()).toInt()
            for (partNum in 1..totalParts) {
                partUrls.add(
                    UploadPartUrlDto(
                        partNumber = partNum,
                        url = objectStorage.presignPart(objectKey, uploadId, partNum, props.presignTtlSeconds),
                    ),
                )
            }
        } else {
            singlePutUrl = objectStorage.presignSinglePut(objectKey, mimeType, props.presignTtlSeconds)
        }

        mediaRepository.save(
            MediaObjectEntity(
                id = mediaId,
                coupleId = coupleId,
                ownerId = userId,
                objectKey = objectKey,
                mimeType = mimeType,
                sizeBytes = sizeBytes,
                fileName = cleanName,
                durationMs = durationMs,
                s3UploadId = uploadId,
                uploadStatus = "INITIATED",
                scanStatus = "PENDING",
                createdAt = clock.instant(),
            ),
        )

        return UploadIntentResponse(
            mediaId = mediaId,
            multipart = useMultipart,
            partSizeBytes = props.multipartPartSizeBytes,
            singlePutUrl = singlePutUrl,
            parts = partUrls,
            expiresInSeconds = props.presignTtlSeconds,
        )
    }

    @Transactional
    fun completeUpload(
        userId: UUID,
        coupleId: UUID,
        mediaId: UUID,
        parts: List<UploadedPartReceipt>,
        checksumSha256: String?,
    ): MediaObjectEntity {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val entity = mediaRepository.findById(mediaId)
            .orElseThrow { NotFoundException("MEDIA_NOT_FOUND", "Media object not found") }

        if (entity.coupleId != coupleId || entity.ownerId != userId) {
            throw ForbiddenException("MEDIA_FORBIDDEN", "Cannot complete upload for another couple or owner")
        }
        if (entity.uploadStatus == "READY") {
            return entity
        }

        val uploadId = entity.s3UploadId
        if (uploadId != null) {
            if (parts.isEmpty()) {
                throw BadRequestException("PARTS_REQUIRED", "Multipart upload parts are required to complete upload")
            }
            objectStorage.completeMultipart(entity.objectKey, uploadId, parts)
        }

        val probe = objectStorage.probeObject(entity.objectKey)
        if (probe.contentLength <= 0 || probe.contentLength > props.maxFileSizeBytes) {
            runCatching { objectStorage.deleteObject(entity.objectKey) }
            entity.uploadStatus = "REJECTED"
            entity.scanStatus = "FAILED"
            mediaRepository.save(entity)
            throw BadRequestException("INVALID_UPLOADED_SIZE", "Uploaded object size violates 200 MB boundary")
        }

        if (!MagicByteValidator.matchesContent(entity.mimeType, probe.headerBytes)) {
            runCatching { objectStorage.deleteObject(entity.objectKey) }
            entity.uploadStatus = "REJECTED"
            entity.scanStatus = "FAILED"
            mediaRepository.save(entity)
            throw BadRequestException(
                "CONTENT_TYPE_MISMATCH",
                "Uploaded file header bytes do not match declared MIME type ${entity.mimeType}",
            )
        }

        entity.checksumSha256 = checksumSha256?.take(64)
        entity.uploadStatus = "READY"
        entity.scanStatus = "PASSED"
        return mediaRepository.save(entity)
    }

    @Transactional(readOnly = true)
    fun getDownloadUrl(userId: UUID, coupleId: UUID, mediaId: UUID): MediaDownloadResponse {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val entity = mediaRepository.findById(mediaId)
            .orElseThrow { NotFoundException("MEDIA_NOT_FOUND", "Media object not found") }
        if (entity.coupleId != coupleId || entity.deletedAt != null || entity.uploadStatus != "READY") {
            throw NotFoundException("MEDIA_NOT_FOUND", "Media object not available")
        }
        val url = objectStorage.presignGet(entity.objectKey, props.presignTtlSeconds, entity.fileName)
        return MediaDownloadResponse(
            mediaId = entity.id,
            mimeType = entity.mimeType,
            sizeBytes = entity.sizeBytes,
            fileName = entity.fileName,
            durationMs = entity.durationMs,
            url = url,
            expiresInSeconds = props.presignTtlSeconds,
        )
    }

    @Transactional
    fun deleteMediaForCouple(coupleId: UUID, mediaId: UUID, now: Instant) {
        val entity = mediaRepository.findById(mediaId).orElse(null) ?: return
        if (entity.coupleId == coupleId && entity.deletedAt == null) {
            entity.deletedAt = now
            mediaRepository.save(entity)
            runCatching { objectStorage.deleteObject(entity.objectKey) }
        }
    }
}

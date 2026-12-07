package com.myworld.media

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "media_objects")
class MediaObjectEntity(
    @Id
    val id: UUID,
    @Column(name = "couple_id", nullable = false)
    val coupleId: UUID,
    @Column(name = "owner_id", nullable = false)
    val ownerId: UUID,
    @Column(name = "object_key", nullable = false, unique = true, length = 512)
    val objectKey: String,
    @Column(name = "thumbnail_key", length = 512)
    var thumbnailKey: String? = null,
    @Column(name = "mime_type", nullable = false, length = 128)
    val mimeType: String,
    @Column(name = "size_bytes", nullable = false)
    val sizeBytes: Long,
    @Column(name = "file_name", length = 255)
    val fileName: String? = null,
    @Column(name = "duration_ms")
    val durationMs: Long? = null,
    @Column(name = "s3_upload_id", length = 255)
    var s3UploadId: String? = null,
    @Column(name = "checksum_sha256", length = 64)
    var checksumSha256: String? = null,
    @Column(name = "upload_status", nullable = false, length = 24)
    var uploadStatus: String = "INITIATED",
    @Column(name = "scan_status", nullable = false, length = 24)
    var scanStatus: String = "PENDING",
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
    @Column(name = "deleted_at")
    var deletedAt: Instant? = null,
)

interface MediaObjectRepository : JpaRepository<MediaObjectEntity, UUID>

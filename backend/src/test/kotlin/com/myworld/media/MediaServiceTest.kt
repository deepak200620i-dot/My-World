package com.myworld.media

import com.myworld.couple.CoupleAuthorizationService
import com.myworld.couple.CoupleMemberEntity
import com.myworld.couple.CoupleMemberId
import com.myworld.couple.CoupleMemberRepository
import com.myworld.shared.BadRequestException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Optional
import java.util.UUID

class MediaServiceTest {

    private val now = Instant.parse("2026-12-07T08:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val props = AppMediaProperties(
        accessKey = "test",
        secretKey = "test",
        maxFileSizeBytes = 209_715_200L,
        multipartPartSizeBytes = 10_485_760L,
    )

    @Test
    fun `initiates multipart upload for 25MB video and single put for 2MB photo`() {
        val mediaRepo = mock<MediaObjectRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val authz = CoupleAuthorizationService(memberRepo)
        val storage = mock<ObjectStoragePort>()

        val userA = UUID.randomUUID()
        val coupleId = UUID.randomUUID()
        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userA, "ACTIVE"))
            .thenReturn(CoupleMemberEntity(CoupleMemberId(coupleId, userA), "CREATOR"))
        whenever(mediaRepo.save(any<MediaObjectEntity>())).thenAnswer { it.arguments[0] }
        whenever(storage.presignSinglePut(any(), any(), any())).thenReturn("https://s3.test/put")
        whenever(storage.initiateMultipart(any(), any())).thenReturn("upload-id-1")
        whenever(storage.presignPart(any(), any(), any(), any())).thenReturn("https://s3.test/part")

        val service = MediaService(mediaRepo, authz, storage, props, clock)

        val photo = service.initiateUpload(userA, coupleId, "image/jpeg", 2_000_000L, "pic.jpg", null)
        assertFalse(photo.multipart)
        assertEquals("https://s3.test/put", photo.singlePutUrl)

        val video = service.initiateUpload(userA, coupleId, "video/mp4", 25_000_000L, "clip.mp4", 12_000L)
        assertTrue(video.multipart)
        assertEquals(3, video.parts.size)
    }

    @Test
    fun `rejects files larger than 200 MB`() {
        val mediaRepo = mock<MediaObjectRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val authz = CoupleAuthorizationService(memberRepo)
        val storage = mock<ObjectStoragePort>()
        val userA = UUID.randomUUID()
        val coupleId = UUID.randomUUID()

        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userA, "ACTIVE"))
            .thenReturn(CoupleMemberEntity(CoupleMemberId(coupleId, userA), "CREATOR"))

        val service = MediaService(mediaRepo, authz, storage, props, clock)
        assertThrows(BadRequestException::class.java) {
            service.initiateUpload(userA, coupleId, "video/mp4", 209_715_201L, "huge.mp4", null)
        }
    }

    @Test
    fun `completeUpload deletes spoofed object and rejects on magic byte mismatch`() {
        val mediaRepo = mock<MediaObjectRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val authz = CoupleAuthorizationService(memberRepo)
        val storage = mock<ObjectStoragePort>()

        val userA = UUID.randomUUID()
        val coupleId = UUID.randomUUID()
        val mediaId = UUID.randomUUID()
        val entity = MediaObjectEntity(
            id = mediaId,
            coupleId = coupleId,
            ownerId = userA,
            objectKey = "couples/$coupleId/$mediaId",
            mimeType = "image/png",
            sizeBytes = 1024L,
        )

        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userA, "ACTIVE"))
            .thenReturn(CoupleMemberEntity(CoupleMemberId(coupleId, userA), "CREATOR"))
        whenever(mediaRepo.findById(mediaId)).thenReturn(Optional.of(entity))
        whenever(mediaRepo.save(any<MediaObjectEntity>())).thenAnswer { it.arguments[0] }
        whenever(storage.probeObject(entity.objectKey)).thenReturn(
            StoredObjectProbe(contentLength = 1024L, headerBytes = "<svg><script>".toByteArray()),
        )

        val service = MediaService(mediaRepo, authz, storage, props, clock)
        assertThrows(BadRequestException::class.java) {
            service.completeUpload(userA, coupleId, mediaId, emptyList(), null)
        }
        verify(storage).deleteObject(entity.objectKey)
        assertEquals("REJECTED", entity.uploadStatus)
    }
}

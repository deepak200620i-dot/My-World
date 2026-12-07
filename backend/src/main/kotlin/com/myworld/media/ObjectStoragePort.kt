package com.myworld.media

import com.myworld.shared.BadRequestException
import org.springframework.stereotype.Component
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.S3Configuration
import software.amazon.awssdk.services.s3.model.AbortMultipartUploadRequest
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest
import software.amazon.awssdk.services.s3.model.CompletedMultipartUpload
import software.amazon.awssdk.services.s3.model.CompletedPart
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest
import software.amazon.awssdk.services.s3.model.GetObjectRequest
import software.amazon.awssdk.services.s3.model.HeadObjectRequest
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import software.amazon.awssdk.services.s3.model.UploadPartRequest
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest
import software.amazon.awssdk.services.s3.presigner.model.UploadPartPresignRequest
import java.net.URI
import java.time.Duration

data class UploadedPartReceipt(
    val partNumber: Int,
    val eTag: String,
)

data class StoredObjectProbe(
    val contentLength: Long,
    val headerBytes: ByteArray,
)

interface ObjectStoragePort {
    fun presignSinglePut(objectKey: String, mimeType: String, ttlSeconds: Long): String
    fun initiateMultipart(objectKey: String, mimeType: String): String
    fun presignPart(objectKey: String, uploadId: String, partNumber: Int, ttlSeconds: Long): String
    fun completeMultipart(objectKey: String, uploadId: String, parts: List<UploadedPartReceipt>)
    fun abortMultipart(objectKey: String, uploadId: String)
    fun probeObject(objectKey: String): StoredObjectProbe
    fun presignGet(objectKey: String, ttlSeconds: Long, downloadFileName: String?): String
    fun deleteObject(objectKey: String)
}

@Component
class S3ObjectStorageAdapter(
    private val props: AppMediaProperties,
) : ObjectStoragePort {

    private fun requireConfigured() {
        if (props.accessKey.isBlank() || props.secretKey.isBlank()) {
            throw BadRequestException(
                code = "MEDIA_STORAGE_NOT_CONFIGURED",
                message = "Object storage credentials (MEDIA_S3_ACCESS_KEY / MEDIA_S3_SECRET_KEY) are not configured",
            )
        }
    }

    private val credentialsProvider by lazy {
        StaticCredentialsProvider.create(AwsBasicCredentials.create(props.accessKey, props.secretKey))
    }

    private val s3Client: S3Client by lazy {
        requireConfigured()
        S3Client.builder()
            .endpointOverride(URI.create(props.endpoint))
            .region(Region.of(props.region))
            .credentialsProvider(credentialsProvider)
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
            .build()
    }

    private val presigner: S3Presigner by lazy {
        requireConfigured()
        S3Presigner.builder()
            .endpointOverride(URI.create(props.endpoint))
            .region(Region.of(props.region))
            .credentialsProvider(credentialsProvider)
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
            .build()
    }

    override fun presignSinglePut(objectKey: String, mimeType: String, ttlSeconds: Long): String {
        val req = PutObjectRequest.builder()
            .bucket(props.bucket)
            .key(objectKey)
            .contentType(mimeType)
            .build()
        return presigner.presignPutObject(
            PutObjectPresignRequest.builder()
                .signatureDuration(Duration.ofSeconds(ttlSeconds))
                .putObjectRequest(req)
                .build(),
        ).url().toString()
    }

    override fun initiateMultipart(objectKey: String, mimeType: String): String {
        return s3Client.createMultipartUpload(
            CreateMultipartUploadRequest.builder()
                .bucket(props.bucket)
                .key(objectKey)
                .contentType(mimeType)
                .build(),
        ).uploadId()
    }

    override fun presignPart(objectKey: String, uploadId: String, partNumber: Int, ttlSeconds: Long): String {
        val req = UploadPartRequest.builder()
            .bucket(props.bucket)
            .key(objectKey)
            .uploadId(uploadId)
            .partNumber(partNumber)
            .build()
        return presigner.presignUploadPart(
            UploadPartPresignRequest.builder()
                .signatureDuration(Duration.ofSeconds(ttlSeconds))
                .uploadPartRequest(req)
                .build(),
        ).url().toString()
    }

    override fun completeMultipart(objectKey: String, uploadId: String, parts: List<UploadedPartReceipt>) {
        val completedParts = parts.sortedBy { it.partNumber }.map {
            CompletedPart.builder().partNumber(it.partNumber).eTag(it.eTag).build()
        }
        s3Client.completeMultipartUpload(
            CompleteMultipartUploadRequest.builder()
                .bucket(props.bucket)
                .key(objectKey)
                .uploadId(uploadId)
                .multipartUpload(CompletedMultipartUpload.builder().parts(completedParts).build())
                .build(),
        )
    }

    override fun abortMultipart(objectKey: String, uploadId: String) {
        s3Client.abortMultipartUpload(
            AbortMultipartUploadRequest.builder()
                .bucket(props.bucket)
                .key(objectKey)
                .uploadId(uploadId)
                .build(),
        )
    }

    override fun probeObject(objectKey: String): StoredObjectProbe {
        val head = s3Client.headObject(
            HeadObjectRequest.builder().bucket(props.bucket).key(objectKey).build(),
        )
        val length = head.contentLength()
        val endByte = minOf(31L, maxOf(0L, length - 1L))
        val bytes = if (length > 0) {
            s3Client.getObjectAsBytes(
                GetObjectRequest.builder()
                    .bucket(props.bucket)
                    .key(objectKey)
                    .range("bytes=0-$endByte")
                    .build(),
            ).asByteArray()
        } else {
            ByteArray(0)
        }
        return StoredObjectProbe(contentLength = length, headerBytes = bytes)
    }

    override fun presignGet(objectKey: String, ttlSeconds: Long, downloadFileName: String?): String {
        val builder = GetObjectRequest.builder()
            .bucket(props.bucket)
            .key(objectKey)
        if (!downloadFileName.isNullOrBlank()) {
            builder.responseContentDisposition("inline; filename=\"$downloadFileName\"")
        }
        return presigner.presignGetObject(
            GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofSeconds(ttlSeconds))
                .getObjectRequest(builder.build())
                .build(),
        ).url().toString()
    }

    override fun deleteObject(objectKey: String) {
        s3Client.deleteObject(
            DeleteObjectRequest.builder().bucket(props.bucket).key(objectKey).build(),
        )
    }
}

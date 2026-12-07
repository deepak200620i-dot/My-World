package com.myworld.messaging

import com.myworld.couple.CoupleAuthorizationService
import com.myworld.couple.CoupleMemberRepository
import com.myworld.couple.CoupleSpaceRepository
import com.myworld.expressions.CuratedStickerCatalog
import com.myworld.identity.UserRepository
import com.myworld.media.MediaObjectRepository
import com.myworld.media.MediaService
import com.myworld.notifications.NotificationService
import com.myworld.realtime.RealtimeEventPublisher
import com.myworld.shared.BadRequestException
import com.myworld.shared.ConflictException
import com.myworld.shared.ForbiddenException
import com.myworld.shared.NotFoundException
import org.springframework.data.domain.PageRequest
import org.springframework.lang.Nullable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.util.UUID

enum class DeleteScope {
    SELF,
    EVERYONE,
}

data class ChatMessageDto(
    val id: UUID,
    val coupleId: UUID,
    val senderId: UUID,
    val clientMessageId: UUID,
    val serverSequence: Long,
    val messageType: String,
    val body: String?,
    val replyToMessageId: UUID?,
    val mediaObjectId: UUID?,
    val mimeType: String? = null,
    val fileName: String? = null,
    val sizeBytes: Long? = null,
    val durationMs: Long? = null,
    val stickerId: String? = null,
    val createdAt: Instant,
    val deliveredAt: Instant?,
    val readAt: Instant?,
    val deletedForEveryoneAt: Instant?,
)

data class MessageSyncPageDto(
    val messages: List<ChatMessageDto>,
    val latestCoupleSequence: Long,
    val hasMore: Boolean,
)

data class MessageReceiptEventDto(
    val messageIds: List<UUID>,
    val recipientId: UUID,
    val deliveredAt: Instant?,
    val readAt: Instant?,
)

data class MessageDeletedEventDto(
    val messageId: UUID,
    val serverSequence: Long,
    val deletedAt: Instant,
    val deletedByUserId: UUID,
)

@Service
class MessageService(
    private val messageRepository: ConversationMessageRepository,
    private val receiptRepository: MessageReceiptRepository,
    private val hiddenRepository: MessageHiddenForUserRepository,
    private val coupleSpaceRepository: CoupleSpaceRepository,
    private val coupleMemberRepository: CoupleMemberRepository,
    private val userRepository: UserRepository,
    private val coupleAuthorizationService: CoupleAuthorizationService,
    private val realtimeEventPublisher: RealtimeEventPublisher,
    private val notificationService: NotificationService,
    private val clock: Clock,
    @Nullable private val mediaObjectRepository: MediaObjectRepository? = null,
    @Nullable private val mediaService: MediaService? = null,
) {

    @Transactional
    fun sendTextMessage(
        userId: UUID,
        coupleId: UUID,
        clientMessageId: UUID,
        rawBody: String,
        replyToMessageId: UUID?,
    ): ChatMessageDto = sendMessage(
        userId = userId,
        coupleId = coupleId,
        clientMessageId = clientMessageId,
        messageTypeRaw = "TEXT",
        rawBody = rawBody,
        replyToMessageId = replyToMessageId,
        mediaObjectId = null,
        stickerId = null,
    )

    @Transactional
    fun sendMessage(
        userId: UUID,
        coupleId: UUID,
        clientMessageId: UUID,
        messageTypeRaw: String,
        rawBody: String?,
        replyToMessageId: UUID?,
        mediaObjectId: UUID?,
        stickerId: String?,
    ): ChatMessageDto {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)

        val type = messageTypeRaw.uppercase().trim()
        if (type !in setOf("TEXT", "IMAGE", "VIDEO", "VOICE", "FILE", "STICKER", "GIF")) {
            throw BadRequestException("INVALID_MESSAGE_TYPE", "Unsupported message type: $type")
        }

        val cleanedBody = rawBody?.trim()?.takeIf { it.isNotEmpty() }
        if (type == "TEXT" && (cleanedBody == null || cleanedBody.length > 4000)) {
            throw BadRequestException("INVALID_MESSAGE_BODY", "Message text must be between 1 and 4000 characters")
        }
        if (cleanedBody != null && cleanedBody.length > 4000) {
            throw BadRequestException("INVALID_MESSAGE_BODY", "Caption/text cannot exceed 4000 characters")
        }

        val space = coupleSpaceRepository.findByIdForUpdate(coupleId)
            ?: throw NotFoundException("COUPLE_NOT_FOUND", "Couple space not found")
        if (space.status == "UNLINKED") {
            throw ConflictException("COUPLE_UNLINKED", "Cannot send messages in an unlinked couple space")
        }

        // Idempotent retry handling: return existing persisted row without incrementing sequence.
        val existing = messageRepository.findByCoupleIdAndSenderIdAndClientMessageId(
            coupleId = coupleId,
            senderId = userId,
            clientMessageId = clientMessageId,
        )
        if (existing != null) {
            val receipt = receiptRepository.findFirstByIdMessageId(existing.id)
            return existing.toDto(receipt, mediaObjectRepository?.findById(existing.mediaObjectId ?: UUID(0, 0))?.orElse(null))
        }

        val mediaEntity = if (type in setOf("IMAGE", "VIDEO", "VOICE", "FILE")) {
            val targetMediaId = mediaObjectId
                ?: throw BadRequestException("MEDIA_REQUIRED", "mediaObjectId is required for $type messages")
            val media = mediaObjectRepository?.findById(targetMediaId)?.orElse(null)
                ?: throw NotFoundException("MEDIA_NOT_FOUND", "Media object not found")
            if (media.coupleId != coupleId || media.ownerId != userId || media.uploadStatus != "READY") {
                throw ForbiddenException("MEDIA_NOT_READY", "Media object is not ready or does not belong to you")
            }
            media
        } else {
            null
        }

        val validatedStickerId = if (type == "STICKER") {
            val sid = stickerId?.trim() ?: throw BadRequestException("STICKER_REQUIRED", "stickerId is required")
            CuratedStickerCatalog.findById(sid)?.id
                ?: throw BadRequestException("UNKNOWN_STICKER", "Unknown sticker asset")
        } else {
            null
        }

        if (replyToMessageId != null) {
            val target = messageRepository.findById(replyToMessageId)
                .orElseThrow { BadRequestException("INVALID_REPLY_TARGET", "Reply target message not found") }
            if (target.coupleId != coupleId) {
                throw BadRequestException("INVALID_REPLY_TARGET", "Reply target belongs to another space")
            }
        }

        val now = clock.instant()
        space.nextMessageSeq += 1
        val seq = space.nextMessageSeq
        coupleSpaceRepository.save(space)

        val entity = messageRepository.save(
            ConversationMessageEntity(
                id = UUID.randomUUID(),
                coupleId = coupleId,
                senderId = userId,
                clientMessageId = clientMessageId,
                serverSequence = seq,
                messageType = type,
                body = cleanedBody,
                replyToMessageId = replyToMessageId,
                mediaObjectId = mediaEntity?.id,
                metadataJson = validatedStickerId,
                createdAt = now,
            ),
        )

        val partnerMember = coupleMemberRepository
            .findAllByIdCoupleIdAndMembershipStatus(coupleId, "ACTIVE")
            .firstOrNull { it.id.userId != userId }

        var receipt: MessageReceiptEntity? = null
        if (partnerMember != null) {
            receipt = receiptRepository.save(
                MessageReceiptEntity(
                    id = MessageReceiptId(messageId = entity.id, recipientId = partnerMember.id.userId),
                ),
            )
        }

        val dto = entity.toDto(receipt, mediaEntity)
        realtimeEventPublisher.publishToCouple(coupleId, "MESSAGE_CREATED", dto)

        if (partnerMember != null) {
            val senderName = userRepository.findById(userId).map { it.displayName }.orElse("Partner")
            notificationService.notifyNewMessage(
                recipientUserId = partnerMember.id.userId,
                coupleId = coupleId,
                senderDisplayName = senderName,
                serverSequence = seq,
            )
        }
        return dto
    }

    @Transactional(readOnly = true)
    fun syncAfterSequence(
        userId: UUID,
        coupleId: UUID,
        afterSeq: Long,
        limit: Int,
    ): MessageSyncPageDto {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val space = coupleSpaceRepository.findById(coupleId)
            .orElseThrow { NotFoundException("COUPLE_NOT_FOUND", "Couple space not found") }
        val bounded = limit.coerceIn(1, 100)
        val rows = messageRepository.findAfterSequence(
            coupleId = coupleId,
            userId = userId,
            afterSeq = afterSeq,
            pageable = PageRequest.of(0, bounded + 1),
        )
        val hasMore = rows.size > bounded
        val pageRows = rows.take(bounded)
        return MessageSyncPageDto(
            messages = attachReceipts(pageRows),
            latestCoupleSequence = space.nextMessageSeq,
            hasMore = hasMore,
        )
    }

    @Transactional(readOnly = true)
    fun historyBeforeSequence(
        userId: UUID,
        coupleId: UUID,
        beforeSeq: Long?,
        limit: Int,
    ): MessageSyncPageDto {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val space = coupleSpaceRepository.findById(coupleId)
            .orElseThrow { NotFoundException("COUPLE_NOT_FOUND", "Couple space not found") }
        val bounded = limit.coerceIn(1, 50)
        val rows = messageRepository.findBeforeSequence(
            coupleId = coupleId,
            userId = userId,
            beforeSeq = beforeSeq,
            pageable = PageRequest.of(0, bounded + 1),
        )
        val hasMore = rows.size > bounded
        val pageRows = rows.take(bounded)
        return MessageSyncPageDto(
            messages = attachReceipts(pageRows),
            latestCoupleSequence = space.nextMessageSeq,
            hasMore = hasMore,
        )
    }

    @Transactional
    fun ackDelivered(
        userId: UUID,
        coupleId: UUID,
        messageIds: List<UUID>,
    ) {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        if (messageIds.isEmpty()) return
        val boundedIds = messageIds.distinct().take(100)
        val messages = messageRepository.findAllById(boundedIds)
            .filter { it.coupleId == coupleId && it.senderId != userId }
        if (messages.isEmpty()) return

        val now = clock.instant()
        val receiptsByMsg = receiptRepository.findAllByIdMessageIdIn(messages.map { it.id })
            .associateBy { it.id.messageId }

        val updatedIds = mutableListOf<UUID>()
        val toSave = mutableListOf<MessageReceiptEntity>()
        for (msg in messages) {
            val receipt = receiptsByMsg[msg.id] ?: MessageReceiptEntity(
                id = MessageReceiptId(messageId = msg.id, recipientId = userId),
            )
            if (receipt.deliveredAt == null) {
                receipt.deliveredAt = now
                toSave.add(receipt)
                updatedIds.add(msg.id)
            }
        }
        if (toSave.isNotEmpty()) {
            receiptRepository.saveAll(toSave)
            realtimeEventPublisher.publishToCouple(
                coupleId = coupleId,
                eventType = "MESSAGE_RECEIPT",
                payload = MessageReceiptEventDto(
                    messageIds = updatedIds,
                    recipientId = userId,
                    deliveredAt = now,
                    readAt = null,
                ),
            )
        }
    }

    @Transactional
    fun ackRead(
        userId: UUID,
        coupleId: UUID,
        messageIds: List<UUID>,
    ) {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        if (messageIds.isEmpty()) return
        val user = userRepository.findById(userId)
            .orElseThrow { NotFoundException("USER_NOT_FOUND", "User not found") }
        if (!user.readReceiptsEnabled) {
            ackDelivered(userId, coupleId, messageIds)
            return
        }

        val boundedIds = messageIds.distinct().take(100)
        val messages = messageRepository.findAllById(boundedIds)
            .filter { it.coupleId == coupleId && it.senderId != userId }
        if (messages.isEmpty()) return

        val now = clock.instant()
        val receiptsByMsg = receiptRepository.findAllByIdMessageIdIn(messages.map { it.id })
            .associateBy { it.id.messageId }

        val updatedIds = mutableListOf<UUID>()
        val toSave = mutableListOf<MessageReceiptEntity>()
        for (msg in messages) {
            val receipt = receiptsByMsg[msg.id] ?: MessageReceiptEntity(
                id = MessageReceiptId(messageId = msg.id, recipientId = userId),
            )
            if (receipt.readAt == null) {
                if (receipt.deliveredAt == null) receipt.deliveredAt = now
                receipt.readAt = now
                toSave.add(receipt)
                updatedIds.add(msg.id)
            }
        }
        if (toSave.isNotEmpty()) {
            receiptRepository.saveAll(toSave)
            realtimeEventPublisher.publishToCouple(
                coupleId = coupleId,
                eventType = "MESSAGE_RECEIPT",
                payload = MessageReceiptEventDto(
                    messageIds = updatedIds,
                    recipientId = userId,
                    deliveredAt = now,
                    readAt = now,
                ),
            )
        }
    }

    @Transactional
    fun deleteMessage(
        userId: UUID,
        coupleId: UUID,
        messageId: UUID,
        scope: DeleteScope,
    ) {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val message = messageRepository.findById(messageId)
            .orElseThrow { NotFoundException("MESSAGE_NOT_FOUND", "Message not found") }
        if (message.coupleId != coupleId) {
            throw ForbiddenException("FORBIDDEN", "Message does not belong to this couple space")
        }

        val now = clock.instant()
        if (scope == DeleteScope.SELF) {
            hiddenRepository.save(
                MessageHiddenForUserEntity(
                    id = MessageHiddenId(messageId = messageId, userId = userId),
                    hiddenAt = now,
                ),
            )
            return
        }

        val receipt = receiptRepository.findFirstByIdMessageId(messageId)
        val recipientReadReceiptsEnabled = receipt?.id?.recipientId
            ?.let { recipientId -> userRepository.findById(recipientId).map { it.readReceiptsEnabled }.orElse(true) }
            ?: true

        val decision = DeleteForEveryonePolicy.evaluate(
            isSender = message.senderId == userId,
            alreadyDeletedForEveryone = message.deletedForEveryoneAt != null,
            deliveredAt = receipt?.deliveredAt,
            readAt = receipt?.readAt,
            readReceiptsEnabled = recipientReadReceiptsEnabled,
            now = now,
        )

        when (decision) {
            DeleteForEveryonePolicy.Decision.ALLOWED -> {
                message.body = null
                message.metadataJson = null
                message.deletedForEveryoneAt = now
                message.deletedByUserId = userId
                messageRepository.save(message)
                message.mediaObjectId?.let { mediaId ->
                    mediaService?.deleteMediaForCouple(coupleId, mediaId, now)
                }
                realtimeEventPublisher.publishToCouple(
                    coupleId = coupleId,
                    eventType = "MESSAGE_DELETED_FOR_EVERYONE",
                    payload = MessageDeletedEventDto(
                        messageId = message.id,
                        serverSequence = message.serverSequence,
                        deletedAt = now,
                        deletedByUserId = userId,
                    ),
                )
            }
            DeleteForEveryonePolicy.Decision.DENIED_NOT_SENDER ->
                throw ForbiddenException("NOT_SENDER", "Only the sender can delete a message for everyone")
            DeleteForEveryonePolicy.Decision.DENIED_ALREADY_DELETED ->
                throw ConflictException("ALREADY_DELETED", "Message was already deleted for everyone")
            DeleteForEveryonePolicy.Decision.DENIED_WINDOW_EXPIRED ->
                throw BadRequestException(
                    "DELETE_WINDOW_EXPIRED",
                    "Messages can only be deleted for everyone up to 10 minutes after being seen",
                )
        }
    }

    private fun attachReceipts(rows: List<ConversationMessageEntity>): List<ChatMessageDto> {
        if (rows.isEmpty()) return emptyList()
        val receiptsByMsg = receiptRepository.findAllByIdMessageIdIn(rows.map { it.id })
            .associateBy { it.id.messageId }
        val mediaIds = rows.mapNotNull { it.mediaObjectId }.distinct()
        val mediaById = if (mediaIds.isNotEmpty() && mediaObjectRepository != null) {
            mediaObjectRepository.findAllById(mediaIds).associateBy { it.id }
        } else {
            emptyMap()
        }
        return rows.map { it.toDto(receiptsByMsg[it.id], mediaById[it.mediaObjectId]) }
    }

    private fun ConversationMessageEntity.toDto(
        receipt: MessageReceiptEntity?,
        media: com.myworld.media.MediaObjectEntity? = null,
    ): ChatMessageDto =
        ChatMessageDto(
            id = id,
            coupleId = coupleId,
            senderId = senderId,
            clientMessageId = clientMessageId,
            serverSequence = serverSequence,
            messageType = messageType,
            body = if (deletedForEveryoneAt != null) null else body,
            replyToMessageId = replyToMessageId,
            mediaObjectId = if (deletedForEveryoneAt != null) null else mediaObjectId,
            mimeType = if (deletedForEveryoneAt != null) null else media?.mimeType,
            fileName = if (deletedForEveryoneAt != null) null else media?.fileName,
            sizeBytes = if (deletedForEveryoneAt != null) null else media?.sizeBytes,
            durationMs = if (deletedForEveryoneAt != null) null else media?.durationMs,
            stickerId = if (deletedForEveryoneAt != null) null else metadataJson,
            createdAt = createdAt,
            deliveredAt = receipt?.deliveredAt,
            readAt = receipt?.readAt,
            deletedForEveryoneAt = deletedForEveryoneAt,
        )
}

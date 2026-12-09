package com.myworld.messaging

import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import java.io.Serializable
import java.time.Instant
import java.util.UUID
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes

@Entity
@Table(name = "conversation_messages")
class ConversationMessageEntity(
    @Id
    val id: UUID,
    @Column(name = "couple_id", nullable = false)
    val coupleId: UUID,
    @Column(name = "sender_id", nullable = false)
    val senderId: UUID,
    @Column(name = "client_message_id", nullable = false)
    val clientMessageId: UUID,
    @Column(name = "server_sequence", nullable = false)
    val serverSequence: Long,
    @Column(name = "message_type", nullable = false, length = 24)
    val messageType: String,
    @Column(name = "body")
    var body: String? = null,
    @Column(name = "reply_to_message_id")
    val replyToMessageId: UUID? = null,
    @Column(name = "media_object_id")
    val mediaObjectId: UUID? = null,
    @field:JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata_json")
    var metadataJson: String? = null,
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
    @Column(name = "deleted_for_everyone_at")
    var deletedForEveryoneAt: Instant? = null,
    @Column(name = "deleted_by_user_id")
    var deletedByUserId: UUID? = null,
)

@Embeddable
data class MessageReceiptId(
    @Column(name = "message_id")
    val messageId: UUID = UUID(0, 0),
    @Column(name = "recipient_id")
    val recipientId: UUID = UUID(0, 0),
) : Serializable

@Entity
@Table(name = "message_receipts")
class MessageReceiptEntity(
    @EmbeddedId
    val id: MessageReceiptId,
    @Column(name = "delivered_at")
    var deliveredAt: Instant? = null,
    @Column(name = "read_at")
    var readAt: Instant? = null,
)

@Embeddable
data class MessageHiddenId(
    @Column(name = "message_id")
    val messageId: UUID = UUID(0, 0),
    @Column(name = "user_id")
    val userId: UUID = UUID(0, 0),
) : Serializable

@Entity
@Table(name = "message_hidden_for_user")
class MessageHiddenForUserEntity(
    @EmbeddedId
    val id: MessageHiddenId,
    @Column(name = "hidden_at", nullable = false)
    val hiddenAt: Instant = Instant.now(),
)

interface ConversationMessageRepository : JpaRepository<ConversationMessageEntity, UUID> {
    fun findByCoupleIdAndSenderIdAndClientMessageId(
        coupleId: UUID,
        senderId: UUID,
        clientMessageId: UUID,
    ): ConversationMessageEntity?

    @Query(
        """
        SELECT m FROM ConversationMessageEntity m
        WHERE m.coupleId = :coupleId
          AND m.serverSequence > :afterSeq
          AND NOT EXISTS (
              SELECT 1 FROM MessageHiddenForUserEntity h
              WHERE h.id.messageId = m.id AND h.id.userId = :userId
          )
        ORDER BY m.serverSequence ASC
        """,
    )
    fun findAfterSequence(
        coupleId: UUID,
        userId: UUID,
        afterSeq: Long,
        pageable: Pageable,
    ): List<ConversationMessageEntity>

    @Query(
        """
        SELECT m FROM ConversationMessageEntity m
        WHERE m.coupleId = :coupleId
          AND (:beforeSeq IS NULL OR m.serverSequence < :beforeSeq)
          AND NOT EXISTS (
              SELECT 1 FROM MessageHiddenForUserEntity h
              WHERE h.id.messageId = m.id AND h.id.userId = :userId
          )
        ORDER BY m.serverSequence DESC
        """,
    )
    fun findBeforeSequence(
        coupleId: UUID,
        userId: UUID,
        beforeSeq: Long?,
        pageable: Pageable,
    ): List<ConversationMessageEntity>
}

interface MessageReceiptRepository : JpaRepository<MessageReceiptEntity, MessageReceiptId> {
    fun findAllByIdMessageIdIn(messageIds: Collection<UUID>): List<MessageReceiptEntity>
    fun findFirstByIdMessageId(messageId: UUID): MessageReceiptEntity?
}

interface MessageHiddenForUserRepository : JpaRepository<MessageHiddenForUserEntity, MessageHiddenId>

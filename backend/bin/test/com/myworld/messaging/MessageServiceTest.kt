package com.myworld.messaging

import com.myworld.couple.CoupleAuthorizationService
import com.myworld.couple.CoupleMemberEntity
import com.myworld.couple.CoupleMemberId
import com.myworld.couple.CoupleMemberRepository
import com.myworld.couple.CoupleSpaceEntity
import com.myworld.couple.CoupleSpaceRepository
import com.myworld.identity.UserEntity
import com.myworld.identity.UserRepository
import com.myworld.notifications.NotificationService
import com.myworld.realtime.RealtimeEventPublisher
import com.myworld.shared.BadRequestException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Optional
import java.util.UUID

class MessageServiceTest {

    private val now = Instant.parse("2026-12-06T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    @Test
    fun `sendTextMessage persists durably, increments sequence, and prevents duplicate retries`() {
        val msgRepo = mock<ConversationMessageRepository>()
        val receiptRepo = mock<MessageReceiptRepository>()
        val hiddenRepo = mock<MessageHiddenForUserRepository>()
        val spaceRepo = mock<CoupleSpaceRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val userRepo = mock<UserRepository>()
        val authz = CoupleAuthorizationService(memberRepo)
        val wsPublisher = mock<RealtimeEventPublisher>()
        val notifService = mock<NotificationService>()

        val userA = UUID.randomUUID()
        val userB = UUID.randomUUID()
        val coupleId = UUID.randomUUID()
        val clientMsgId = UUID.randomUUID()
        val space = CoupleSpaceEntity(id = coupleId, status = "ACTIVE", nextMessageSeq = 9L)
        val memberA = CoupleMemberEntity(CoupleMemberId(coupleId, userA), "CREATOR")
        val memberB = CoupleMemberEntity(CoupleMemberId(coupleId, userB), "PARTNER")

        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userA, "ACTIVE"))
            .thenReturn(memberA)
        whenever(spaceRepo.findByIdForUpdate(coupleId)).thenReturn(space)
        whenever(msgRepo.findByCoupleIdAndSenderIdAndClientMessageId(coupleId, userA, clientMsgId))
            .thenReturn(null)
        whenever(spaceRepo.save(any<CoupleSpaceEntity>())).thenAnswer { it.arguments[0] }
        whenever(msgRepo.save(any<ConversationMessageEntity>())).thenAnswer { it.arguments[0] }
        whenever(memberRepo.findAllByIdCoupleIdAndMembershipStatus(coupleId, "ACTIVE"))
            .thenReturn(listOf(memberA, memberB))
        whenever(receiptRepo.save(any<MessageReceiptEntity>())).thenAnswer { it.arguments[0] }
        whenever(userRepo.findById(userA)).thenReturn(Optional.of(UserEntity(userA, "sa", "a@t", "Alice")))

        val service = MessageService(
            msgRepo, receiptRepo, hiddenRepo, spaceRepo, memberRepo, userRepo,
            authz, wsPublisher, notifService, clock,
        )

        val first = service.sendTextMessage(userA, coupleId, clientMsgId, "Hello love", null)
        assertEquals(10L, first.serverSequence)
        assertEquals(10L, space.nextMessageSeq)
        verify(wsPublisher).publishToCouple(eq(coupleId), eq("MESSAGE_CREATED"), any())
        verify(notifService).notifyNewMessage(userB, coupleId, "Alice", 10L)

        // Retry with same clientMessageId returns existing row without incrementing sequence
        val persisted = ConversationMessageEntity(
            id = first.id,
            coupleId = coupleId,
            senderId = userA,
            clientMessageId = clientMsgId,
            serverSequence = 10L,
            messageType = "TEXT",
            body = "Hello love",
            createdAt = now,
        )
        whenever(msgRepo.findByCoupleIdAndSenderIdAndClientMessageId(coupleId, userA, clientMsgId))
            .thenReturn(persisted)
        whenever(receiptRepo.findFirstByIdMessageId(first.id)).thenReturn(null)

        val retry = service.sendTextMessage(userA, coupleId, clientMsgId, "Hello love", null)
        assertEquals(first.id, retry.id)
        assertEquals(10L, space.nextMessageSeq)
    }

    @Test
    fun `ackRead respects readReceiptsEnabled=false by recording deliveredAt only`() {
        val msgRepo = mock<ConversationMessageRepository>()
        val receiptRepo = mock<MessageReceiptRepository>()
        val hiddenRepo = mock<MessageHiddenForUserRepository>()
        val spaceRepo = mock<CoupleSpaceRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val userRepo = mock<UserRepository>()
        val authz = CoupleAuthorizationService(memberRepo)
        val wsPublisher = mock<RealtimeEventPublisher>()
        val notifService = mock<NotificationService>()

        val userA = UUID.randomUUID()
        val userB = UUID.randomUUID()
        val coupleId = UUID.randomUUID()
        val msgId = UUID.randomUUID()

        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userB, "ACTIVE"))
            .thenReturn(CoupleMemberEntity(CoupleMemberId(coupleId, userB), "PARTNER"))
        whenever(userRepo.findById(userB)).thenReturn(
            Optional.of(UserEntity(userB, "sb", "b@t", "Bob", readReceiptsEnabled = false)),
        )
        val msg = ConversationMessageEntity(
            id = msgId, coupleId = coupleId, senderId = userA,
            clientMessageId = UUID.randomUUID(), serverSequence = 1L, messageType = "TEXT", body = "Hi",
        )
        val receipt = MessageReceiptEntity(MessageReceiptId(msgId, userB))
        whenever(msgRepo.findAllById(any())).thenReturn(listOf(msg))
        whenever(receiptRepo.findAllByIdMessageIdIn(any())).thenReturn(listOf(receipt))

        val service = MessageService(
            msgRepo, receiptRepo, hiddenRepo, spaceRepo, memberRepo, userRepo,
            authz, wsPublisher, notifService, clock,
        )
        service.ackRead(userB, coupleId, listOf(msgId))

        assertNotNull(receipt.deliveredAt)
        assertNull(receipt.readAt)
    }

    @Test
    fun `deleteMessage EVERYONE enforces 10 minute after seen window`() {
        val msgRepo = mock<ConversationMessageRepository>()
        val receiptRepo = mock<MessageReceiptRepository>()
        val hiddenRepo = mock<MessageHiddenForUserRepository>()
        val spaceRepo = mock<CoupleSpaceRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val userRepo = mock<UserRepository>()
        val authz = CoupleAuthorizationService(memberRepo)
        val wsPublisher = mock<RealtimeEventPublisher>()
        val notifService = mock<NotificationService>()

        val userA = UUID.randomUUID()
        val userB = UUID.randomUUID()
        val coupleId = UUID.randomUUID()
        val msgId = UUID.randomUUID()

        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userA, "ACTIVE"))
            .thenReturn(CoupleMemberEntity(CoupleMemberId(coupleId, userA), "CREATOR"))

        val msg = ConversationMessageEntity(
            id = msgId, coupleId = coupleId, senderId = userA,
            clientMessageId = UUID.randomUUID(), serverSequence = 5L, messageType = "TEXT", body = "Secret",
        )
        whenever(msgRepo.findById(msgId)).thenReturn(Optional.of(msg))
        whenever(userRepo.findById(userB)).thenReturn(Optional.of(UserEntity(userB, "sb", "b@t", "Bob")))

        // Seen 11 minutes ago -> denied
        whenever(receiptRepo.findFirstByIdMessageId(msgId)).thenReturn(
            MessageReceiptEntity(
                id = MessageReceiptId(msgId, userB),
                deliveredAt = now.minusSeconds(700),
                readAt = now.minusSeconds(660),
            ),
        )

        val service = MessageService(
            msgRepo, receiptRepo, hiddenRepo, spaceRepo, memberRepo, userRepo,
            authz, wsPublisher, notifService, clock,
        )
        assertThrows(BadRequestException::class.java) {
            service.deleteMessage(userA, coupleId, msgId, DeleteScope.EVERYONE)
        }
        verify(wsPublisher, never()).publishToCouple(any(), eq("MESSAGE_DELETED_FOR_EVERYONE"), any())

        // Seen 5 minutes ago -> allowed and wipes body
        whenever(receiptRepo.findFirstByIdMessageId(msgId)).thenReturn(
            MessageReceiptEntity(
                id = MessageReceiptId(msgId, userB),
                deliveredAt = now.minusSeconds(400),
                readAt = now.minusSeconds(300),
            ),
        )
        service.deleteMessage(userA, coupleId, msgId, DeleteScope.EVERYONE)
        assertNull(msg.body)
        assertNotNull(msg.deletedForEveryoneAt)
        verify(wsPublisher).publishToCouple(eq(coupleId), eq("MESSAGE_DELETED_FOR_EVERYONE"), any())
    }
}

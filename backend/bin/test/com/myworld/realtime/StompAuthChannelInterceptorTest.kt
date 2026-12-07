package com.myworld.realtime

import com.myworld.config.AppAuthProperties
import com.myworld.couple.CoupleAuthorizationService
import com.myworld.couple.CoupleMemberEntity
import com.myworld.couple.CoupleMemberId
import com.myworld.couple.CoupleMemberRepository
import com.myworld.identity.JwtService
import com.myworld.shared.ForbiddenException
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.springframework.http.HttpHeaders
import org.springframework.messaging.MessageChannel
import org.springframework.messaging.simp.stomp.StompCommand
import org.springframework.messaging.simp.stomp.StompHeaderAccessor
import org.springframework.messaging.support.MessageBuilder
import java.time.Clock
import java.util.UUID

class StompAuthChannelInterceptorTest {

    @Test
    fun `blocks STOMP subscribe to unauthorized couple topic`() {
        val jwtService = JwtService(
            AppAuthProperties(jwtSecret = "test-only-signing-secret-must-be-at-least-32-bytes-long"),
            Clock.systemUTC(),
        )
        val memberRepo = mock<CoupleMemberRepository>()
        val authz = CoupleAuthorizationService(memberRepo)
        val interceptor = StompAuthChannelInterceptor(jwtService, authz)
        val channel = mock<MessageChannel>()

        val userId = UUID.randomUUID()
        val otherCouple = UUID.randomUUID()
        val allowedCouple = UUID.randomUUID()
        val token = jwtService.issueAccessToken(userId, "a@myworld.test")

        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(otherCouple, userId, "ACTIVE"))
            .thenReturn(null)
        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(allowedCouple, userId, "ACTIVE"))
            .thenReturn(CoupleMemberEntity(CoupleMemberId(allowedCouple, userId), "CREATOR"))

        val connectAccessor = StompHeaderAccessor.create(StompCommand.CONNECT).apply {
            setNativeHeader(HttpHeaders.AUTHORIZATION, "Bearer $token")
            setLeaveMutable(true)
        }
        val connectMsg = MessageBuilder.createMessage(ByteArray(0), connectAccessor.messageHeaders)
        interceptor.preSend(connectMsg, channel)

        val userPrincipal = connectAccessor.user!!

        val badSubAccessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE).apply {
            destination = "/topic/couples.$otherCouple"
            user = userPrincipal
        }
        assertThrows(ForbiddenException::class.java) {
            interceptor.preSend(MessageBuilder.createMessage(ByteArray(0), badSubAccessor.messageHeaders), channel)
        }

        val goodSubAccessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE).apply {
            destination = "/topic/couples.$allowedCouple"
            user = userPrincipal
        }
        interceptor.preSend(MessageBuilder.createMessage(ByteArray(0), goodSubAccessor.messageHeaders), channel)
    }
}

package com.myworld.calling

import com.myworld.couple.CoupleAuthorizationService
import com.myworld.couple.CoupleMemberRepository
import com.myworld.couple.CoupleSpaceRepository
import com.myworld.identity.UserRepository
import com.myworld.notifications.NotificationService
import com.myworld.realtime.RealtimeEventPublisher
import com.myworld.shared.BadRequestException
import com.myworld.shared.ConflictException
import com.myworld.shared.ForbiddenException
import com.myworld.shared.NotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.util.UUID

data class CallSessionDto(
    val id: UUID,
    val coupleId: UUID,
    val callerId: UUID,
    val calleeId: UUID,
    val callType: String,
    val status: String,
    val startedAt: Instant,
    val answeredAt: Instant?,
    val endedAt: Instant?,
    val endReason: String?,
)

data class CallSessionJoinResponse(
    val session: CallSessionDto,
    val iceServers: List<IceServerDto>,
)

data class CallSignalBroadcast(
    val callId: UUID,
    val fromUserId: UUID,
    val signalType: String,
    val callType: String,
    val payload: String? = null,
)

@Service
class CallService(
    private val callRepository: CallSessionRepository,
    private val coupleSpaceRepository: CoupleSpaceRepository,
    private val coupleMemberRepository: CoupleMemberRepository,
    private val userRepository: UserRepository,
    private val coupleAuthorizationService: CoupleAuthorizationService,
    private val turnCredentialService: TurnCredentialService,
    private val realtimeEventPublisher: RealtimeEventPublisher,
    private val notificationService: NotificationService,
    private val clock: Clock,
) {

    @Transactional
    fun startCall(userId: UUID, coupleId: UUID, callTypeRaw: String): CallSessionJoinResponse {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val callType = callTypeRaw.uppercase().trim()
        if (callType != "AUDIO" && callType != "VIDEO") {
            throw BadRequestException("INVALID_CALL_TYPE", "Call type must be AUDIO or VIDEO")
        }

        val space = coupleSpaceRepository.findByIdForUpdate(coupleId)
            ?: throw NotFoundException("COUPLE_NOT_FOUND", "Couple space not found")
        if (space.status != "ACTIVE") {
            throw ConflictException("COUPLE_NOT_ACTIVE", "Calling requires an active linked couple space")
        }

        val activeExisting = callRepository.findFirstByCoupleIdAndStatusIn(coupleId, listOf("RINGING", "ACTIVE"))
        if (activeExisting != null) {
            throw ConflictException("CALL_ALREADY_ACTIVE", "A call is already in progress")
        }

        val partner = coupleMemberRepository
            .findAllByIdCoupleIdAndMembershipStatus(coupleId, "ACTIVE")
            .firstOrNull { it.id.userId != userId }
            ?: throw ConflictException("PARTNER_NOT_FOUND", "Partner is not available")

        val now = clock.instant()
        val saved = callRepository.save(
            CallSessionEntity(
                id = UUID.randomUUID(),
                coupleId = coupleId,
                callerId = userId,
                calleeId = partner.id.userId,
                callType = callType,
                status = "RINGING",
                startedAt = now,
                createdAt = now,
            ),
        )

        realtimeEventPublisher.publishToCouple(
            coupleId = coupleId,
            eventType = "CALL_SIGNAL",
            payload = CallSignalBroadcast(
                callId = saved.id,
                fromUserId = userId,
                signalType = "RING",
                callType = callType,
            ),
        )

        val callerName = userRepository.findById(userId).map { it.displayName }.orElse("Partner")
        notificationService.notifyIncomingCall(
            recipientUserId = partner.id.userId,
            coupleId = coupleId,
            callId = saved.id,
            callerDisplayName = callerName,
            callType = callType,
        )

        return CallSessionJoinResponse(
            session = saved.toDto(),
            iceServers = turnCredentialService.mintIceServers(userId),
        )
    }

    @Transactional
    fun answerCall(userId: UUID, coupleId: UUID, callId: UUID): CallSessionJoinResponse {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val session = requireCoupleCall(coupleId, callId)
        if (session.calleeId != userId) {
            throw ForbiddenException("ONLY_CALLEE_CAN_ANSWER", "Only the recipient can answer an incoming call")
        }
        if (session.status != "RINGING") {
            throw ConflictException("CALL_NOT_RINGING", "Call is no longer ringing (${session.status})")
        }
        val now = clock.instant()
        session.status = "ACTIVE"
        session.answeredAt = now
        val saved = callRepository.save(session)

        realtimeEventPublisher.publishToCouple(
            coupleId = coupleId,
            eventType = "CALL_SIGNAL",
            payload = CallSignalBroadcast(
                callId = saved.id,
                fromUserId = userId,
                signalType = "ACCEPT",
                callType = saved.callType,
            ),
        )
        return CallSessionJoinResponse(
            session = saved.toDto(),
            iceServers = turnCredentialService.mintIceServers(userId),
        )
    }

    @Transactional
    fun rejectCall(userId: UUID, coupleId: UUID, callId: UUID): CallSessionDto {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val session = requireCoupleCall(coupleId, callId)
        if (session.calleeId != userId) {
            throw ForbiddenException("ONLY_CALLEE_CAN_REJECT", "Only the recipient can reject a ringing call")
        }
        if (session.status != "RINGING") {
            throw ConflictException("CALL_NOT_RINGING", "Call is already ${session.status}")
        }
        val now = clock.instant()
        session.status = "REJECTED"
        session.endedAt = now
        session.endReason = "DECLINED"
        val saved = callRepository.save(session)

        realtimeEventPublisher.publishToCouple(
            coupleId = coupleId,
            eventType = "CALL_SIGNAL",
            payload = CallSignalBroadcast(
                callId = saved.id,
                fromUserId = userId,
                signalType = "REJECT",
                callType = saved.callType,
            ),
        )
        return saved.toDto()
    }

    @Transactional
    fun endCall(userId: UUID, coupleId: UUID, callId: UUID, reason: String?): CallSessionDto {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val session = requireCoupleCall(coupleId, callId)
        if (session.status in setOf("ENDED", "REJECTED", "MISSED")) {
            return session.toDto()
        }
        val now = clock.instant()
        val wasRinging = session.status == "RINGING"
        session.status = if (wasRinging) "MISSED" else "ENDED"
        session.endedAt = now
        session.endReason = reason?.take(48) ?: if (wasRinging) "CANCELLED" else "HANGUP"
        val saved = callRepository.save(session)

        realtimeEventPublisher.publishToCouple(
            coupleId = coupleId,
            eventType = "CALL_SIGNAL",
            payload = CallSignalBroadcast(
                callId = saved.id,
                fromUserId = userId,
                signalType = "END",
                callType = saved.callType,
            ),
        )
        return saved.toDto()
    }

    @Transactional(readOnly = true)
    fun relaySignal(
        userId: UUID,
        coupleId: UUID,
        callId: UUID,
        signalTypeRaw: String,
        payload: String?,
    ) {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val session = requireCoupleCall(coupleId, callId)
        if (session.status !in setOf("RINGING", "ACTIVE")) {
            throw ConflictException("CALL_NOT_LIVE", "Cannot relay signal for finished call")
        }
        val signalType = signalTypeRaw.uppercase().trim()
        if (signalType !in setOf("OFFER", "ANSWER", "ICE", "MEDIA_STATE")) {
            throw BadRequestException("INVALID_SIGNAL_TYPE", "Unsupported call signal type")
        }
        realtimeEventPublisher.publishToCouple(
            coupleId = coupleId,
            eventType = "CALL_SIGNAL",
            payload = CallSignalBroadcast(
                callId = session.id,
                fromUserId = userId,
                signalType = signalType,
                callType = session.callType,
                payload = payload,
            ),
        )
    }

    @Transactional(readOnly = true)
    fun getActiveCall(userId: UUID, coupleId: UUID): CallSessionJoinResponse? {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val session = callRepository.findFirstByCoupleIdAndStatusIn(coupleId, listOf("RINGING", "ACTIVE"))
            ?: return null
        return CallSessionJoinResponse(
            session = session.toDto(),
            iceServers = turnCredentialService.mintIceServers(userId),
        )
    }

    private fun requireCoupleCall(coupleId: UUID, callId: UUID): CallSessionEntity {
        val session = callRepository.findById(callId)
            .orElseThrow { NotFoundException("CALL_NOT_FOUND", "Call session not found") }
        if (session.coupleId != coupleId) {
            throw ForbiddenException("FORBIDDEN", "Call does not belong to this couple space")
        }
        return session
    }

    private fun CallSessionEntity.toDto() = CallSessionDto(
        id = id,
        coupleId = coupleId,
        callerId = callerId,
        calleeId = calleeId,
        callType = callType,
        status = status,
        startedAt = startedAt,
        answeredAt = answeredAt,
        endedAt = endedAt,
        endReason = endReason,
    )
}

package com.myworld.calling

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "call_sessions")
class CallSessionEntity(
    @Id
    val id: UUID,
    @Column(name = "couple_id", nullable = false)
    val coupleId: UUID,
    @Column(name = "caller_id", nullable = false)
    val callerId: UUID,
    @Column(name = "callee_id", nullable = false)
    val calleeId: UUID,
    @Column(name = "call_type", nullable = false, length = 16)
    val callType: String,
    @Column(name = "status", nullable = false, length = 24)
    var status: String = "RINGING",
    @Column(name = "started_at", nullable = false)
    val startedAt: Instant = Instant.now(),
    @Column(name = "answered_at")
    var answeredAt: Instant? = null,
    @Column(name = "ended_at")
    var endedAt: Instant? = null,
    @Column(name = "end_reason", length = 48)
    var endReason: String? = null,
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
)

interface CallSessionRepository : JpaRepository<CallSessionEntity, UUID> {
    fun findFirstByCoupleIdAndStatusIn(coupleId: UUID, statuses: Collection<String>): CallSessionEntity?
    fun findTop20ByCoupleIdOrderByCreatedAtDesc(coupleId: UUID): List<CallSessionEntity>
}

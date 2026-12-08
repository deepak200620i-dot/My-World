package com.myworld.calendar

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

enum class RecurrenceRule {
    NONE,
    ANNUAL,
    MONTHLY,
}

enum class VirtualDateActivityType {
    CONVERSATION_PROMPTS,
    QUESTION_GAME,
    DRAWING_TOGETHER,
    SHARED_QUIZ,
    PLANNED_CALL,
    DATE_CHECKLIST,
}

enum class VirtualDateStatus {
    PLANNED,
    ACTIVE,
    COMPLETED,
    CANCELLED,
}

@Entity
@Table(name = "calendar_events")
class CalendarEventEntity(
    @Id
    val id: UUID,
    @Column(name = "couple_id", nullable = false)
    val coupleId: UUID,
    @Column(name = "creator_id", nullable = false)
    val creatorId: UUID,
    @Column(name = "updated_by")
    var updatedBy: UUID? = null,
    @Column(nullable = false, length = 120)
    var title: String,
    @Column(columnDefinition = "TEXT")
    var description: String? = null,
    @Column(name = "all_day", nullable = false)
    var allDay: Boolean = false,
    @Column(name = "local_date")
    var localDate: LocalDate? = null,
    @Column(name = "start_at")
    var startAt: Instant? = null,
    @Column(name = "end_at")
    var endAt: Instant? = null,
    @Column(name = "recurrence_rule", length = 64)
    var recurrenceRule: String? = null,
    @Column(name = "reminder_minutes_before")
    var reminderMinutesBefore: Int? = null,
    @Column(nullable = false)
    var version: Long = 0,
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now(),
)

@Entity
@Table(name = "virtual_dates")
class VirtualDateEntity(
    @Id
    val id: UUID,
    @Column(name = "couple_id", nullable = false)
    val coupleId: UUID,
    @Column(name = "creator_id", nullable = false)
    val creatorId: UUID,
    @Column(name = "updated_by")
    var updatedBy: UUID? = null,
    @Column(nullable = false, length = 120)
    var title: String,
    @Column(name = "scheduled_at", nullable = false)
    var scheduledAt: Instant,
    @Column(name = "activity_type", nullable = false, length = 32)
    var activityType: String,
    @Column(columnDefinition = "TEXT")
    var description: String? = null,
    @Column(nullable = false, length = 24)
    var status: String = VirtualDateStatus.PLANNED.name,
    @Column(name = "checklist_json", columnDefinition = "TEXT")
    var checklistJson: String? = null,
    @Column(name = "completed_at")
    var completedAt: Instant? = null,
    @Column(nullable = false)
    var version: Long = 0,
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now(),
)

interface CalendarEventRepository : JpaRepository<CalendarEventEntity, UUID> {
    fun findAllByCoupleIdOrderByCreatedAtDesc(coupleId: UUID): List<CalendarEventEntity>
    fun findByIdAndCoupleId(id: UUID, coupleId: UUID): CalendarEventEntity?
}

interface VirtualDateRepository : JpaRepository<VirtualDateEntity, UUID> {
    fun findAllByCoupleIdOrderByScheduledAtDesc(coupleId: UUID): List<VirtualDateEntity>
    fun findByIdAndCoupleId(id: UUID, coupleId: UUID): VirtualDateEntity?
}

data class CalendarEventDto(
    val id: UUID,
    val coupleId: UUID,
    val creatorId: UUID,
    val updatedBy: UUID?,
    val title: String,
    val description: String?,
    val allDay: Boolean,
    val localDate: LocalDate?,
    val startAt: Instant?,
    val endAt: Instant?,
    val recurrenceRule: String,
    val reminderMinutesBefore: Int?,
    val nextOccurrenceDate: LocalDate?,
    val nextOccurrenceAt: Instant?,
    val version: Long,
    val createdAt: Instant,
    val updatedAt: Instant,
)

data class ChecklistItemDto(
    val id: String,
    val label: String,
    val checked: Boolean = false,
)

data class VirtualDateDto(
    val id: UUID,
    val coupleId: UUID,
    val creatorId: UUID,
    val updatedBy: UUID?,
    val title: String,
    val scheduledAt: Instant,
    val activityType: String,
    val description: String?,
    val status: String,
    val checklistItems: List<ChecklistItemDto>,
    val completedAt: Instant?,
    val version: Long,
    val createdAt: Instant,
    val updatedAt: Instant,
)

data class ActivityPromptDto(
    val id: String,
    val prompt: String,
    val followUp: String? = null,
    val options: List<String> = emptyList(),
)

data class ActivityDeckDto(
    val activityType: String,
    val title: String,
    val subtitle: String,
    val items: List<ActivityPromptDto>,
)

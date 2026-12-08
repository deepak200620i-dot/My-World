package com.myworld.calendar

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import com.myworld.couple.CoupleAuthorizationService
import com.myworld.couple.CoupleMemberRepository
import com.myworld.couple.CoupleSpaceRepository
import com.myworld.identity.UserRepository
import com.myworld.notifications.NotificationService
import com.myworld.realtime.RealtimeEventPublisher
import com.myworld.shared.BadRequestException
import com.myworld.shared.ConflictException
import com.myworld.shared.NotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.util.UUID

@Service
class VirtualDateService(
    private val virtualDateRepository: VirtualDateRepository,
    private val coupleSpaceRepository: CoupleSpaceRepository,
    private val coupleMemberRepository: CoupleMemberRepository,
    private val userRepository: UserRepository,
    private val coupleAuthorizationService: CoupleAuthorizationService,
    private val realtimeEventPublisher: RealtimeEventPublisher,
    private val notificationService: NotificationService,
    private val objectMapper: ObjectMapper,
    private val clock: Clock,
) {

    @Transactional(readOnly = true)
    fun listDates(userId: UUID, coupleId: UUID): List<VirtualDateDto> {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        return virtualDateRepository.findAllByCoupleIdOrderByScheduledAtDesc(coupleId)
            .map { it.toDto() }
    }

    @Transactional
    fun createDate(
        userId: UUID,
        coupleId: UUID,
        titleRaw: String,
        scheduledAt: Instant,
        activityTypeRaw: String,
        descriptionRaw: String?,
        checklistItems: List<ChecklistItemDto>?,
    ): VirtualDateDto {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        requireActiveCouple(coupleId)

        val title = normalizeTitle(titleRaw)
        val activityType = parseActivityType(activityTypeRaw)
        val description = descriptionRaw?.trim()?.takeIf { it.isNotEmpty() }
        if (description != null && description.length > 2000) {
            throw BadRequestException("INVALID_DESCRIPTION", "Description cannot exceed 2000 characters")
        }
        val normalizedChecklist = normalizeChecklist(checklistItems, activityType)
        val now = clock.instant()

        val entity = virtualDateRepository.save(
            VirtualDateEntity(
                id = UUID.randomUUID(),
                coupleId = coupleId,
                creatorId = userId,
                updatedBy = userId,
                title = title,
                scheduledAt = scheduledAt,
                activityType = activityType.name,
                description = description,
                status = VirtualDateStatus.PLANNED.name,
                checklistJson = encodeChecklist(normalizedChecklist),
                completedAt = null,
                version = 1L,
                createdAt = now,
                updatedAt = now,
            ),
        )

        val dto = entity.toDto()
        publishVirtualDateEvent(coupleId, "CREATED", dto)
        notifyPartner(userId, coupleId, "virtual date", dto.title, dto.id)
        return dto
    }

    @Transactional
    fun updateDate(
        userId: UUID,
        coupleId: UUID,
        dateId: UUID,
        expectedVersion: Long,
        titleRaw: String?,
        scheduledAt: Instant?,
        activityTypeRaw: String?,
        descriptionRaw: String?,
        checklistItems: List<ChecklistItemDto>?,
    ): VirtualDateDto {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        requireActiveCouple(coupleId)

        val entity = virtualDateRepository.findByIdAndCoupleId(dateId, coupleId)
            ?: throw NotFoundException("VIRTUAL_DATE_NOT_FOUND", "Virtual date not found")
        if (entity.version != expectedVersion) {
            throw ConflictException(
                "VERSION_CONFLICT",
                "Virtual date was updated elsewhere (current version: ${entity.version})",
            )
        }

        titleRaw?.let { entity.title = normalizeTitle(it) }
        scheduledAt?.let { entity.scheduledAt = it }
        activityTypeRaw?.let { entity.activityType = parseActivityType(it).name }
        if (descriptionRaw != null) {
            val cleaned = descriptionRaw.trim().takeIf { it.isNotEmpty() }
            if (cleaned != null && cleaned.length > 2000) {
                throw BadRequestException("INVALID_DESCRIPTION", "Description cannot exceed 2000 characters")
            }
            entity.description = cleaned
        }
        if (checklistItems != null) {
            entity.checklistJson = encodeChecklist(validateChecklist(checklistItems))
        }

        entity.updatedBy = userId
        entity.version += 1L
        entity.updatedAt = clock.instant()

        val saved = virtualDateRepository.save(entity)
        val dto = saved.toDto()
        publishVirtualDateEvent(coupleId, "UPDATED", dto)
        return dto
    }

    @Transactional
    fun transitionStatus(
        userId: UUID,
        coupleId: UUID,
        dateId: UUID,
        targetStatus: VirtualDateStatus,
    ): VirtualDateDto {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        requireActiveCouple(coupleId)

        val entity = virtualDateRepository.findByIdAndCoupleId(dateId, coupleId)
            ?: throw NotFoundException("VIRTUAL_DATE_NOT_FOUND", "Virtual date not found")

        val currentStatus = runCatching { VirtualDateStatus.valueOf(entity.status) }
            .getOrDefault(VirtualDateStatus.PLANNED)
        validateTransition(currentStatus, targetStatus)

        val now = clock.instant()
        entity.status = targetStatus.name
        if (targetStatus == VirtualDateStatus.COMPLETED) {
            entity.completedAt = now
        }
        entity.updatedBy = userId
        entity.version += 1L
        entity.updatedAt = now

        val saved = virtualDateRepository.save(entity)
        val dto = saved.toDto()
        publishVirtualDateEvent(coupleId, targetStatus.name, dto)
        if (targetStatus == VirtualDateStatus.ACTIVE) {
            notifyPartner(userId, coupleId, "started date", dto.title, dto.id)
        }
        return dto
    }

    @Transactional
    fun deleteDate(userId: UUID, coupleId: UUID, dateId: UUID) {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        requireActiveCouple(coupleId)

        val entity = virtualDateRepository.findByIdAndCoupleId(dateId, coupleId)
            ?: throw NotFoundException("VIRTUAL_DATE_NOT_FOUND", "Virtual date not found")
        virtualDateRepository.delete(entity)
        realtimeEventPublisher.publishToCouple(
            coupleId = coupleId,
            eventType = "VIRTUAL_DATE_CHANGED",
            payload = mapOf(
                "action" to "DELETED",
                "dateId" to dateId,
                "actorUserId" to userId,
            ),
        )
    }

    fun getActivityBank(): List<ActivityDeckDto> = CURATED_ACTIVITY_BANK

    private fun validateTransition(current: VirtualDateStatus, target: VirtualDateStatus) {
        val allowed = when (current) {
            VirtualDateStatus.PLANNED -> setOf(
                VirtualDateStatus.ACTIVE,
                VirtualDateStatus.COMPLETED,
                VirtualDateStatus.CANCELLED,
            )
            VirtualDateStatus.ACTIVE -> setOf(
                VirtualDateStatus.COMPLETED,
                VirtualDateStatus.CANCELLED,
            )
            VirtualDateStatus.COMPLETED -> emptySet()
            VirtualDateStatus.CANCELLED -> setOf(VirtualDateStatus.PLANNED)
        }
        if (target !in allowed) {
            throw ConflictException(
                "INVALID_DATE_TRANSITION",
                "Cannot transition virtual date from $current to $target",
            )
        }
    }

    private fun normalizeChecklist(
        items: List<ChecklistItemDto>?,
        activityType: VirtualDateActivityType,
    ): List<ChecklistItemDto> {
        if (!items.isNullOrEmpty()) return validateChecklist(items)
        if (activityType == VirtualDateActivityType.DATE_CHECKLIST) {
            return listOf(
                ChecklistItemDto("ck-1", "Pour your favorite warm or cold drink", false),
                ChecklistItemDto("ck-2", "Share one highlight from this week", false),
                ChecklistItemDto("ck-3", "Pick next weekend's mini adventure", false),
            )
        }
        return emptyList()
    }

    private fun validateChecklist(items: List<ChecklistItemDto>): List<ChecklistItemDto> {
        if (items.size > 30) {
            throw BadRequestException("CHECKLIST_TOO_LONG", "Checklist supports up to 30 items")
        }
        return items.mapIndexed { idx, item ->
            val label = item.label.trim()
            if (label.isEmpty() || label.length > 160) {
                throw BadRequestException("INVALID_CHECKLIST_ITEM", "Checklist item label must be 1..160 characters")
            }
            ChecklistItemDto(
                id = item.id.trim().ifEmpty { "item-${idx + 1}" },
                label = label,
                checked = item.checked,
            )
        }
    }

    private fun encodeChecklist(items: List<ChecklistItemDto>): String =
        objectMapper.writeValueAsString(items)

    private fun decodeChecklist(json: String?): List<ChecklistItemDto> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            objectMapper.readValue(json, object : TypeReference<List<ChecklistItemDto>>() {})
        }.getOrDefault(emptyList())
    }

    private fun VirtualDateEntity.toDto(): VirtualDateDto = VirtualDateDto(
        id = id,
        coupleId = coupleId,
        creatorId = creatorId,
        updatedBy = updatedBy,
        title = title,
        scheduledAt = scheduledAt,
        activityType = activityType,
        description = description,
        status = status,
        checklistItems = decodeChecklist(checklistJson),
        completedAt = completedAt,
        version = version,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    private fun normalizeTitle(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > 120) {
            throw BadRequestException("INVALID_TITLE", "Title must be between 1 and 120 characters")
        }
        return trimmed
    }

    private fun parseActivityType(raw: String): VirtualDateActivityType {
        return try {
            VirtualDateActivityType.valueOf(raw.trim().uppercase())
        } catch (_: Exception) {
            throw BadRequestException("INVALID_ACTIVITY_TYPE", "Unsupported virtual date activity type: $raw")
        }
    }

    private fun requireActiveCouple(coupleId: UUID) {
        val space = coupleSpaceRepository.findById(coupleId).orElse(null)
            ?: throw NotFoundException("COUPLE_NOT_FOUND", "Couple space not found")
        if (space.status != "ACTIVE") {
            throw ConflictException("COUPLE_NOT_ACTIVE", "Virtual dates require an active linked couple space")
        }
    }

    private fun publishVirtualDateEvent(coupleId: UUID, action: String, dto: VirtualDateDto) {
        realtimeEventPublisher.publishToCouple(
            coupleId = coupleId,
            eventType = "VIRTUAL_DATE_CHANGED",
            payload = mapOf(
                "action" to action,
                "virtualDate" to dto,
            ),
        )
    }

    private fun notifyPartner(
        actorUserId: UUID,
        coupleId: UUID,
        kind: String,
        title: String,
        entityId: UUID,
    ) {
        val partner = coupleMemberRepository
            .findAllByIdCoupleIdAndMembershipStatus(coupleId, "ACTIVE")
            .firstOrNull { it.id.userId != actorUserId }
            ?: return
        val actorName = userRepository.findById(actorUserId).orElse(null)?.displayName ?: "Your partner"
        notificationService.notifyCalendarUpdate(
            recipientUserId = partner.id.userId,
            coupleId = coupleId,
            actorDisplayName = actorName,
            kind = kind,
            title = title,
            entityId = entityId,
        )
    }

    companion object {
        val CURATED_ACTIVITY_BANK: List<ActivityDeckDto> = listOf(
            ActivityDeckDto(
                activityType = VirtualDateActivityType.CONVERSATION_PROMPTS.name,
                title = "Deep & Cozy Prompts",
                subtitle = "Slow down and trade stories from past, present, and future.",
                items = listOf(
                    ActivityPromptDto(
                        id = "cp-1",
                        prompt = "What tiny moment from this month made you smile when you thought of us?",
                        followUp = "Why did that moment stick with you?",
                    ),
                    ActivityPromptDto(
                        id = "cp-2",
                        prompt = "If we woke up tomorrow with a completely free weekend and zero errands, how would we spend Saturday?",
                        followUp = "Morning, afternoon, and late-night pick!",
                    ),
                    ActivityPromptDto(
                        id = "cp-3",
                        prompt = "What is one quiet habit of mine you secretly appreciate?",
                    ),
                    ActivityPromptDto(
                        id = "cp-4",
                        prompt = "Where should our next mini getaway be, and what is the first food we try there?",
                    ),
                ),
            ),
            ActivityDeckDto(
                activityType = VirtualDateActivityType.QUESTION_GAME.name,
                title = "20 Questions for Two",
                subtitle = "Playful rapid-fire prompts to spark laughter and nostalgia.",
                items = listOf(
                    ActivityPromptDto(
                        id = "qg-1",
                        prompt = "Sunrise walk together or midnight stargazing?",
                        followUp = "Defend your choice in one sentence!",
                    ),
                    ActivityPromptDto(
                        id = "qg-2",
                        prompt = "If we cooked a 3-course dinner together tonight, who makes the dessert?",
                    ),
                    ActivityPromptDto(
                        id = "qg-3",
                        prompt = "What inside joke between us still cracks you up every time?",
                    ),
                    ActivityPromptDto(
                        id = "qg-4",
                        prompt = "Which season feels the most 'us' and why?",
                    ),
                ),
            ),
            ActivityDeckDto(
                activityType = VirtualDateActivityType.SHARED_QUIZ.name,
                title = "How Well Do We Know Us?",
                subtitle = "Guess each other's pick, then compare answers live or on a call.",
                items = listOf(
                    ActivityPromptDto(
                        id = "sq-1",
                        prompt = "Ideal cozy Sunday morning comfort drink?",
                        options = listOf("Fresh coffee", "Spiced chai / tea", "Hot cocoa", "Fresh juice"),
                    ),
                    ActivityPromptDto(
                        id = "sq-2",
                        prompt = "Best kind of surprise note to receive mid-day?",
                        options = listOf("Sweet voice note", "Silly selfie", "Love poem", "Planned dinner idea"),
                    ),
                    ActivityPromptDto(
                        id = "sq-3",
                        prompt = "Dream anniversary celebration vibe?",
                        options = listOf("Candlelit home-cooked meal", "Scenic road trip", "Botanical garden picnic", "Rooftop dinner"),
                    ),
                ),
            ),
            ActivityDeckDto(
                activityType = VirtualDateActivityType.DRAWING_TOGETHER.name,
                title = "Sketch & Guess Canvas",
                subtitle = "Doodle something heartfelt on the shared date scratchpad and screenshot or describe it!",
                items = listOf(
                    ActivityPromptDto("dr-1", "Sketch our dream cozy reading nook."),
                    ActivityPromptDto("dr-2", "Draw the favorite meal we ever shared."),
                    ActivityPromptDto("dr-3", "Design a custom couple crest in 60 seconds."),
                ),
            ),
            ActivityDeckDto(
                activityType = VirtualDateActivityType.DATE_CHECKLIST.name,
                title = "Intentional Date Checklist",
                subtitle = "Co-create small rituals to tick off together during your date.",
                items = listOf(
                    ActivityPromptDto("dc-1", "Set phones to Do Not Disturb except My World"),
                    ActivityPromptDto("dc-2", "Share one gratitude about your partner today"),
                    ActivityPromptDto("dc-3", "Add our next milestone to Love Calendar"),
                ),
            ),
            ActivityDeckDto(
                activityType = VirtualDateActivityType.PLANNED_CALL.name,
                title = "Planned Voice or Video Date",
                subtitle = "Schedule uninterrupted voice or video time; mic & camera turn on only when you choose Start Call.",
                items = listOf(
                    ActivityPromptDto("pc-1", "Open with 2 minutes of catching up with zero multitasking."),
                    ActivityPromptDto("pc-2", "Pick one question from the prompt deck before wrapping up."),
                ),
            ),
        )
    }
}

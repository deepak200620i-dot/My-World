package com.myworld.mood

import com.myworld.shared.AuthenticatedUser
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

data class UpdateMoodRequest(
    @field:NotBlank
    val moodCode: String,
    @field:Size(max = 160)
    val optionalText: String? = null,
    val expiryOption: String = "HOURS_8",
    val timezone: String = "UTC",
)

@RestController
@RequestMapping("/api/v1/couples/{coupleId}/mood")
class MoodController(
    private val moodService: MoodService,
) {

    @GetMapping
    fun getActiveMoods(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
    ): List<MoodStatusDto> = moodService.getActiveMoods(principal.userId, coupleId)

    @PutMapping
    fun upsertMood(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @Valid @RequestBody request: UpdateMoodRequest,
    ): MoodStatusDto = moodService.upsertMood(
        userId = principal.userId,
        coupleId = coupleId,
        moodCodeRaw = request.moodCode,
        optionalText = request.optionalText,
        expiryOptionRaw = request.expiryOption,
        timezoneId = request.timezone,
    )

    @DeleteMapping
    fun clearMood(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
    ): ResponseEntity<Void> {
        moodService.clearMood(principal.userId, coupleId)
        return ResponseEntity.noContent().build()
    }
}

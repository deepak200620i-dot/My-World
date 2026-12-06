package com.myworld.shared

import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Instant

data class SystemHealthResponse(
    val app: String,
    val status: String,
    val serverTimeUtc: Instant,
)

@RestController
@RequestMapping("/api/v1/system")
class SystemHealthController {

    @GetMapping("/health")
    fun health(): SystemHealthResponse = SystemHealthResponse(
        app = "My World",
        status = "UP",
        serverTimeUtc = Instant.now(),
    )
}

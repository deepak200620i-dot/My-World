package com.myworld.shared

import java.time.Instant

data class ApiError(
    val code: String,
    val message: String,
    val traceId: String,
    val timestamp: Instant = Instant.now(),
)

package com.myworld.shared

import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import java.util.UUID

@RestControllerAdvice
class GlobalExceptionHandler {

    @ExceptionHandler(DomainException::class)
    fun handleDomain(ex: DomainException): ResponseEntity<ApiError> {
        val status = when (ex) {
            is UnauthorizedException -> HttpStatus.UNAUTHORIZED
            is ForbiddenException -> HttpStatus.FORBIDDEN
            is NotFoundException -> HttpStatus.NOT_FOUND
            is ConflictException -> HttpStatus.CONFLICT
            is BadRequestException -> HttpStatus.BAD_REQUEST
            is RateLimitExceededException -> HttpStatus.TOO_MANY_REQUESTS
        }
        return ResponseEntity.status(status).body(
            ApiError(
                code = ex.code,
                message = ex.message,
                traceId = UUID.randomUUID().toString(),
            ),
        )
    }

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidation(ex: MethodArgumentNotValidException): ResponseEntity<ApiError> {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
            ApiError(
                code = "VALIDATION_ERROR",
                message = "Request validation failed",
                traceId = UUID.randomUUID().toString(),
            ),
        )
    }

    @ExceptionHandler(IllegalArgumentException::class)
    fun handleIllegalArgument(ex: IllegalArgumentException): ResponseEntity<ApiError> {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
            ApiError(
                code = "BAD_REQUEST",
                message = ex.message ?: "Invalid request",
                traceId = UUID.randomUUID().toString(),
            ),
        )
    }
}

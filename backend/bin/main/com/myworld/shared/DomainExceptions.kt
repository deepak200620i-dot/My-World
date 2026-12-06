package com.myworld.shared

import java.util.UUID

data class AuthenticatedUser(
    val userId: UUID,
    val email: String,
)

sealed class DomainException(
    val code: String,
    override val message: String,
) : RuntimeException(message)

class UnauthorizedException(
    code: String = "UNAUTHORIZED",
    message: String = "Authentication required",
) : DomainException(code, message)

class ForbiddenException(
    code: String = "FORBIDDEN",
    message: String = "You do not have permission to access this resource",
) : DomainException(code, message)

class NotFoundException(
    code: String = "NOT_FOUND",
    message: String = "Resource not found",
) : DomainException(code, message)

class ConflictException(
    code: String = "CONFLICT",
    message: String,
) : DomainException(code, message)

class BadRequestException(
    code: String = "BAD_REQUEST",
    message: String,
) : DomainException(code, message)

class RateLimitExceededException(
    code: String = "RATE_LIMITED",
    message: String = "Too many requests. Please try again shortly.",
) : DomainException(code, message)

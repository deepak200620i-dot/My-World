package com.myworld.shared

import com.myworld.config.AppAuthProperties
import com.myworld.config.JwtAuthenticationFilter
import com.myworld.config.SecurityConfig
import com.myworld.identity.JwtService
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@WebMvcTest(controllers = [SystemHealthController::class])
@Import(SecurityConfig::class, JwtAuthenticationFilter::class, SecurityHardeningTest.TestAuthBeans::class)
class SecurityHardeningTest {

    @TestConfiguration
    class TestAuthBeans {
        @Bean
        fun jwtService(): JwtService = JwtService(
            props = AppAuthProperties(jwtSecret = "test-only-signing-secret-must-be-at-least-32-bytes-long"),
            clock = Clock.systemUTC(),
        )
    }

    @Autowired
    lateinit var mockMvc: MockMvc

    @Test
    fun `responses enforce nosniff, deny framing, no-referrer, and no-store cache headers`() {
        mockMvc.perform(get("/api/v1/system/health"))
            .andExpect(status().isOk)
            .andExpect(header().string("X-Content-Type-Options", "nosniff"))
            .andExpect(header().string("X-Frame-Options", "DENY"))
            .andExpect(header().string("Referrer-Policy", "no-referrer"))
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, org.hamcrest.Matchers.containsString("no-store")))
    }

    @Test
    fun `tampered or malformed bearer JWT returns 401 INVALID_TOKEN`() {
        mockMvc.perform(
            get("/api/v1/couples/current")
                .header(HttpHeaders.AUTHORIZATION, "Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJmYWtlIn0.bad_sig"),
        )
            .andExpect(status().isUnauthorized)
            .andExpect(jsonPath("$.code").value("INVALID_TOKEN"))
    }

    @Test
    fun `rate limiter enforces burst threshold`() {
        val limiter = RateLimiter(Clock.fixed(Instant.parse("2026-12-08T12:00:00Z"), ZoneOffset.UTC))
        assertDoesNotThrow { limiter.checkAllowed("auth:user-1", maxRequests = 2, windowSeconds = 60) }
        assertDoesNotThrow { limiter.checkAllowed("auth:user-1", maxRequests = 2, windowSeconds = 60) }
        assertThrows(RateLimitExceededException::class.java) {
            limiter.checkAllowed("auth:user-1", maxRequests = 2, windowSeconds = 60)
        }
    }
}

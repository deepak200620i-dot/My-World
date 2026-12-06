package com.myworld.shared

import com.myworld.config.AppAuthProperties
import com.myworld.config.JwtAuthenticationFilter
import com.myworld.config.SecurityConfig
import com.myworld.identity.JwtService
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.time.Clock

@WebMvcTest(controllers = [SystemHealthController::class])
@Import(SecurityConfig::class, JwtAuthenticationFilter::class, SystemHealthControllerTest.TestAuthBeans::class)
class SystemHealthControllerTest {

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
    fun `public health endpoint returns UP`() {
        mockMvc.perform(get("/api/v1/system/health"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.app").value("My World"))
            .andExpect(jsonPath("$.status").value("UP"))
    }

    @Test
    fun `unauthenticated protected routes return 401 UNAUTHORIZED`() {
        mockMvc.perform(get("/api/v1/couples/unknown"))
            .andExpect(status().isUnauthorized)
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
    }
}

package com.myworld.shared

import com.myworld.config.SecurityConfig
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@WebMvcTest(controllers = [SystemHealthController::class])
@Import(SecurityConfig::class)
class SystemHealthControllerTest {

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
    fun `unauthenticated protected routes are rejected`() {
        mockMvc.perform(get("/api/v1/couples/unknown"))
            .andExpect(status().isForbidden)
    }
}

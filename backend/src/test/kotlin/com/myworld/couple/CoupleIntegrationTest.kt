package com.myworld.couple

import com.fasterxml.jackson.databind.ObjectMapper
import com.myworld.identity.GoogleTokenVerifier
import com.myworld.identity.VerifiedGoogleUser
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.mockito.kotlin.whenever
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers

@Tag("integration")
@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class CoupleIntegrationTest {

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:16-alpine")

        @DynamicPropertySource
        @JvmStatic
        fun registerProps(registry: DynamicPropertyRegistry) {
            registry.add("app.auth.jwt-secret") { "integration-test-signing-secret-at-least-32-bytes" }
            registry.add("app.auth.google-client-ids") { "test-client-id" }
        }
    }

    @Autowired
    lateinit var mockMvc: MockMvc

    @Autowired
    lateinit var objectMapper: ObjectMapper

    @MockitoBean
    lateinit var googleTokenVerifier: GoogleTokenVerifier

    @Test
    fun `two accounts link via single use invite and stranger gets 403`() {
        whenever(googleTokenVerifier.verify("tok-a"))
            .thenReturn(VerifiedGoogleUser("sub-a", "a@myworld.test", "Alice", null))
        whenever(googleTokenVerifier.verify("tok-b"))
            .thenReturn(VerifiedGoogleUser("sub-b", "b@myworld.test", "Bob", null))
        whenever(googleTokenVerifier.verify("tok-c"))
            .thenReturn(VerifiedGoogleUser("sub-c", "c@myworld.test", "Eve", null))

        val tokenA = signIn("tok-a")
        val tokenB = signIn("tok-b")
        val tokenC = signIn("tok-c")

        val coupleJson = mockMvc.perform(
            post("/api/v1/couples")
                .header(HttpHeaders.AUTHORIZATION, "Bearer $tokenA"),
        )
            .andExpect(status().isCreated)
            .andReturn().response.contentAsString
        val coupleId = objectMapper.readTree(coupleJson).get("id").asText()

        val inviteJson = mockMvc.perform(
            post("/api/v1/couples/$coupleId/invites")
                .header(HttpHeaders.AUTHORIZATION, "Bearer $tokenA"),
        )
            .andExpect(status().isCreated)
            .andReturn().response.contentAsString
        val inviteCode = objectMapper.readTree(inviteJson).get("inviteCode").asText()

        mockMvc.perform(
            post("/api/v1/couples/join")
                .header(HttpHeaders.AUTHORIZATION, "Bearer $tokenB")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"inviteCode":"$inviteCode"}"""),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value("ACTIVE"))
            .andExpect(jsonPath("$.members.length()").value(2))

        // Unauthorized third user cannot access the couple space
        mockMvc.perform(
            get("/api/v1/couples/$coupleId")
                .header(HttpHeaders.AUTHORIZATION, "Bearer $tokenC"),
        )
            .andExpect(status().isForbidden)
    }

    private fun signIn(idToken: String): String {
        val body = mockMvc.perform(
            post("/api/v1/auth/google")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"idToken":"$idToken","deviceId":"test-device"}"""),
        )
            .andExpect(status().isOk)
            .andReturn().response.contentAsString
        return objectMapper.readTree(body).get("accessToken").asText()
    }
}

package com.myworld.core.network

import com.myworld.core.model.CoupleStatus
import com.myworld.core.model.LoveClockThemeId
import com.myworld.core.model.MoodPreset
import com.myworld.core.model.SharedChatThemeId
import com.myworld.core.model.UpdateCoupleSettingsInput
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthNetworkingTest {

    private class FakeTokenStore(
        private var current: StoredAuthTokens?,
    ) : TokenStore {
        override fun read(): StoredAuthTokens? = current
        override fun write(tokens: StoredAuthTokens) { current = tokens }
        override fun clear() { current = null }
        override fun getOrCreateDeviceId(): String = "dev-1"
    }

    @Test
    fun `interceptor attaches bearer token to protected routes and skips auth routes`() {
        val store = FakeTokenStore(StoredAuthTokens("jwt-123", "ref-456", "dev-1"))
        var capturedAuthHeader: String? = null
        val client = OkHttpClient.Builder()
            .addInterceptor(AuthHeaderInterceptor(store))
            .addInterceptor { chain ->
                capturedAuthHeader = chain.request().header("Authorization")
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        client.newCall(Request.Builder().url("https://api.myworld.test/api/v1/auth/google").build()).execute()
        assertNull(capturedAuthHeader)

        client.newCall(Request.Builder().url("https://api.myworld.test/api/v1/couples/current").build()).execute()
        assertEquals("Bearer jwt-123", capturedAuthHeader)
    }

    @Test
    fun `couple space dto maps status and members cleanly`() {
        val dto = CoupleSpaceDto(
            id = "c-1",
            status = "ACTIVE",
            members = listOf(
                CoupleMemberDto(
                    userId = "u-1",
                    displayName = "Alice",
                    role = "CREATOR",
                    joinedAt = "2026-12-06T12:00:00Z",
                ),
            ),
        )
        val domain = dto.toDomain()
        assertEquals(CoupleStatus.ACTIVE, domain.status)
        assertEquals(1, domain.members.size)
        assertEquals("Alice", domain.members.single().displayName)
    }

    @Test
    fun `settings input and mood dto map cleanly`() {
        val req = UpdateCoupleSettingsRequestDto.fromInput(
            UpdateCoupleSettingsInput(
                expectedVersion = 2L,
                loveClockThemeId = LoveClockThemeId.STARLIGHT,
                sharedThemeId = SharedChatThemeId.SAGE_GARDEN,
                memberNicknames = mapOf("u-2" to "Honey"),
            ),
        )
        assertEquals(2L, req.expectedVersion)
        assertEquals("starlight", req.loveClockThemeId)
        assertEquals("sage_garden", req.sharedThemeId)
        assertEquals("Honey", req.memberNicknames?.get("u-2"))

        val mood = MoodStatusDto(
            userId = "u-2",
            moodCode = "MISSING_YOU",
            optionalText = "Always",
            expiresAt = null,
            updatedAt = "2026-12-06T12:00:00Z",
        ).toDomain()
        assertEquals(MoodPreset.MISSING_YOU, mood.mood)
        assertEquals("Always", mood.optionalText)

        val msgDto = ChatMessageDto(
            id = "m-1",
            coupleId = "c-1",
            senderId = "u-1",
            clientMessageId = "cm-1",
            serverSequence = 7L,
            messageType = "TEXT",
            body = "Hi",
            createdAt = "2026-12-06T12:00:00Z",
        )
        assertEquals(7L, msgDto.serverSequence)
        assertEquals("TEXT", msgDto.messageType)
    }
}

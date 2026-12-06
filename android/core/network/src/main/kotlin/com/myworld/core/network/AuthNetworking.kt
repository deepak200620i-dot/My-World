package com.myworld.core.network

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

class AuthHeaderInterceptor(
    private val tokenStore: TokenStore,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val path = original.url.encodedPath
        if (path.endsWith("/api/v1/auth/google") || path.endsWith("/api/v1/auth/refresh")) {
            return chain.proceed(original)
        }
        val accessToken = tokenStore.read()?.accessToken
        val request = if (!accessToken.isNullOrBlank()) {
            original.newBuilder()
                .header("Authorization", "Bearer $accessToken")
                .build()
        } else {
            original
        }
        return chain.proceed(request)
    }
}

/**
 * Synchronized 401 Authenticator that rotates the refresh token once and updates TokenStore.
 * Clears tokens if refresh fails or token reuse is detected.
 */
@Singleton
class TokenRefreshAuthenticator @Inject constructor(
    private val tokenStore: TokenStore,
    private val endpointConfig: BackendEndpointConfig,
    private val json: Json,
    private val rawOkHttpProvider: Provider<OkHttpClient>,
) : Authenticator {

    @Volatile
    var onSessionExpired: (() -> Unit)? = null

    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        if (responseCount(response) >= 2) return null
        val path = response.request.url.encodedPath
        if (path.endsWith("/api/v1/auth/google") || path.endsWith("/api/v1/auth/refresh")) {
            return null
        }

        synchronized(lock) {
            val currentTokens = tokenStore.read() ?: return null
            val requestAuth = response.request.header("Authorization")
            if (requestAuth != null && requestAuth != "Bearer ${currentTokens.accessToken}") {
                // Another concurrent request already refreshed the token.
                return response.request.newBuilder()
                    .header("Authorization", "Bearer ${currentTokens.accessToken}")
                    .build()
            }

            val payload = json.encodeToString(RefreshTokenRequestDto(currentTokens.refreshToken))
            val refreshRequest = Request.Builder()
                .url("${endpointConfig.apiBaseUrl.trimEnd('/')}/api/v1/auth/refresh")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()

            val refreshResponse = runCatching {
                rawOkHttpProvider.get().newCall(refreshRequest).execute()
            }.getOrNull() ?: return null

            refreshResponse.use { resp ->
                if (!resp.isSuccessful) {
                    if (resp.code == 401 || resp.code == 403) {
                        tokenStore.clear()
                        onSessionExpired?.invoke()
                    }
                    return null
                }
                val body = resp.body?.string() ?: return null
                val refreshed = runCatching {
                    json.decodeFromString<AuthTokensResponseDto>(body)
                }.getOrNull() ?: return null

                tokenStore.write(
                    StoredAuthTokens(
                        accessToken = refreshed.accessToken,
                        refreshToken = refreshed.refreshToken,
                        deviceId = currentTokens.deviceId,
                    ),
                )
                return response.request.newBuilder()
                    .header("Authorization", "Bearer ${refreshed.accessToken}")
                    .build()
            }
        }
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}

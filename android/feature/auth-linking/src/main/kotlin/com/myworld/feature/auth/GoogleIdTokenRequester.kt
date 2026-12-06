package com.myworld.feature.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.myworld.core.network.BackendEndpointConfig
import javax.inject.Inject

/**
 * Wraps Android Credential Manager to obtain a Google ID token for backend verification.
 */
class GoogleIdTokenRequester @Inject constructor(
    private val endpointConfig: BackendEndpointConfig,
) {
    suspend fun requestIdToken(activityContext: Context): Result<String> {
        val clientId = endpointConfig.googleWebClientId.trim()
        if (clientId.isEmpty()) {
            return Result.failure(
                IllegalStateException(
                    "Google Web Client ID is not configured yet. Set MYWORLD_GOOGLE_WEB_CLIENT_ID in android/local.properties.",
                ),
            )
        }

        return runCatching {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(false)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val credentialManager = CredentialManager.create(activityContext)
            val result = credentialManager.getCredential(
                request = request,
                context = activityContext,
            )
            val googleCred = GoogleIdTokenCredential.createFrom(result.credential.data)
            googleCred.idToken
        }
    }
}

package com.mediaflow.data.drive

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.api.services.drive.DriveScopes
import com.mediaflow.BuildConfig
import com.mediaflow.core.security.TokenManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DriveAuthManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tokenManager: TokenManager,
) {
    /**
     * Sign-In en dos pasos (ADR-006):
     * 1. Credential Manager → identidad (idToken)
     * 2. Authorization client → acceso Drive (accessToken)
     */
    suspend fun signIn() {
        val idToken = stepOneIdentity()
        tokenManager.saveIdToken(idToken)

        val accessToken = stepTwoAuthorizeDrive()
        tokenManager.saveAccessToken(accessToken)
    }

    suspend fun signOut() {
        tokenManager.clearAll()
    }

    fun isSignedIn(): Boolean = tokenManager.isSignedIn()

    // ── Paso 1: identidad ────────────────────────────────────────────────────

    private suspend fun stepOneIdentity(): String {
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        val result = CredentialManager.create(context).getCredential(context, request)
        val credential = GoogleIdTokenCredential.createFrom(result.credential.data)
        return credential.idToken
    }

    // ── Paso 2: autorización Drive ───────────────────────────────────────────

    private suspend fun stepTwoAuthorizeDrive(): String {
        val authRequest = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DriveScopes.DRIVE_READONLY)))
            .build()

        val authResult = Identity.getAuthorizationClient(context)
            .authorize(authRequest)
            .await()

        return requireNotNull(authResult.accessToken) {
            "Drive authorization succeeded but accessToken is null"
        }
    }
}

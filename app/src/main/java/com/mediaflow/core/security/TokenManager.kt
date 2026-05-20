package com.mediaflow.core.security

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TokenManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "mediaflow_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun saveIdToken(token: String) = prefs.edit().putString(KEY_ID_TOKEN, token).apply()

    fun saveAccessToken(token: String) = prefs.edit().putString(KEY_ACCESS_TOKEN, token).apply()

    fun getIdToken(): String? = prefs.getString(KEY_ID_TOKEN, null)

    fun getAccessToken(): String? = prefs.getString(KEY_ACCESS_TOKEN, null)

    fun isSignedIn(): Boolean = getIdToken() != null && getAccessToken() != null

    fun clearAll() = prefs.edit().clear().apply()

    companion object {
        private const val KEY_ID_TOKEN = "google_id_token"
        private const val KEY_ACCESS_TOKEN = "drive_access_token"
    }
}

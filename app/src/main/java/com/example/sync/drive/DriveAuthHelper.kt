package com.example.sync.drive

import android.accounts.Account
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

sealed class DriveAuthState {
    data class Authorized(val accessToken: String, val emailHint: String) : DriveAuthState()
    data class NeedsConsent(val pendingIntent: PendingIntent, val emailHint: String) : DriveAuthState()
    data class Error(val message: String) : DriveAuthState()
}

object DriveAuthHelper {

    const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
    const val SCOPE_USERINFO_EMAIL = "https://www.googleapis.com/auth/userinfo.email"

    private val driveScopes = listOf(
        Scope(SCOPE_DRIVE_FILE),
        Scope(SCOPE_USERINFO_EMAIL)
    )

    fun getWebClientId(context: Context): String =
        context.getString(R.string.default_web_client_id)

    /**
     * Step 1: Prompts the user to pick a Google Account via Jetpack Credential Manager,
     * then requests OAuth 2.0 authorization for Drive (drive.file + userinfo.email).
     */
    suspend fun connectGoogleAccount(activity: Activity): DriveAuthState {
        return try {
            var emailHint = ""
            try {
                val credentialManager = CredentialManager.create(activity)
                val googleIdOption = GetSignInWithGoogleOption.Builder(getWebClientId(activity))
                    .build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()
                val response = credentialManager.getCredential(activity, request)
                val googleCred = GoogleIdTokenCredential.createFrom(response.credential.data)
                emailHint = googleCred.id
            } catch (e: GetCredentialCancellationException) {
                return DriveAuthState.Error("Google Sign-In cancelled")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Fall back to direct AuthorizationClient account chooser
            }

            requestDriveAuthorization(activity, emailHint)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DriveAuthState.Error(e.message ?: "Google Sign-In failed")
        }
    }

    suspend fun requestDriveAuthorization(
        context: Context,
        emailHint: String = ""
    ): DriveAuthState {
        return try {
            val builder = AuthorizationRequest.builder()
                .setRequestedScopes(driveScopes)
            if (emailHint.isNotBlank()) {
                builder.setAccount(Account(emailHint, "com.google"))
            }
            val result = Identity.getAuthorizationClient(context)
                .authorize(builder.build())
                .await()

            mapAuthorizationResult(result, emailHint)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DriveAuthState.Error(e.message ?: "Drive authorization failed")
        }
    }

    suspend fun authorizeSilently(context: Context, connectedEmail: String): Result<String> {
        return runCatching {
            val builder = AuthorizationRequest.builder()
                .setRequestedScopes(driveScopes)
            if (connectedEmail.isNotBlank()) {
                builder.setAccount(Account(connectedEmail, "com.google"))
            }
            val result = Identity.getAuthorizationClient(context)
                .authorize(builder.build())
                .await()

            if (result.hasResolution()) {
                throw SecurityException("Drive authorization consent expired. Please reconnect Google Drive.")
            }
            result.accessToken?.takeIf { it.isNotBlank() }
                ?: throw SecurityException("Unable to obtain Google Drive access token.")
        }
    }

    fun extractTokenFromConsentResult(activity: Activity, data: Intent?): Result<String> {
        return runCatching {
            val result = Identity.getAuthorizationClient(activity)
                .getAuthorizationResultFromIntent(data)
            result.accessToken?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Google Drive permission was not granted.")
        }
    }

    suspend fun clearSession(context: Context) {
        runCatching {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        }
    }

    private fun mapAuthorizationResult(
        result: AuthorizationResult,
        emailHint: String
    ): DriveAuthState {
        if (result.hasResolution()) {
            val pendingIntent = result.pendingIntent
                ?: return DriveAuthState.Error("Missing consent resolution intent.")
            return DriveAuthState.NeedsConsent(pendingIntent, emailHint)
        }
        val token = result.accessToken
        if (!token.isNullOrBlank()) {
            return DriveAuthState.Authorized(token, emailHint)
        }
        return DriveAuthState.Error("No Drive access token returned.")
    }
}

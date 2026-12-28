package com.example.familytracker.data.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.familytracker.BuildConfig
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.util.UUID

data class GoogleSignInToken(
    val idToken: String,
    val rawNonce: String,
    val displayName: String?,
    val photoUrl: String?
)

object GoogleSignInHelper {

    fun isGoogleOAuthConfigured(): Boolean = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    /**
     * Launches Android Credential Manager using Google's explicit "Sign in with Google"
     * account-picker flow (`GetSignInWithGoogleOption`), which reliably shows all Google
     * accounts on the device instead of passive One Tap.
     */
    suspend fun requestGoogleIdToken(activityContext: Context): Result<GoogleSignInToken> {
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (webClientId.isBlank()) {
            return Result.failure(
                IllegalStateException("GOOGLE_WEB_CLIENT_ID is not set in local.properties.")
            )
        }

        val rawNonce = UUID.randomUUID().toString()
        val hashedNonce = sha256Hex(rawNonce)

        val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(serverClientId = webClientId)
            .setNonce(hashedNonce)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInWithGoogleOption)
            .build()

        val credentialManager = CredentialManager.create(activityContext)

        return try {
            val response = credentialManager.getCredential(
                request = request,
                context = activityContext
            )
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                Result.success(
                    GoogleSignInToken(
                        idToken = googleCred.idToken,
                        rawNonce = rawNonce,
                        displayName = googleCred.displayName,
                        photoUrl = googleCred.profilePictureUri?.toString()
                    )
                )
            } else {
                Result.failure(IllegalStateException("Unexpected credential type returned."))
            }
        } catch (_: GetCredentialCancellationException) {
            Result.failure(IllegalStateException("Google sign-in was cancelled."))
        } catch (e: NoCredentialException) {
            val detail = e.errorMessage?.toString()?.takeIf { it.isNotBlank() }
                ?: e.message?.takeIf { it.isNotBlank() }
            Result.failure(
                IllegalStateException(
                    buildString {
                        append("Google account picker could not return a credential.")
                        if (detail != null) append(" ($detail)")
                        append(" Check that your email is added under Test Users in Google Cloud OAuth Consent Screen.")
                    }
                )
            )
        } catch (e: GetCredentialException) {
            Result.failure(
                IllegalStateException(e.errorMessage?.toString() ?: e.message ?: "Google sign-in failed.")
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}

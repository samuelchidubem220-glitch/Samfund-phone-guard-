package com.example.data.cloud

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val TAG = "GoogleAuthHelper"

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun FirebaseAuth.authSnapshotFlow(): Flow<CloudAuthSnapshot?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        val user = firebaseAuth.currentUser
        if (user != null) {
            trySend(
                CloudAuthSnapshot(
                    uid = user.uid,
                    displayName = user.displayName.orEmpty(),
                    email = user.email.orEmpty(),
                )
            )
        } else {
            trySend(null)
        }
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

sealed interface GoogleSignInResult {
    data class Success(val snapshot: CloudAuthSnapshot) : GoogleSignInResult
    data class Cancelled(val diagnosticMessage: String? = null) : GoogleSignInResult
    data class Error(val message: String) : GoogleSignInResult
}

class GoogleAuthHelper(
    private val context: Context,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) {
    private val appContext: Context = context.applicationContext

    private fun getCredentialManager(): CredentialManager? =
        runCatching { CredentialManager.create(appContext) }
            .onFailure { e -> Log.e(TAG, "CredentialManager initialization failed", e) }
            .getOrNull()

    private fun resolveWebClientId(): String? {
        return try {
            appContext.getString(R.string.default_web_client_id).trim().takeIf { it.isNotBlank() }
        } catch (e: Resources.NotFoundException) {
            Log.e(TAG, "default_web_client_id missing from generated resources (check app/google-services.json)", e)
            null
        } catch (e: Exception) {
            Log.e(TAG, "Failed reading default_web_client_id", e)
            null
        }
    }

    suspend fun attemptAutoSignIn(activityContext: Context): GoogleSignInResult {
        val currentUser = auth.currentUser
        if (currentUser != null) {
            return GoogleSignInResult.Success(
                CloudAuthSnapshot(
                    uid = currentUser.uid,
                    displayName = currentUser.displayName.orEmpty(),
                    email = currentUser.email.orEmpty(),
                )
            )
        }
        val activity = activityContext.findActivity() ?: return GoogleSignInResult.Cancelled()
        val clientId = resolveWebClientId() ?: return GoogleSignInResult.Cancelled()
        val credentialManager = getCredentialManager() ?: return GoogleSignInResult.Cancelled()

        return try {
            val option = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()
            val response = credentialManager.getCredential(activity, request)
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleId = GoogleIdTokenCredential.createFrom(credential.data)
                if (googleId.idToken.isBlank()) {
                    return GoogleSignInResult.Cancelled()
                }
                exchangeTokenWithFirebase(googleId.idToken)
            } else {
                GoogleSignInResult.Cancelled()
            }
        } catch (_: NoCredentialException) {
            GoogleSignInResult.Cancelled()
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Silent Google Sign-In cancelled or dismissed: ${e.message}", e)
            GoogleSignInResult.Cancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Silent auto sign-in unavailable: ${e.javaClass.simpleName}: ${e.message}")
            GoogleSignInResult.Cancelled()
        }
    }

    suspend fun signInWithGoogle(activityContext: Context): GoogleSignInResult {
        val activity = activityContext.findActivity()
            ?: return GoogleSignInResult.Error("Google Sign-In requires an active Android screen. Please reopen the app and try again.")
        val clientId = resolveWebClientId()
            ?: return GoogleSignInResult.Error(
                "Google Sign-In configuration is missing (default_web_client_id not found). Verify app/google-services.json includes an OAuth Web Client ID."
            )
        val credentialManager = getCredentialManager()
            ?: return GoogleSignInResult.Error(
                "Android Credential Manager is unavailable on this device. Update Google Play Services and try again."
            )

        return try {
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
            val response = credentialManager.getCredential(activity, request)
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleId = GoogleIdTokenCredential.createFrom(credential.data)
                if (googleId.idToken.isBlank()) {
                    return GoogleSignInResult.Error("Google Sign-In returned an empty ID token. Verify OAuth client configuration in Firebase.")
                }
                exchangeTokenWithFirebase(googleId.idToken)
            } else {
                Log.w(TAG, "Unexpected credential type: ${credential.type}")
                GoogleSignInResult.Error("Unexpected sign-in credential type (${credential.type}). Please try again.")
            }
        } catch (e: GetCredentialCancellationException) {
            val raw = e.errorMessage?.toString().orEmpty().ifBlank { e.message.orEmpty() }
            Log.w(TAG, "Google Sign-In cancelled or dismissed: $raw", e)
            val looksLikeConfigError = raw.contains("developer", ignoreCase = true) ||
                raw.contains("sha", ignoreCase = true) ||
                raw.contains("10:", ignoreCase = true) ||
                raw.contains("28444", ignoreCase = true) ||
                raw.contains("config", ignoreCase = true) ||
                raw.contains("not allowed", ignoreCase = true) ||
                raw.contains("cannot find a matching credential", ignoreCase = true)
            if (looksLikeConfigError) {
                GoogleSignInResult.Error(
                    "Google Sign-In was rejected by Google Play Services ($raw). Confirm this APK's SHA-1/SHA-256 certificate fingerprint and package com.samfundgadgets.phoneguard are registered in Firebase Console."
                )
            } else {
                GoogleSignInResult.Cancelled(
                    diagnosticMessage = if (raw.isNotBlank() && !raw.contains("cancel", ignoreCase = true)) {
                        "Google Sign-In did not complete: $raw"
                    } else {
                        null
                    }
                )
            }
        } catch (_: NoCredentialException) {
            GoogleSignInResult.Error(
                "No Google account available for sign-in on this device. Add a Google account in Android Settings and ensure this app's SHA-1 fingerprint is registered in Firebase."
            )
        } catch (e: GetCredentialProviderConfigurationException) {
            Log.e(TAG, "Credential provider configuration error", e)
            GoogleSignInResult.Error(
                "Google Sign-In provider is not configured on this device. Ensure Google Play Services is installed and up to date."
            )
        } catch (e: GetCredentialUnsupportedException) {
            Log.e(TAG, "Credential Manager unsupported", e)
            GoogleSignInResult.Error(
                "Google Sign-In via Credential Manager is not supported on this Android environment."
            )
        } catch (e: GetCredentialInterruptedException) {
            Log.w(TAG, "Credential Manager interrupted", e)
            GoogleSignInResult.Error(
                "Google Sign-In was interrupted before completing. Please try again."
            )
        } catch (e: GoogleIdTokenParsingException) {
            Log.e(TAG, "Google ID token parse failed", e)
            GoogleSignInResult.Error("Failed to verify the Google ID token returned by your account.")
        } catch (e: GetCredentialException) {
            val detail = e.errorMessage?.toString().orEmpty().ifBlank { e.message.orEmpty() }
            Log.e(TAG, "Credential Manager error: ${e.javaClass.simpleName}: $detail", e)
            GoogleSignInResult.Error(
                if (detail.isNotBlank()) {
                    "Google Sign-In could not complete: $detail"
                } else {
                    "Google Sign-In could not complete. Check Google Play Services, internet connection, and Firebase SHA-1 setup."
                }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            GoogleSignInResult.Error(e.localizedMessage ?: "Google Sign-In failed unexpectedly.")
        }
    }

    private suspend fun exchangeTokenWithFirebase(idToken: String): GoogleSignInResult {
        return try {
            val firebaseCredential = GoogleAuthProvider.getCredential(idToken, null)
            val result = auth.signInWithCredential(firebaseCredential).await()
            val user = result.user ?: auth.currentUser
                ?: return GoogleSignInResult.Error("Firebase sign-in succeeded without returning a user profile. Please try again.")

            // Attempt a non-fatal reload so displayName/email reflect the latest Google profile
            try {
                user.reload().await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Non-fatal Firebase user reload failed after sign-in: ${e.message}")
            }
            val freshUser = auth.currentUser ?: user
            GoogleSignInResult.Success(
                CloudAuthSnapshot(
                    uid = freshUser.uid,
                    displayName = freshUser.displayName.orEmpty(),
                    email = freshUser.email.orEmpty(),
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseNetworkException) {
            Log.e(TAG, "Network error during Firebase Google sign-in", e)
            GoogleSignInResult.Error("No internet connection while verifying your Google account with Firebase. Connect and retry.")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            Log.e(TAG, "Invalid Firebase credentials during Google sign-in", e)
            GoogleSignInResult.Error("Firebase rejected the Google Sign-In token. Verify the OAuth Web Client ID and SHA-1/SHA-256 fingerprints in Firebase Console.")
        } catch (e: FirebaseAuthInvalidUserException) {
            Log.e(TAG, "Firebase user disabled or deleted", e)
            GoogleSignInResult.Error("This Google account is disabled or unavailable in Firebase Authentication.")
        } catch (e: FirebaseAuthException) {
            Log.e(TAG, "Firebase auth exception (${e.errorCode})", e)
            val hint = when (e.errorCode) {
                "ERROR_OPERATION_NOT_ALLOWED" ->
                    "Google Sign-In provider is disabled in Firebase Console. Enable Authentication → Sign-in method → Google."
                "ERROR_INVALID_CREDENTIAL", "ERROR_INVALID_CUSTOM_TOKEN" ->
                    "Google credential mismatch. Confirm the Web Client ID and SHA-1 fingerprint match Firebase."
                else -> e.localizedMessage ?: "Firebase authentication error (${e.errorCode})."
            }
            GoogleSignInResult.Error(hint)
        } catch (e: Exception) {
            Log.e(TAG, "Firebase Google credential exchange failed", e)
            GoogleSignInResult.Error(e.localizedMessage ?: "Firebase authentication failed.")
        }
    }

    suspend fun signOut() {
        withContext(NonCancellable) {
            try {
                getCredentialManager()?.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed clearing credential state: ${e.message}")
            } finally {
                auth.signOut()
            }
        }
    }
}

/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.android

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import java.lang.ref.WeakReference
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.openforis.collectone.app.client.auth.AuthClient
import org.openforis.collectone.app.client.auth.AuthException
import org.openforis.collectone.app.client.auth.AuthenticatedCollectorProfile
import org.openforis.collectone.app.client.auth.firebaseAuthProfile

/**
 * The activity Google sign-in opens its account picker over. [MainActivity] attaches itself while
 * it exists; the reference is weak so the process-wide [FirebaseAndroidAuthClient] never keeps a
 * destroyed activity alive.
 */
internal object SignInHost {
  private var activity = WeakReference<Activity>(null)

  fun attach(host: Activity) {
    activity = WeakReference(host)
  }

  /** Detaches [host], unless a newer activity (after a configuration change) replaced it. */
  fun detach(host: Activity) {
    if (activity.get() === host) activity = WeakReference(null)
  }

  fun current(): Activity? = activity.get()
}

/**
 * The Android app's [AuthClient] when Google sign-in is configured: a default [FirebaseApp] (from
 * `FIREBASE_WEB_CONFIG` or `google-services.json`) and the OAuth web client ID
 * ([googleWebClientId]). Null otherwise, and the app then simulates sign-in as a sample user, which
 * only a user data service that doesn't require accounts accepts.
 */
internal fun firebaseAndroidAuthClientOrNull(context: Context): AuthClient? {
  val webClientId = googleWebClientId(context)
  if (webClientId.isEmpty() || FirebaseApp.getApps(context).isEmpty()) return null
  return FirebaseAndroidAuthClient(
    auth = FirebaseAuth.getInstance(),
    webClientId = webClientId,
    credentialManager = CredentialManager.create(context),
    signInActivity = SignInHost::current,
  )
}

/**
 * The OAuth web client ID Google ID tokens are issued for: `GOOGLE_WEB_CLIENT_ID` when the build
 * sets it, or else the web client of `google-services.json`, which the Google Services plugin
 * provides as the `default_web_client_id` string. Empty when the build has neither.
 */
// The string exists only in builds with a google-services.json, so it can't be referenced as R.
@SuppressLint("DiscouragedApi")
private fun googleWebClientId(context: Context): String {
  val configured = context.getString(R.string.google_web_client_id).trim()
  if (configured.isNotEmpty()) return configured
  val generated =
    context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
  return if (generated != 0) context.getString(generated).trim() else ""
}

/**
 * [AuthClient] backed by Firebase Authentication on Android: signs in with a Google account picked
 * in the system's Sign in with Google sheet (Credential Manager), exchanges its Google ID token
 * (issued for [webClientId]) for a Firebase session, which Firebase keeps between launches, and
 * returns the user's Firebase ID token, which the user data service verifies.
 *
 * Firebase and Credential Manager complete their calls on their own threads, and callers such as
 * the ViewModels run unconfined, continuing on whichever thread resumed them. Every call here
 * therefore runs on [mainDispatcher], so its caller continues on the main thread, where it may
 * navigate.
 */
internal class FirebaseAndroidAuthClient(
  private val auth: FirebaseAuth,
  private val webClientId: String,
  private val credentialManager: CredentialManager,
  private val signInActivity: () -> Activity?,
  private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
) : AuthClient {
  private val user = MutableStateFlow(auth.currentUser?.profile())

  override val currentUser: StateFlow<AuthenticatedCollectorProfile?> = user.asStateFlow()

  init {
    // Also reports sessions Firebase ends on its own (a disabled or deleted account).
    auth.addAuthStateListener { user.value = it.currentUser?.profile() }
  }

  override val usesRealAccounts: Boolean
    get() = true

  override suspend fun signInWithGoogle(): AuthenticatedCollectorProfile =
    withContext(mainDispatcher) { signInOnMainThread() }

  private suspend fun signInOnMainThread(): AuthenticatedCollectorProfile {
    val activity = signInActivity() ?: throw AuthException(NO_ACTIVITY)
    val googleIdToken = fetchGoogleIdToken(activity)
    return signInWithGoogleIdToken(googleIdToken).profile().also { user.value = it }
  }

  private suspend fun fetchGoogleIdToken(activity: Activity): String {
    val request =
      GetCredentialRequest.Builder()
        .addCredentialOption(GetSignInWithGoogleOption.Builder(webClientId).build())
        .build()
    val credential =
      try {
        credentialManager.getCredential(activity, request).credential
      } catch (e: GetCredentialCancellationException) {
        throw e.toAuthException(cancelled = true)
      } catch (e: GetCredentialException) {
        throw e.toAuthException(cancelled = false)
      }
    return googleIdTokenOf(credential)
  }

  private suspend fun signInWithGoogleIdToken(googleIdToken: String): FirebaseUser {
    val signedIn =
      try {
        auth
          .signInWithCredential(GoogleAuthProvider.getCredential(googleIdToken, null))
          .await()
          .user
      } catch (e: FirebaseException) {
        throw e.toAuthException()
      }
    return signedIn ?: throw AuthException(SIGN_IN_FAILED)
  }

  override suspend fun signOut() =
    withContext(mainDispatcher) {
      auth.signOut()
      try {
        // So the next sign-in asks which account to use instead of reusing this one.
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
      } catch (_: ClearCredentialException) {
        // The Firebase session is over either way.
      }
      user.value = null
    }

  override suspend fun idToken(forceRefresh: Boolean): String? =
    withContext(mainDispatcher) {
      val current = auth.currentUser ?: return@withContext null
      try {
        current.getIdToken(forceRefresh).await().token
      } catch (e: FirebaseException) {
        throw e.toAuthException()
      }
    }

  private fun googleIdTokenOf(credential: Credential): String {
    if (
      credential !is CustomCredential ||
        credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
    ) {
      throw AuthException("$SIGN_IN_FAILED: unexpected credential type ${credential.type}")
    }
    return try {
      GoogleIdTokenCredential.createFrom(credential.data).idToken
    } catch (e: GoogleIdTokenParsingException) {
      throw AuthException("$SIGN_IN_FAILED: ${e.message}").apply { initCause(e) }
    }
  }

  private fun GetCredentialException.toAuthException(cancelled: Boolean): AuthException =
    AuthException(credentialErrorMessage(type, message), cancelled = cancelled).apply {
      initCause(this@toAuthException)
    }

  private fun FirebaseUser.profile() = firebaseAuthProfile(displayName, email, photoUrl?.toString())

  private fun FirebaseException.toAuthException() =
    AuthException(
      firebaseErrorMessage(
        code =
          when (this) {
            is FirebaseNetworkException -> "network-request-failed"
            is FirebaseTooManyRequestsException -> "too-many-requests"
            is FirebaseAuthException -> errorCode
            else -> null
          },
        message = message,
      )
    )

  private companion object {
    const val SIGN_IN_FAILED = "Sign-in failed"
    const val NO_ACTIVITY = "$SIGN_IN_FAILED: the app isn't open"
  }
}

/**
 * A Firebase failure as the `auth/<code>: <message>` text the app maps auth failures from (see
 * `Throwable.toDomainError`), the form the Firebase JS SDK reports them in. [code] is that code, or
 * the Android SDK's form of it (`ERROR_USER_DISABLED` for `user-disabled`).
 */
internal fun firebaseErrorMessage(code: String?, message: String?): String {
  val webCode = code?.trim()?.removePrefix("ERROR_")?.lowercase()?.replace('_', '-')
  val detail = message?.takeIf { it.isNotBlank() } ?: "Sign-in failed"
  return if (webCode.isNullOrEmpty()) detail else "auth/$webCode: $detail"
}

/**
 * A Credential Manager failure of [type] (`GetCredentialException.type`) as the text the app maps
 * auth failures from. Losing the connection mid-sign-in reads as the network failure it is.
 */
internal fun credentialErrorMessage(type: String, message: CharSequence?): String {
  val detail = message?.toString()?.takeIf { it.isNotBlank() } ?: type
  val isInterrupted = type.endsWith("TYPE_GET_CREDENTIAL_INTERRUPTED_EXCEPTION")
  return if (isInterrupted) "auth/network-request-failed: $detail" else detail
}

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
package org.openforis.collectone.app.client.auth

import kotlin.concurrent.Volatile
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine

/** The Firebase account [IosAuthBridge] reports, as Firebase describes it. */
class IosAuthUser(val displayName: String?, val email: String?, val photoUrl: String?)

/**
 * Swift-compatible bridge for Firebase Authentication with Google Sign-In on iOS.
 *
 * Because the Firebase and Google Sign-In iOS SDKs are linked by the Swift host (`iosApp`), the
 * host implements [IosAuthBridge] in Swift and assigns it to [IosAuthRegistry.bridge] at launch.
 * When no bridge is registered, or Firebase isn't configured ([isAvailable] is `false`), the app
 * simulates sign-in with [FakeAuthClient].
 *
 * Failures are reported as text in the form the Firebase JS SDK uses, `auth/<code>: <message>`, so
 * every platform's failures map to the same errors (`Throwable.toDomainError`); a sign-in the user
 * dismissed starts with [CANCELLED_PREFIX].
 */
interface IosAuthBridge {
  /** Whether `GoogleService-Info.plist` configures Firebase and names an OAuth client ID. */
  val isAvailable: Boolean

  /**
   * Calls [onChange] with the signed-in user (null when signed out) once Firebase has restored the
   * session it keeps on the device, and again whenever it changes.
   */
  fun observeUser(onChange: (IosAuthUser?) -> Unit)

  /** Shows Google's account picker and signs in to Firebase; reports the user or the failure. */
  fun signInWithGoogle(onComplete: (user: IosAuthUser?, error: String?) -> Unit)

  fun signOut(onComplete: (error: String?) -> Unit)

  /** The signed-in user's Firebase ID token; both null when signed out. */
  fun idToken(forceRefresh: Boolean, onComplete: (token: String?, error: String?) -> Unit)

  companion object {
    /** How the error of a sign-in the user dismissed starts. */
    const val CANCELLED_PREFIX = "auth/cancelled"
  }
}

/** Registry where `iosApp` plugs in its [IosAuthBridge] at launch. */
object IosAuthRegistry {
  @Volatile var bridge: IosAuthBridge? = null
}

/**
 * [AuthClient] that delegates to the Swift [IosAuthBridge]: signs in with a Google account, follows
 * the session Firebase keeps between launches, and returns the user's Firebase ID token, which the
 * user data service verifies.
 */
class IosBridgedAuthClient(private val bridge: IosAuthBridge) : AuthClient {
  private val user = MutableStateFlow<AuthenticatedCollectorProfile?>(null)
  private val restored = CompletableDeferred<Unit>()

  override val currentUser: StateFlow<AuthenticatedCollectorProfile?> = user.asStateFlow()

  init {
    bridge.observeUser { firebaseUser ->
      user.value = firebaseUser?.profile()
      restored.complete(Unit)
    }
  }

  override val usesRealAccounts: Boolean
    get() = true

  override suspend fun awaitInitialState() = restored.await()

  override suspend fun signInWithGoogle(): AuthenticatedCollectorProfile =
    suspendCancellableCoroutine { continuation ->
      bridge.signInWithGoogle { firebaseUser, error ->
        if (firebaseUser != null) continuation.resume(firebaseUser.profile())
        else continuation.resumeWithException(authException(error))
      }
    }
    .also { user.value = it }

  override suspend fun signOut() {
    suspendCancellableCoroutine { continuation ->
      bridge.signOut { error ->
        if (error == null) continuation.resume(Unit)
        else continuation.resumeWithException(authException(error))
      }
    }
    user.value = null
  }

  override suspend fun idToken(forceRefresh: Boolean): String? =
    suspendCancellableCoroutine { continuation ->
      bridge.idToken(forceRefresh) { token, error ->
        if (error != null) continuation.resumeWithException(authException(error))
        else continuation.resume(token)
      }
    }

  private fun IosAuthUser.profile() = firebaseAuthProfile(displayName, email, photoUrl)

  private fun authException(error: String?): AuthException {
    val message = error ?: "Sign-in failed"
    return AuthException(message, cancelled = message.startsWith(IosAuthBridge.CANCELLED_PREFIX))
  }
}

// Copyright 2026 The Collect One Authors.
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//     https://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

import AppMobile
import FirebaseAuth
import FirebaseCore
import Foundation
import GoogleSignIn
import UIKit

/// Swift implementation of Kotlin's `IosAuthBridge`: Google Sign-In for the account picker and
/// Firebase Authentication for the session and its ID tokens.
///
/// Available only when `GoogleService-Info.plist` is bundled with the app (it is gitignored and
/// supplied at build time) and names an OAuth client ID. Firebase itself is configured at launch
/// by `IosFirebaseCrashlyticsBridge`, so create this bridge after it. When unavailable, the Kotlin
/// side simulates sign-in instead.
///
/// Failures are reported as `auth/<code>: <message>`, the form the Kotlin side maps errors from.
final class IosFirebaseAuthBridge: NSObject, IosAuthBridge {
  private var stateListener: AuthStateDidChangeListenerHandle?

  var isAvailable: Bool {
    FirebaseApp.app()?.options.clientID?.isEmpty == false
  }

  /// Completes a sign-in that returned to the app through its `REVERSED_CLIENT_ID` URL scheme.
  @discardableResult
  static func handle(url: URL) -> Bool {
    GIDSignIn.sharedInstance.handle(url)
  }

  func observeUser(onChange: @escaping (IosAuthUser?) -> Void) {
    guard isAvailable else {
      onChange(nil)
      return
    }
    // Firebase calls the listener once with the session it restored, then on every change.
    stateListener = Auth.auth().addStateDidChangeListener { _, user in
      onChange(user.map(Self.authUser))
    }
  }

  func signInWithGoogle(onComplete: @escaping (IosAuthUser?, String?) -> Void) {
    guard let clientID = FirebaseApp.app()?.options.clientID, !clientID.isEmpty else {
      onComplete(nil, "auth/operation-not-allowed: Google sign-in isn't configured")
      return
    }
    guard let presenter = Self.topViewController() else {
      onComplete(nil, "Sign-in failed: the app isn't in the foreground")
      return
    }
    GIDSignIn.sharedInstance.configuration = GIDConfiguration(clientID: clientID)
    GIDSignIn.sharedInstance.signIn(withPresenting: presenter) { result, error in
      if let error {
        onComplete(nil, Self.describe(googleSignInError: error))
        return
      }
      guard let googleUser = result?.user, let idToken = googleUser.idToken?.tokenString else {
        onComplete(nil, "Sign-in failed: Google returned no ID token")
        return
      }
      let credential = GoogleAuthProvider.credential(
        withIDToken: idToken,
        accessToken: googleUser.accessToken.tokenString
      )
      Auth.auth().signIn(with: credential) { authResult, error in
        if let user = authResult?.user {
          onComplete(Self.authUser(user), nil)
        } else {
          onComplete(nil, Self.describe(firebaseError: error))
        }
      }
    }
  }

  func signOut(onComplete: @escaping (String?) -> Void) {
    // So the next sign-in asks which account to use instead of reusing this one.
    GIDSignIn.sharedInstance.signOut()
    do {
      try Auth.auth().signOut()
      onComplete(nil)
    } catch {
      onComplete(Self.describe(firebaseError: error))
    }
  }

  func idToken(forceRefresh: Bool, onComplete: @escaping (String?, String?) -> Void) {
    guard isAvailable, let user = Auth.auth().currentUser else {
      onComplete(nil, nil)
      return
    }
    user.getIDTokenForcingRefresh(forceRefresh) { token, error in
      if let token {
        onComplete(token, nil)
      } else {
        onComplete(nil, Self.describe(firebaseError: error))
      }
    }
  }

  private static func authUser(_ user: User) -> IosAuthUser {
    IosAuthUser(
      displayName: user.displayName,
      email: user.email,
      photoUrl: user.photoURL?.absoluteString
    )
  }

  /// The view controller on screen, which the account picker is presented over.
  private static func topViewController() -> UIViewController? {
    let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
    let scene = scenes.first { $0.activationState == .foregroundActive } ?? scenes.first
    let window = scene?.windows.first { $0.isKeyWindow } ?? scene?.windows.first
    var top = window?.rootViewController
    while let presented = top?.presentedViewController {
      top = presented
    }
    return top
  }

  private static func describe(googleSignInError error: Error) -> String {
    let nsError = error as NSError
    if nsError.domain == kGIDSignInErrorDomain, nsError.code == GIDSignInError.canceled.rawValue {
      return "auth/cancelled: \(nsError.localizedDescription)"
    }
    if nsError.domain == NSURLErrorDomain {
      return "auth/network-request-failed: \(nsError.localizedDescription)"
    }
    return nsError.localizedDescription
  }

  private static func describe(firebaseError error: Error?) -> String {
    guard let nsError = error as NSError? else { return "Sign-in failed" }
    let message = nsError.localizedDescription
    guard nsError.domain == AuthErrorDomain else { return message }
    switch nsError.code {
    case AuthErrorCode.networkError.rawValue:
      return "auth/network-request-failed: \(message)"
    case AuthErrorCode.tooManyRequests.rawValue:
      return "auth/too-many-requests: \(message)"
    case AuthErrorCode.userDisabled.rawValue:
      return "auth/user-disabled: \(message)"
    case AuthErrorCode.operationNotAllowed.rawValue:
      return "auth/operation-not-allowed: \(message)"
    default:
      return message
    }
  }
}

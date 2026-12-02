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

/**
 * The app's profile of a Firebase Authentication user on the native mobile apps, named after the
 * email address when the account has no name.
 */
fun firebaseAuthProfile(
  displayName: String?,
  email: String?,
  photoUrl: String?,
): AuthenticatedCollectorProfile {
  val address = email.orEmpty()
  return AuthenticatedCollectorProfile(
    displayName = displayName.orEmpty().ifBlank { address.substringBefore('@') },
    email = address,
    organization = "",
    photoUrl = photoUrl?.takeIf { it.isNotBlank() },
  )
}

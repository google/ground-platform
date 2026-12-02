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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FirebaseAuthProfileTest {
  @Test
  fun profile_usesTheAccountsNameEmailAndPhoto() {
    val profile =
      firebaseAuthProfile(
        displayName = "Ada Okafor",
        email = "ada@example.org",
        photoUrl = "https://example.org/ada.png",
      )

    assertEquals("Ada Okafor", profile.displayName)
    assertEquals("ada@example.org", profile.email)
    assertEquals("https://example.org/ada.png", profile.photoUrl)
    assertEquals("", profile.organization)
  }

  @Test
  fun profile_withoutAName_isNamedAfterTheEmailAddress() {
    val profile = firebaseAuthProfile(displayName = " ", email = "ada@example.org", photoUrl = "")

    assertEquals("ada", profile.displayName)
    assertNull(profile.photoUrl)
  }

  @Test
  fun profile_withoutAnything_isBlankRatherThanFailing() {
    val profile = firebaseAuthProfile(displayName = null, email = null, photoUrl = null)

    assertEquals("", profile.displayName)
    assertEquals("", profile.email)
  }
}

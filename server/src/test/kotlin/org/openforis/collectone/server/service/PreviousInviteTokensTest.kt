/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package org.openforis.collectone.server.service

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Which invitations count as new against the tokens held before ([PreviousInviteTokens]). */
class PreviousInviteTokensTest {
  private val previous =
    PreviousInviteTokens.of(
      listOf(" Ana@Example.org " to "tok-ana", "" to "tok-blank"),
      { it.first },
      { it.second },
    )

  @Test
  fun anInviteeWithoutAPreviousToken_isNew() {
    assertTrue(previous.isNewInvite("bo@example.org", "tok-bo"))
    assertTrue(
      PreviousInviteTokens.of<Pair<String, String>>(null, { "" }, { "" })
        .isNewInvite("bo@example.org", "tok-bo")
    )
  }

  @Test
  fun aChangedToken_isNew_andTheSameTokenIsNot_whateverTheEmailsCaseAndSpacing() {
    assertTrue(previous.isNewInvite("ana@example.org", "tok-renewed"))
    assertFalse(previous.isNewInvite("ANA@example.org ", "tok-ana"))
  }

  @Test
  fun aBlankEmailOrToken_isNeverNew() {
    assertFalse(previous.isNewInvite(" ", "tok-other"))
    assertFalse(previous.isNewInvite("bo@example.org", ""))
  }
}

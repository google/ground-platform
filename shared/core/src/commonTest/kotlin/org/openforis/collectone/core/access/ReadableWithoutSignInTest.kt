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
package org.openforis.collectone.core.access

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.openforis.collectone.proto.survey.SharingPolicy

/** [AccessControl.readableWithoutSignIn]: only link and public sharing let anyone read by ID. */
class ReadableWithoutSignInTest {
  @Test
  fun onlyPublicAndAnyoneWithLink_areReadableWithoutSignIn() {
    val readable = SharingPolicy.entries.filter(AccessControl::readableWithoutSignIn).toSet()

    assertEquals(
      setOf(SharingPolicy.SHARING_POLICY_PUBLIC, SharingPolicy.SHARING_POLICY_ANYONE_WITH_LINK),
      readable,
    )
  }

  @Test
  fun aSurveyWithoutAnAcl_isNotReadableWithoutSignIn() {
    assertFalse(AccessControl.readableWithoutSignIn(null))
  }
}

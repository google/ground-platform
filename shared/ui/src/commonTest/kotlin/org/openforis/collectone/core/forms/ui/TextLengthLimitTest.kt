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
package org.openforis.collectone.core.forms.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TextLengthLimitTest {

  @Test
  fun maxTextLength_readsTheLimitOfALengthComparison() {
    assertEquals(80, maxTextLength("string-length(.) <= 80"))
    assertEquals(99, maxTextLength("string-length(.) < 100"))
    assertEquals(80, maxTextLength("80 >= string-length(.)"))
    assertEquals(79, maxTextLength("80 > string-length( . )"))
    assertEquals(8, maxTextLength("(string-length(.) <= 8)"))
  }

  @Test
  fun maxTextLength_readsTheLimitAmongTermsJoinedByAnd() {
    // What the form editor writes for a text question with a min and a max length.
    assertEquals(8, maxTextLength("string-length(.) >= 2 and string-length(.) <= 8"))
    assertEquals(
      8,
      maxTextLength(
        "string-length(.) >= 2 and string-length(.) <= 8 and regex(., '[A-Za-z]{2}[0-9]{2}')"
      ),
    )
    assertEquals(5, maxTextLength("string-length(.) <= 20 and string-length(.) <= 5"))
    // The words in a string literal aren't operators.
    assertEquals(30, maxTextLength("string-length(.) <= 30 and . != 'this or that'"))
  }

  @Test
  fun maxTextLength_isNullWhenTheConstraintSetsNoLimitThatAlwaysApplies() {
    assertNull(maxTextLength(null))
    assertNull(maxTextLength(""))
    assertNull(maxTextLength(". > 0 and . <= 250"))
    assertNull(maxTextLength("string-length(.) >= 2"))
    assertNull(maxTextLength("regex(., '[0-9]+')"))
    // With `or`, the comparison doesn't bound every valid answer.
    assertNull(maxTextLength("string-length(.) <= 8 or . = 'not applicable'"))
    // The length of another question says nothing about this one.
    assertNull(maxTextLength("string-length(/data/other) <= 8"))
  }

  @Test
  fun countedTextLimit_countsAgainstLimitsUpTo255Characters() {
    assertEquals(1, countedTextLimit("string-length(.) <= 1"))
    assertEquals(255, countedTextLimit("string-length(.) <= 255"))
    assertEquals(MAX_COUNTED_TEXT_LENGTH, countedTextLimit("string-length(.) < 256"))
    assertNull(countedTextLimit("string-length(.) <= 256"))
    assertNull(countedTextLimit("string-length(.) <= 2000"))
    assertNull(countedTextLimit("string-length(.) <= 0"))
    assertNull(countedTextLimit(null))
  }

  @Test
  fun xpathStringLength_countsASurrogatePairAsOneCharacter() {
    assertEquals(0, xpathStringLength(""))
    assertEquals(5, xpathStringLength("Acer "))
    assertEquals(2, xpathStringLength("a\uD83C\uDF33"))
  }
}

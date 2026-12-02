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
  fun textLengthLimit_isTheLimitOfTheValidationRuleWhateverItsSize() {
    assertEquals(
      TextLengthLimit(10, isFromConstraint = true),
      textLengthLimit("string-length(.) <= 10", isMultiline = false),
    )
    assertEquals(
      TextLengthLimit(5000, isFromConstraint = true),
      textLengthLimit("string-length(.) <= 5000", isMultiline = false),
    )
    assertEquals(
      TextLengthLimit(40, isFromConstraint = true),
      textLengthLimit("string-length(.) <= 40", isMultiline = true),
    )
  }

  @Test
  fun textLengthLimit_withoutARuleIsTheDefaultOfTheQuestionType() {
    val shortText = TextLengthLimit(DEFAULT_TEXT_MAX_LENGTH, isFromConstraint = false)
    val longText = TextLengthLimit(DEFAULT_LONG_TEXT_MAX_LENGTH, isFromConstraint = false)
    assertEquals(255, DEFAULT_TEXT_MAX_LENGTH)
    assertEquals(shortText, textLengthLimit(null, isMultiline = false))
    assertEquals(longText, textLengthLimit(null, isMultiline = true))
    assertEquals(shortText, textLengthLimit("regex(., '[0-9]+')", isMultiline = false))
    // A limit of no characters isn't one.
    assertEquals(shortText, textLengthLimit("string-length(.) <= 0", isMultiline = false))
  }

  @Test
  fun textWithinDefaultLimit_keepsEditsThatFit() {
    assertEquals("Acer", textWithinDefaultLimit(previous = "Ace", typed = "Acer", max = 5))
    assertEquals("Acers", textWithinDefaultLimit(previous = "Acer", typed = "Acers", max = 5))
    assertEquals("", textWithinDefaultLimit(previous = "Acer", typed = "", max = 5))
  }

  @Test
  fun textWithinDefaultLimit_keepsThePartOfAddedTextThatFits() {
    assertEquals("Acer ", textWithinDefaultLimit(previous = "Acer", typed = "Acer rubrum", max = 5))
    assertEquals("Acer ", textWithinDefaultLimit(previous = "", typed = "Acer rubrum", max = 5))
    // A surrogate pair is one character and is never split.
    assertEquals(
      "ab\uD83C\uDF33",
      textWithinDefaultLimit(previous = "ab", typed = "ab\uD83C\uDF33\uD83C\uDF33", max = 3),
    )
  }

  @Test
  fun textWithinDefaultLimit_refusesOtherEditsThatGoPastTheLimit() {
    // Full already: nothing more goes in.
    assertEquals("Acers", textWithinDefaultLimit(previous = "Acers", typed = "Acers!", max = 5))
    // Text put in the middle would push the end out, so it's refused whole.
    assertEquals("Acer", textWithinDefaultLimit(previous = "Acer", typed = "Ac--er", max = 5))
  }

  @Test
  fun textWithinDefaultLimit_letsAnAnswerAlreadyPastTheLimitGetShorter() {
    assertEquals("Acer rubr", textWithinDefaultLimit("Acer rubru", "Acer rubr", max = 5))
    assertEquals("Acer rubru", textWithinDefaultLimit("Acer rubru", "Acer rubrum", max = 5))
  }

  @Test
  fun xpathStringLength_countsASurrogatePairAsOneCharacter() {
    assertEquals(0, xpathStringLength(""))
    assertEquals(5, xpathStringLength("Acer "))
    assertEquals(2, xpathStringLength("a\uD83C\uDF33"))
  }
}

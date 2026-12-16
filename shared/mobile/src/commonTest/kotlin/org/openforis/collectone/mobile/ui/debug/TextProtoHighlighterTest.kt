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
package org.openforis.collectone.mobile.ui.debug

import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.mobile.ui.debug.TextProtoTokenKind.COMMENT
import org.openforis.collectone.mobile.ui.debug.TextProtoTokenKind.FIELD_NAME
import org.openforis.collectone.mobile.ui.debug.TextProtoTokenKind.LITERAL
import org.openforis.collectone.mobile.ui.debug.TextProtoTokenKind.NUMBER
import org.openforis.collectone.mobile.ui.debug.TextProtoTokenKind.PUNCTUATION
import org.openforis.collectone.mobile.ui.debug.TextProtoTokenKind.STRING

class TextProtoHighlighterTest {
  /** The tokens of [line] as the text and kind of each. */
  private fun tokens(line: String): List<Pair<String, TextProtoTokenKind>> =
    textProtoTokens(line).map { line.substring(it.start, it.end) to it.kind }

  @Test
  fun aStringField_isANameAColonAndAString() {
    assertEquals(
      listOf("entity_id" to FIELD_NAME, ":" to PUNCTUATION, "\"plot-1\"" to STRING),
      tokens("  entity_id: \"plot-1\""),
    )
  }

  @Test
  fun numbers_includeTheirSignPointAndExponent() {
    assertEquals(
      listOf("revision" to FIELD_NAME, ":" to PUNCTUATION, "3" to NUMBER),
      tokens("revision: 3"),
    )
    assertEquals(
      listOf("lat" to FIELD_NAME, ":" to PUNCTUATION, "-1.25e-3" to NUMBER),
      tokens("lat: -1.25e-3"),
    )
  }

  @Test
  fun enumConstantsAndBooleans_areLiterals() {
    assertEquals(
      listOf("state" to FIELD_NAME, ":" to PUNCTUATION, "STATE_RETRYING" to LITERAL),
      tokens("state: STATE_RETRYING"),
    )
    assertEquals(
      listOf("required" to FIELD_NAME, ":" to PUNCTUATION, "true" to LITERAL),
      tokens("required: true"),
    )
  }

  @Test
  fun aMessageField_isANameBeforeItsBrace() {
    assertEquals(listOf("geometry" to FIELD_NAME, "{" to PUNCTUATION), tokens("geometry {"))
    assertEquals(listOf("}" to PUNCTUATION), tokens("  }"))
  }

  @Test
  fun aString_keepsEscapedQuotesColonsAndHashes() {
    assertEquals(
      listOf("label" to FIELD_NAME, ":" to PUNCTUATION, "\"a \\\"b\\\": # c\"" to STRING),
      tokens("label: \"a \\\"b\\\": # c\""),
    )
  }

  @Test
  fun aComment_runsToTheEndOfTheLine() {
    assertEquals(listOf("# Couldn't decode: x" to COMMENT), tokens("# Couldn't decode: x"))
  }

  @Test
  fun anUnclosedString_runsToTheEndOfTheLine() {
    assertEquals(
      listOf("label" to FIELD_NAME, ":" to PUNCTUATION, "\"open" to STRING),
      tokens("label: \"open"),
    )
  }

  @Test
  fun aBlankLine_hasNoTokens() {
    assertEquals(emptyList(), tokens("   "))
  }
}

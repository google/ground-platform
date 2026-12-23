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
package org.openforis.collectone.core.forms.xpath.ast

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import org.openforis.collectone.core.forms.xpath.XPathSyntaxException

class XPathParserNestingTest {
  @Test
  fun parse_acceptsOrdinaryNesting() {
    assertIs<XPathExpr>(XPathParser.parse("-(-(1 + (2 * (3 - 4))))"))
  }

  @Test
  fun parse_rejectsExpressionsNestedTooDeeply_insteadOfOverflowingTheStack() {
    val depth = 100_000
    assertFailsWith<XPathSyntaxException> { XPathParser.parse("-".repeat(depth) + "1") }
    assertFailsWith<XPathSyntaxException> {
      XPathParser.parse("(".repeat(depth) + "1" + ")".repeat(depth))
    }
  }
}

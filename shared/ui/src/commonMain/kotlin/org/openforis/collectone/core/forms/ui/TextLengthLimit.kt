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

/**
 * The longest character limit a text question shows a "typed / limit" counter for. Past it the
 * count stops being useful feedback while typing, so longer limits show the plain character count.
 */
internal const val MAX_COUNTED_TEXT_LENGTH = 255

private val StringLiteral = Regex("""'[^']*'|"[^"]*"""")
private val OrOperator = Regex("""(^|[\s)])or([\s(]|$)""")
private val AndOperator = Regex("""\s+and\s+""")
private val LengthAtMost = Regex("""^string-length\(\s*\.\s*\)\s*(<=|<)\s*(\d{1,9})$""")
private val AtLeastLength = Regex("""^(\d{1,9})\s*(>=|>)\s*string-length\(\s*\.\s*\)$""")

/**
 * The most characters a text answer may have under the XForms `constraint` expression [constraint]
 * of its bind, or `null` when the constraint sets no such limit.
 *
 * XForms has no max-length attribute: a limit is a `string-length(.) <= N` (or `< N`) comparison in
 * the constraint, which is what the form editor's "Max length" writes and what XLSForm authors
 * write by hand. The limit is read only when that comparison always applies: it must be one of the
 * terms joined by `and`, in a constraint without `or`. The smallest limit wins when there are
 * several.
 */
internal fun maxTextLength(constraint: String?): Int? {
  val expression = constraint?.replace(StringLiteral, "''")?.trim().orEmpty()
  if (expression.isEmpty() || OrOperator.containsMatchIn(expression)) return null
  return expression
    .split(AndOperator)
    .mapNotNull { term -> maxLengthOfTerm(term.trim().removeSurrounding("(", ")").trim()) }
    .minOrNull()
}

private fun maxLengthOfTerm(term: String): Int? {
  LengthAtMost.matchEntire(term)?.let { match ->
    val bound = match.groupValues[2].toInt()
    return if (match.groupValues[1] == "<") bound - 1 else bound
  }
  AtLeastLength.matchEntire(term)?.let { match ->
    val bound = match.groupValues[1].toInt()
    return if (match.groupValues[2] == ">") bound - 1 else bound
  }
  return null
}

/**
 * The character limit a text question counts against, or `null` when it shows the plain character
 * count: a limit from [maxTextLength] between 1 and [MAX_COUNTED_TEXT_LENGTH].
 */
internal fun countedTextLimit(constraint: String?): Int? =
  maxTextLength(constraint)?.takeIf { it in 1..MAX_COUNTED_TEXT_LENGTH }

/**
 * The length of [text] as XPath `string-length()` counts it (XPath 1.0 section 4.2: characters, so
 * a surrogate pair is one), which is what a length constraint compares.
 */
internal fun xpathStringLength(text: String): Int = text.count { !it.isLowSurrogate() }

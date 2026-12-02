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

/** The most characters a single-line text answer may have when its question sets no limit. */
internal const val DEFAULT_TEXT_MAX_LENGTH = 255

/** The most characters a multiline text answer may have when its question sets no limit. */
internal const val DEFAULT_LONG_TEXT_MAX_LENGTH = 2000

/**
 * The most characters ([max]) a text question's answer may have, which its character count shows.
 *
 * @property isFromConstraint whether the question's own validation rule sets [max], so the form
 *   engine reports longer answers. Otherwise [max] is the default of the question type, and the
 *   text field takes no more characters than that.
 */
internal data class TextLengthLimit(val max: Int, val isFromConstraint: Boolean)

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
 * The character limit of a text question: the one its validation rule sets ([maxTextLength] of
 * [constraint]) or, without one, the default of its type ([DEFAULT_LONG_TEXT_MAX_LENGTH] when
 * [isMultiline], else [DEFAULT_TEXT_MAX_LENGTH]).
 */
internal fun textLengthLimit(constraint: String?, isMultiline: Boolean): TextLengthLimit {
  val ownLimit = maxTextLength(constraint)?.takeIf { it > 0 }
  return if (ownLimit != null) {
    TextLengthLimit(ownLimit, isFromConstraint = true)
  } else {
    TextLengthLimit(
      if (isMultiline) DEFAULT_LONG_TEXT_MAX_LENGTH else DEFAULT_TEXT_MAX_LENGTH,
      isFromConstraint = false,
    )
  }
}

/**
 * What a text field holding [previous] keeps of the edit [typed] under a default limit of [max]
 * characters: the edit when it fits or doesn't make the answer longer, the part that fits when it
 * adds text at the end, and otherwise [previous].
 */
internal fun textWithinDefaultLimit(previous: String, typed: String, max: Int): String {
  val typedLength = xpathStringLength(typed)
  return when {
    typedLength <= max || typedLength <= xpathStringLength(previous) -> typed
    xpathStringLength(previous) < max && typed.startsWith(previous) ->
      takeXPathCharacters(typed, max)
    else -> previous
  }
}

/** The first [count] characters of [text], counted like [xpathStringLength]. */
private fun takeXPathCharacters(text: String, count: Int): String {
  var taken = 0
  var end = 0
  while (end < text.length && taken < count) {
    end += if (text[end].isHighSurrogate() && end + 1 < text.length) 2 else 1
    taken++
  }
  return text.substring(0, end)
}

/**
 * The length of [text] as XPath `string-length()` counts it (XPath 1.0 section 4.2: characters, so
 * a surrogate pair is one), which is what a length constraint compares.
 */
internal fun xpathStringLength(text: String): Int = text.count { !it.isLowSurrogate() }

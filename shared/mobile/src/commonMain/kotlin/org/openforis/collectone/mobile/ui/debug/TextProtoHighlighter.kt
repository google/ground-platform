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
 */ package org.openforis.collectone.mobile.ui.debug

/** What a piece of Protocol Buffer Text Format is, which decides its color in the viewer. */
internal enum class TextProtoTokenKind {
  /** The name of a field, before its `:` or `{`. */
  FIELD_NAME,

  /** A quoted string or bytes value. */
  STRING,
  NUMBER,

  /** An enum constant, `true`, or `false`. */
  LITERAL,

  /** Braces, brackets, colons, and commas. */
  PUNCTUATION,

  /** A `#` comment, to the end of the line. */
  COMMENT,
}

/** The characters of a line from [start] (inclusive) to [end] (exclusive), all of one [kind]. */
internal data class TextProtoToken(val start: Int, val end: Int, val kind: TextProtoTokenKind)

/**
 * Splits one [line] of Protocol Buffer Text Format into its tokens, leaving out whitespace. It is a
 * lexer for coloring, not a parser: it accepts anything, and what it doesn't recognize is
 * punctuation. Strings never span lines in the text the app writes, since it escapes line breaks.
 */
internal fun textProtoTokens(line: String): List<TextProtoToken> {
  val tokens = mutableListOf<TextProtoToken>()
  var index = 0
  while (index < line.length) {
    val char = line[index]
    val end =
      when {
        char.isWhitespace() -> {
          index++
          continue
        }
        char == '#' -> line.length
        char == '"' || char == '\'' -> endOfString(line, index)
        char.isLetter() || char == '_' -> endOfWord(line, index)
        char.isDigit() || (char in "-+." && line.getOrNull(index + 1)?.isNumberPart() == true) ->
          endOfNumber(line, index)
        else -> index + 1
      }
    tokens += TextProtoToken(index, end, kindOf(line, index, end))
    index = end
  }
  return tokens
}

private fun kindOf(line: String, start: Int, end: Int): TextProtoTokenKind {
  val first = line[start]
  return when {
    first == '#' -> TextProtoTokenKind.COMMENT
    first == '"' || first == '\'' -> TextProtoTokenKind.STRING
    first.isLetter() || first == '_' -> {
      // A word is a field name when a value or a message follows it.
      val next = line.drop(end).firstOrNull { !it.isWhitespace() }
      if (next == ':' || next == '{' || next == '<') {
        TextProtoTokenKind.FIELD_NAME
      } else {
        TextProtoTokenKind.LITERAL
      }
    }
    first.isDigit() || (first in "-+." && end > start + 1) -> TextProtoTokenKind.NUMBER
    else -> TextProtoTokenKind.PUNCTUATION
  }
}

/** The index after the string starting at [start], whose quote a backslash can escape. */
private fun endOfString(line: String, start: Int): Int {
  val quote = line[start]
  var index = start + 1
  while (index < line.length) {
    when (line[index]) {
      '\\' -> index++
      quote -> return index + 1
    }
    index++
  }
  return line.length
}

private fun endOfWord(line: String, start: Int): Int {
  var index = start
  while (index < line.length && (line[index].isLetterOrDigit() || line[index] in "_.")) index++
  return index
}

private fun endOfNumber(line: String, start: Int): Int {
  var index = start + 1
  while (index < line.length && line[index].isNumberPart()) index++
  return index
}

/** Whether [this] can be part of a number: digits, a sign or point, an exponent, or hex digits. */
private fun Char.isNumberPart(): Boolean = isLetterOrDigit() || this in "-+."

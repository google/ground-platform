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
package org.openforis.collectone.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Enforces a dedicated `LongParameterList` threshold for `@Composable` functions across all
 * production source sets. Detekt's `LongParameterList` ignores `@Composable` because its default
 * threshold (8) is tuned for plain functions; this guardrail caps `@Composable` functions at
 * [MAX_REQUIRED_PARAMETERS] non-default parameters so screens and panels group state and callbacks
 * into state-holder and actions types instead of accumulating flat parameter lists.
 */
class ComposableParameterCountGuardrailTest {
  @Test
  fun composablesHaveAtMostTwelveRequiredParameters() {
    val root = repoRoot()
    val files = SCAN_ROOTS.flatMap { top ->
      val dir = File(root, top)
      if (!dir.isDirectory) {
        emptyList()
      } else {
        dir
          .walkTopDown()
          .filter { it.isFile && it.extension == "kt" }
          .filter { file ->
            val parts = file.relativeTo(root).path.split(File.separatorChar)
            "build" !in parts && parts.any { it.endsWith("Main") }
          }
          .toList()
      }
    }

    assertTrue(files.isNotEmpty(), "Expected at least one production Kotlin source file")

    val violations =
      files
        .flatMap { file ->
          val text = file.readText()
          if ("@Composable" !in text) {
            emptyList()
          } else {
            val relPath = file.relativeTo(root).path
            findOverloadedComposables(text).map { (name, count) ->
              "$relPath: $name has $count non-default parameters (max $MAX_REQUIRED_PARAMETERS)"
            }
          }
        }
        .sorted()

    assertTrue(
      violations.isEmpty(),
      "Found @Composable function(s) exceeding $MAX_REQUIRED_PARAMETERS non-default parameters. " +
        "Group related state/callbacks into state-holder or actions classes:\n" +
        violations.joinToString("\n"),
    )
  }

  private fun findOverloadedComposables(source: String): List<Pair<String, Int>> {
    val clean = stripCommentsAndStrings(source)
    val results = mutableListOf<Pair<String, Int>>()
    var idx = 0
    while (idx < clean.length) {
      val atPos = clean.indexOf("@Composable", idx)
      if (atPos < 0) {
        idx = clean.length
      } else {
        idx = scanComposableAt(clean, atPos + "@Composable".length, results)
      }
    }
    return results
  }

  private fun scanComposableAt(
    clean: String,
    afterAt: Int,
    results: MutableList<Pair<String, Int>>,
  ): Int {
    val isPrefixOfLongerAnnotation = afterAt < clean.length && clean[afterAt].isIdentifierPart()
    val funPos = if (isPrefixOfLongerAnnotation) -1 else findMatchingFunKeyword(clean, afterAt)
    val parsed = if (funPos >= 0) parseFunctionSignature(clean, funPos + "fun".length) else null
    if (parsed == null) return afterAt
    val (name, paramsBody, endIndex) = parsed
    val requiredCount = countRequiredParameters(paramsBody)
    if (requiredCount > MAX_REQUIRED_PARAMETERS) {
      results += name to requiredCount
    }
    return endIndex
  }

  /**
   * Scans from right after `@Composable` across annotations/modifiers to the matching `fun`
   * keyword. Returns -1 if a non-declaration token (like `->`, `=`, `{`, `}`, `)`, `,`, `;`) is
   * encountered first, which filters out `@Composable () -> Unit` function types.
   */
  private fun findMatchingFunKeyword(s: String, start: Int): Int {
    var i = start
    var result = -1
    var done = false
    while (i < s.length && !done) {
      val c = s[i]
      when {
        c.isWhitespace() -> i++
        c == '@' -> i = skipAnnotation(s, i)
        c.isIdentifierStart() -> {
          val wordEnd = skipIdentifier(s, i)
          val word = s.substring(i, wordEnd)
          if (word == "fun") {
            result = i
            done = true
          } else if (word !in ALLOWED_MODIFIERS) {
            done = true
          }
          i = wordEnd
        }
        else -> done = true
      }
    }
    return result
  }

  private fun skipAnnotation(s: String, start: Int): Int {
    var i = start + 1
    while (i < s.length && s[i].isAnnotationNameChar()) i++
    return if (i < s.length && s[i] == '(') skipBalanced(s, i, '(', ')') else i
  }

  private fun parseFunctionSignature(s: String, start: Int): Triple<String, String, Int>? {
    var i = skipWhitespace(s, start)
    if (i < s.length && s[i] == '<') {
      i = skipWhitespace(s, skipBalanced(s, i, '<', '>'))
    }
    val (lastIdent, parenIdx) = readFunctionName(s, i)
    if (parenIdx < 0 || lastIdent.isEmpty()) return null
    val closeParen = skipBalanced(s, parenIdx, '(', ')')
    if (closeParen <= parenIdx + 1) return null
    return Triple(lastIdent, s.substring(parenIdx + 1, closeParen - 1), closeParen)
  }

  private fun readFunctionName(s: String, start: Int): Pair<String, Int> {
    var i = start
    var lastIdent = ""
    var valid = true
    while (i < s.length && s[i] != '(' && valid) {
      when {
        s[i].isWhitespace() || s[i] == '.' || s[i] == '?' -> i++
        s[i] == '<' -> i = skipBalanced(s, i, '<', '>')
        s[i].isIdentifierStart() -> {
          val wordEnd = skipIdentifier(s, i)
          lastIdent = s.substring(i, wordEnd)
          i = wordEnd
        }
        else -> valid = false
      }
    }
    val parenIdx = if (valid && i < s.length && s[i] == '(') i else -1
    return lastIdent to parenIdx
  }

  private fun countRequiredParameters(paramsBody: String): Int {
    if (paramsBody.isBlank()) return 0
    var required = 0
    var depth = 0
    var hasTopLevelEquals = false
    var hasToken = false
    for (c in paramsBody) {
      when (c) {
        '(',
        '<',
        '[',
        '{' -> {
          depth++
          hasToken = true
        }
        ')',
        '>',
        ']',
        '}' -> {
          if (depth > 0) depth--
          hasToken = true
        }
        '=' -> if (depth == 0) hasTopLevelEquals = true
        ',' ->
          if (depth == 0) {
            if (hasToken && !hasTopLevelEquals) required++
            hasTopLevelEquals = false
            hasToken = false
          }
        else -> if (!c.isWhitespace()) hasToken = true
      }
    }
    if (hasToken && !hasTopLevelEquals) required++
    return required
  }

  private fun skipWhitespace(s: String, start: Int): Int {
    var i = start
    while (i < s.length && s[i].isWhitespace()) i++
    return i
  }

  private fun skipIdentifier(s: String, start: Int): Int {
    var i = start
    while (i < s.length && s[i].isIdentifierPart()) i++
    return i
  }

  private fun skipBalanced(s: String, openIdx: Int, open: Char, close: Char): Int {
    var depth = 0
    var i = openIdx
    while (i < s.length) {
      when (s[i]) {
        open -> depth++
        close -> {
          depth--
          if (depth == 0) return i + 1
        }
      }
      i++
    }
    return s.length
  }

  /** Replaces comments and string/char literals with spaces while preserving structure. */
  private fun stripCommentsAndStrings(source: String): String {
    val out = StringBuilder(source.length)
    var i = 0
    while (i < source.length) {
      val nextIndex = skipCommentOrLiteral(source, i)
      if (nextIndex > i) {
        out.append(' ')
        i = nextIndex
      } else {
        out.append(source[i])
        i++
      }
    }
    return out.toString()
  }

  private fun skipCommentOrLiteral(source: String, i: Int): Int {
    val c = source[i]
    val next = if (i + 1 < source.length) source[i + 1] else '\u0000'
    return when {
      c == '/' && next == '/' -> skipLineComment(source, i + 2)
      c == '/' && next == '*' -> skipBlockComment(source, i + 2)
      source.startsWith("\"\"\"", i) -> skipRawString(source, i + 3)
      c == '"' || c == '\'' -> skipQuotedLiteral(source, i + 1, c)
      else -> i
    }
  }

  private fun skipLineComment(source: String, start: Int): Int {
    val nl = source.indexOf('\n', start)
    return if (nl >= 0) nl else source.length
  }

  private fun skipBlockComment(source: String, start: Int): Int {
    var depth = 1
    var i = start
    while (i + 1 < source.length && depth > 0) {
      when {
        source[i] == '/' && source[i + 1] == '*' -> {
          depth++
          i += 2
        }
        source[i] == '*' && source[i + 1] == '/' -> {
          depth--
          i += 2
        }
        else -> i++
      }
    }
    return i
  }

  private fun skipRawString(source: String, start: Int): Int {
    val end = source.indexOf("\"\"\"", start)
    return if (end >= 0) end + 3 else source.length
  }

  private fun skipQuotedLiteral(source: String, start: Int, quote: Char): Int {
    var i = start
    while (i < source.length && source[i] != quote) {
      i += if (source[i] == '\\') 2 else 1
    }
    return if (i < source.length) i + 1 else source.length
  }

  private fun Char.isIdentifierStart(): Boolean = isLetter() || this == '_'

  private fun Char.isIdentifierPart(): Boolean = isLetterOrDigit() || this == '_'

  private fun Char.isAnnotationNameChar(): Boolean =
    isIdentifierPart() || this == '.' || this == ':'

  private fun repoRoot(): File {
    var dir: File? = File(System.getProperty("user.dir")).absoluteFile
    while (dir != null) {
      if (File(dir, "settings.gradle.kts").isFile) return dir
      dir = dir.parentFile
    }
    error("Could not locate repository root from ${System.getProperty("user.dir")}")
  }

  private companion object {
    private const val MAX_REQUIRED_PARAMETERS = 12
    private val SCAN_ROOTS =
      listOf("shared", "webApp", "mobileWebApp", "androidApp", "balloonFormApp")
    private val ALLOWED_MODIFIERS =
      setOf(
        "public",
        "private",
        "internal",
        "protected",
        "override",
        "open",
        "final",
        "abstract",
        "actual",
        "expect",
        "inline",
        "noinline",
        "crossinline",
        "suspend",
        "operator",
        "infix",
        "tailrec",
        "external",
      )
  }
}

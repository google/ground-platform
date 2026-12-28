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

import org.openforis.collectone.core.forms.xpath.XPathSyntaxException

/**
 * Lexical analyzer for XPath 1.0 and XForms expressions.
 *
 * Implements the XPath 1.0 lexical disambiguation rules (Section 3.7):
 * - If a token follows a value-producing token (`IDENTIFIER`, `NUMBER_LITERAL`, `STRING_LITERAL`,
 *   `RPAREN`, `RBRACKET`, `DOT`, `DOUBLE_DOT`, `VARIABLE_REF`), then `*` is treated as a
 *   multiplication operator (`STAR`) and `and`, `or`, `div`, `mod` are treated as operators.
 * - Otherwise, `*` is treated as a node wildcard test and `and`, `or`, `div`, `mod` are treated as
 *   identifiers (element names).
 */
public class XPathLexer(private val input: String) {

  public fun tokenize(): List<XPathToken> = Scanner(input).tokenize()

  private class Scanner(private val input: String) {
    private val len = input.length
    private val tokens = mutableListOf<XPathToken>()
    private var pos = 0

    // Whether the most recently emitted STAR token was a wildcard NameTest (as opposed to a
    // MultiplyOperator). Only meaningful while STAR is the immediately preceding token.
    private var lastStarWasNameTest = false

    fun tokenize(): List<XPathToken> {
      while (pos < len) {
        if (input[pos].isWhitespace()) {
          pos++
          continue
        }
        tokens.add(readNextToken())
      }
      tokens.add(XPathToken(TokenType.EOF, "", len))
      return tokens
    }

    private fun peek(offset: Int = 0): Char? = input.getOrNull(pos + offset)

    private fun isOperatorContext(): Boolean {
      val prev = tokens.lastOrNull() ?: return false
      return when (prev.type) {
        TokenType.IDENTIFIER,
        TokenType.NUMBER_LITERAL,
        TokenType.STRING_LITERAL,
        TokenType.RPAREN,
        TokenType.RBRACKET,
        TokenType.DOT,
        TokenType.DOUBLE_DOT,
        TokenType.VARIABLE_REF -> true
        // A `*` that was itself a wildcard NameTest terminates an operand, so a following NCName
        // such as `div`/`mod`/`and`/`or` is an OperatorName (`child::* div 2`). A `*` acting as a
        // MultiplyOperator does not -- there `div` would be an element name (`2 * div`).
        TokenType.STAR -> lastStarWasNameTest
        else -> false
      }
    }

    private fun readNextToken(): XPathToken {
      val startPos = pos
      val c = input[pos]
      val simpleType = SINGLE_CHAR_TOKENS[c]
      if (simpleType != null) {
        pos++
        return XPathToken(simpleType, c.toString(), startPos)
      }
      return when (c) {
        '/' -> readOptionalPair('/', TokenType.SLASH, "/", TokenType.DOUBLE_SLASH, "//", startPos)
        '|' -> readOptionalPair('|', TokenType.PIPE, "|", TokenType.OR, "||", startPos)
        '<' -> readOptionalPair('=', TokenType.LT, "<", TokenType.LTE, "<=", startPos)
        '>' -> readOptionalPair('=', TokenType.GT, ">", TokenType.GTE, ">=", startPos)
        '&' ->
          readRequiredPair(
            expectedNext = '&',
            tokenType = TokenType.AND,
            text = "&&",
            errorMessage = "Unexpected character '&' (did you mean '&&' or 'and'?)",
            startPos = startPos,
          )
        '!' ->
          readRequiredPair(
            expectedNext = '=',
            tokenType = TokenType.NEQ,
            text = "!=",
            errorMessage = "Expected '=' after '!'",
            startPos = startPos,
          )
        ':' ->
          readRequiredPair(
            expectedNext = ':',
            tokenType = TokenType.DOUBLE_COLON,
            text = "::",
            errorMessage = "Unexpected single ':' outside identifier",
            startPos = startPos,
          )
        '*' -> readStar(startPos)
        '.' -> readDotOrNumber(startPos)
        '$' -> readVariableRef(startPos)
        '\'',
        '"' -> readStringLiteral(c, startPos)
        else -> readNumberOrIdentifier(c, startPos)
      }
    }

    private fun readStar(startPos: Int): XPathToken {
      // Per XPath 1.0 section 3.7 a `*` is a MultiplyOperator when an operand has just ended,
      // and a wildcard NameTest otherwise. Record which role it played so the next NCName can
      // be disambiguated.
      lastStarWasNameTest = !isOperatorContext()
      pos++
      return XPathToken(TokenType.STAR, "*", startPos)
    }

    private fun readOptionalPair(
      expectedNext: Char,
      singleType: TokenType,
      singleText: String,
      doubleType: TokenType,
      doubleText: String,
      startPos: Int,
    ): XPathToken =
      if (peek(1) == expectedNext) {
        pos += 2
        XPathToken(doubleType, doubleText, startPos)
      } else {
        pos++
        XPathToken(singleType, singleText, startPos)
      }

    private fun readRequiredPair(
      expectedNext: Char,
      tokenType: TokenType,
      text: String,
      errorMessage: String,
      startPos: Int,
    ): XPathToken {
      if (peek(1) != expectedNext) {
        throw XPathSyntaxException(errorMessage, startPos)
      }
      pos += 2
      return XPathToken(tokenType, text, startPos)
    }

    private fun readDotOrNumber(startPos: Int): XPathToken {
      val next = peek(1)
      return when {
        next == '.' -> {
          pos += 2
          XPathToken(TokenType.DOUBLE_DOT, "..", startPos)
        }
        next != null && next.isDigit() -> readNumber(startPos)
        else -> {
          pos++
          XPathToken(TokenType.DOT, ".", startPos)
        }
      }
    }

    private fun readNumber(startPos: Int): XPathToken {
      consumeDigits()
      if (peek() == '.') {
        pos++
        consumeDigits()
      }
      val exp = peek()
      if (exp == 'e' || exp == 'E') {
        pos++
        val sign = peek()
        if (sign == '+' || sign == '-') pos++
        consumeDigits()
      }
      return XPathToken(TokenType.NUMBER_LITERAL, input.substring(startPos, pos), startPos)
    }

    private fun consumeDigits() {
      while (pos < len && input[pos].isDigit()) {
        pos++
      }
    }

    private fun readVariableRef(startPos: Int): XPathToken {
      // Support both ${var_name} (XLSForm/ProtoForms style) and $var_name (standard XPath
      // variable)
      if (peek(1) == '{') {
        pos += 2
        val varStart = pos
        while (pos < len && input[pos] != '}') {
          pos++
        }
        if (pos >= len) {
          throw XPathSyntaxException("Unterminated variable reference '\${...}'", startPos)
        }
        val varName = input.substring(varStart, pos).trim()
        pos++ // skip '}'
        return XPathToken(TokenType.VARIABLE_REF, varName, startPos)
      }
      pos++
      val varStart = pos
      while (pos < len && isIdentifierPart(input[pos])) {
        pos++
      }
      val varName = input.substring(varStart, pos)
      if (varName.isEmpty()) {
        throw XPathSyntaxException("Expected variable name after '$'", startPos)
      }
      return XPathToken(TokenType.VARIABLE_REF, varName, startPos)
    }

    private fun readStringLiteral(quote: Char, startPos: Int): XPathToken {
      pos++
      val contentStart = pos
      while (pos < len && input[pos] != quote) {
        pos++
      }
      if (pos >= len) {
        throw XPathSyntaxException("Unterminated string literal starting with $quote", startPos)
      }
      val text = input.substring(contentStart, pos)
      pos++ // skip closing quote
      return XPathToken(TokenType.STRING_LITERAL, text, startPos)
    }

    private fun readNumberOrIdentifier(c: Char, startPos: Int): XPathToken =
      when {
        c.isDigit() -> readNumber(startPos)
        isIdentifierStart(c) -> readIdentifierOrKeyword(startPos)
        else -> throw XPathSyntaxException("Unexpected character '$c'", startPos)
      }

    private fun readIdentifierOrKeyword(startPos: Int): XPathToken {
      while (pos < len && isIdentifierPart(input[pos])) {
        // Stop before '::' so axis names like 'child::node' tokenize cleanly
        if (input[pos] == ':' && peek(1) == ':') {
          break
        }
        pos++
      }
      val text = input.substring(startPos, pos)
      val tokenType =
        if (isOperatorContext()) OPERATOR_KEYWORDS[text] ?: TokenType.IDENTIFIER
        else TokenType.IDENTIFIER
      return XPathToken(tokenType, text, startPos)
    }
  }

  private companion object {
    val SINGLE_CHAR_TOKENS =
      mapOf(
        '(' to TokenType.LPAREN,
        ')' to TokenType.RPAREN,
        '[' to TokenType.LBRACKET,
        ']' to TokenType.RBRACKET,
        ',' to TokenType.COMMA,
        '+' to TokenType.PLUS,
        '-' to TokenType.MINUS,
        '=' to TokenType.EQ,
      )

    val OPERATOR_KEYWORDS =
      mapOf(
        "and" to TokenType.AND,
        "or" to TokenType.OR,
        "div" to TokenType.DIV,
        "mod" to TokenType.MOD,
      )

    fun isIdentifierStart(c: Char): Boolean = c.isLetter() || c == '_'

    fun isIdentifierPart(c: Char): Boolean =
      c.isLetterOrDigit() || c == '_' || c == '-' || c == '.' || c == ':'
  }
}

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
package org.openforis.collectone.core.forms.serialization.xml

/**
 * Pure-Kotlin Multiplatform XML parser. Parses XML documents into an [XmlElement] tree, preserving
 * mixed content, attributes, and namespaces.
 */
internal object XmlParser {

  /** Parses an XML document string and returns its root [XmlElement]. */
  fun parse(xml: String): XmlElement = XmlTokenizer(xml).parseRoot()

  internal fun unescapeXml(input: String): String {
    if ('&' !in input) return input
    return buildString(input.length) {
      var i = 0
      while (i < input.length) {
        val c = input[i]
        if (c == '&') {
          // Bound the lookahead. An unbounded search for ';' lets a bare '&' in the text consume
          // everything up to the terminator of the *next* entity, so "a & b &lt; c" would leave
          // "&lt;" undecoded. Entity names are short, so cap the scan instead.
          val limit = minOf(input.length, i + 1 + MAX_ENTITY_NAME_LENGTH)
          val semi = input.indexOf(';', i + 1)
          if (semi in (i + 1) until limit) {
            val decoded = decodeEntity(input.substring(i + 1, semi))
            if (decoded != null) {
              append(decoded)
              i = semi + 1
              continue
            }
          }
        }
        append(c)
        i++
      }
    }
  }

  /** Upper bound on the characters scanned when looking for an entity reference terminator. */
  private const val MAX_ENTITY_NAME_LENGTH = 32

  /**
   * Decodes the body of an entity reference (the text between `&` and `;`), or returns `null` if it
   * is not a reference this parser recognizes, in which case the `&` is treated as literal text.
   */
  private fun decodeEntity(entity: String): String? =
    when {
      entity == "lt" -> "<"
      entity == "gt" -> ">"
      entity == "amp" -> "&"
      entity == "quot" -> "\""
      entity == "apos" -> "'"
      entity.startsWith("#x") || entity.startsWith("#X") ->
        codePointToString(entity.substring(2).toIntOrNull(16))
      entity.startsWith("#") -> codePointToString(entity.substring(1).toIntOrNull(10))
      else -> null
    }

  /**
   * Converts a Unicode code point to a string, encoding supplementary-plane code points (above
   * `U+FFFF`) as a surrogate pair. `Int.toChar()` truncates to the low 16 bits, which silently
   * corrupts emoji and other astral characters into unrelated BMP characters.
   */
  private fun codePointToString(codePoint: Int?): String? {
    if (codePoint == null || codePoint < 0 || codePoint > MAX_CODE_POINT) return null
    // Unpaired surrogate halves are not legal XML characters.
    if (codePoint in 0xD800..0xDFFF) return null
    if (codePoint <= 0xFFFF) return codePoint.toChar().toString()
    val offset = codePoint - 0x10000
    val high = (0xD800 + (offset shr 10)).toChar()
    val low = (0xDC00 + (offset and 0x3FF)).toChar()
    return "$high$low"
  }

  private const val MAX_CODE_POINT = 0x10FFFF
}

private class XmlTokenizer(private val src: String) {
  private var pos = 0
  private val len = src.length

  init {
    if (pos < len && src[pos] == '\uFEFF') {
      pos++
    }
  }

  fun parseRoot(): XmlElement {
    skipPrologAndComments()
    return parseElement()
  }

  private fun skipPrologAndComments() {
    while (pos < len) {
      skipWhitespace()
      if (startsWith("<?")) {
        val end = src.indexOf("?>", pos + 2)
        pos = if (end != -1) end + 2 else len
      } else if (startsWith("<!--")) {
        val end = src.indexOf("-->", pos + 4)
        pos = if (end != -1) end + 3 else len
      } else if (startsWith("<!DOCTYPE") || startsWith("<!doctype")) {
        skipDoctype()
      } else {
        break
      }
    }
  }

  private fun skipDoctype() {
    var depth = 0
    while (pos < len) {
      when (src[pos++]) {
        '<' -> depth++
        '>' -> {
          depth--
          if (depth <= 0) break
        }
      }
    }
  }

  private fun parseElement(): XmlElement {
    expect('<')
    val name = readName()
    val attributes = parseAttributes()

    if (pos < len && src[pos] == '/') {
      pos++
      expect('>')
      return XmlElement(name = name, attributes = attributes, children = emptyList())
    }

    expect('>')
    val rawChildren = parseChildren(name)
    return XmlElement(
      name = name,
      attributes = attributes,
      children = normalizeChildren(rawChildren),
    )
  }

  private fun parseAttributes(): Map<String, String> {
    val attributes = mutableMapOf<String, String>()
    skipWhitespace()
    while (pos < len && src[pos] != '/' && src[pos] != '>') {
      val attrName = readName()
      skipWhitespace()
      if (pos < len && src[pos] == '=') {
        pos++
        skipWhitespace()
        attributes[attrName] = readAttributeValue()
      } else {
        attributes[attrName] = ""
      }
      skipWhitespace()
    }
    return attributes
  }

  private fun parseChildren(name: String): List<XmlNode> {
    val rawChildren = mutableListOf<XmlNode>()
    var closed = false
    while (pos < len && !closed) {
      when {
        startsWith("</") -> {
          consumeClosingTag(name)
          closed = true
        }
        startsWith("<!--") ->
          pos = endOfMarkup(terminator = "-->", from = pos + 4, what = "comment", inElement = name)
        startsWith("<![CDATA[") -> {
          val end =
            endOfMarkup(
              terminator = "]]>",
              from = pos + 9,
              what = "CDATA section",
              inElement = name,
            )
          rawChildren.add(XmlText(src.substring(pos + 9, end - 3)))
          pos = end
        }
        startsWith("<?") ->
          pos =
            endOfMarkup(
              terminator = "?>",
              from = pos + 2,
              what = "processing instruction",
              inElement = name,
            )
        src[pos] == '<' -> rawChildren.add(parseElement())
        else -> {
          val text = readText()
          if (text.isNotEmpty()) rawChildren.add(XmlText(text))
        }
      }
    }

    // XML 1.0 section 3 (well-formedness constraint "Element Type Match"): every start-tag needs an
    // end-tag. Input that ends inside an element is a truncated document, and returning the
    // elements read so far would pass it off as a smaller, valid one.
    require(closed) {
      "Unexpected end of XML document: element <$name> is not closed (missing </$name>)"
    }
    return rawChildren
  }

  private fun consumeClosingTag(expectedName: String) {
    pos += 2
    val closeName = readName()
    skipWhitespace()
    expect('>')
    require(closeName == expectedName) {
      "Mismatched XML closing tag: expected </$expectedName> but found </$closeName>"
    }
  }

  private fun normalizeChildren(rawChildren: List<XmlNode>): List<XmlNode> {
    // If there are child elements AND all text nodes are purely whitespace, discard pure-whitespace
    // text nodes so formatting indentation doesn't pollute element-only containers.
    // If any text node has non-whitespace characters (mixed content or pure text element), preserve
    // text nodes.
    val hasElements = rawChildren.any { it is XmlElement }
    val hasNonWhitespaceText = rawChildren.any { it is XmlText && it.text.isNotBlank() }
    return when {
      hasElements && !hasNonWhitespaceText -> rawChildren.filterIsInstance<XmlElement>()
      !hasElements && rawChildren.size > 1 ->
        listOf(XmlText(rawChildren.filterIsInstance<XmlText>().joinToString("") { it.text }))
      else -> rawChildren
    }
  }

  /**
   * Returns the position just past [terminator], searching from [from], for a comment, CDATA
   * section, or processing instruction inside the element [inElement]. Fails when the input ends
   * first: the markup, and so the element around it, is cut off.
   */
  private fun endOfMarkup(terminator: String, from: Int, what: String, inElement: String): Int {
    val end = src.indexOf(terminator, from)
    require(end != -1) {
      "Unexpected end of XML document: unterminated $what in element <$inElement> " +
        "(missing '$terminator')"
    }
    return end + terminator.length
  }

  private fun readName(): String {
    val start = pos
    while (pos < len) {
      val c = src[pos]
      if (c.isWhitespace() || c in NAME_STOP_CHARS) break
      pos++
    }
    require(pos > start) {
      "Expected XML name at position $pos near '${src.substring(pos, minOf(len, pos + 20))}'"
    }
    return src.substring(start, pos)
  }

  private fun readAttributeValue(): String {
    if (pos >= len) return ""
    val quote = src[pos]
    return if (quote == '"' || quote == '\'') {
      pos++
      val start = pos
      while (pos < len && src[pos] != quote) {
        pos++
      }
      val raw = src.substring(start, pos)
      if (pos < len && src[pos] == quote) {
        pos++
      }
      XmlParser.unescapeXml(raw)
    } else {
      val start = pos
      while (pos < len && isUnquotedAttrChar(src[pos])) {
        pos++
      }
      XmlParser.unescapeXml(src.substring(start, pos))
    }
  }

  private fun isUnquotedAttrChar(c: Char): Boolean = !c.isWhitespace() && c != '>' && c != '/'

  private fun readText(): String {
    val start = pos
    while (pos < len && src[pos] != '<') {
      pos++
    }
    return XmlParser.unescapeXml(src.substring(start, pos))
  }

  private fun skipWhitespace() {
    while (pos < len && src[pos].isWhitespace()) {
      pos++
    }
  }

  private fun startsWith(prefix: String): Boolean = src.regionMatches(pos, prefix, 0, prefix.length)

  private fun expect(expected: Char) {
    if (pos >= len || src[pos] != expected) {
      val found = if (pos < len) "'${src[pos]}'" else "EOF"
      throw IllegalArgumentException("Expected '$expected' at position $pos but found $found")
    }
    pos++
  }

  private companion object {
    const val NAME_STOP_CHARS = "=/><"
  }
}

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

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull

class XmlParserAndWriterTest {

  @Test
  fun testSimpleElementParsingAndWriting() {
    val xml =
      """<person id="123" active="true"><name>Alice &amp; Bob</name><age>30</age></person>"""
    val root = XmlParser.parse(xml)

    assertEquals("person", root.name)
    assertEquals("123", root.attr("id"))
    assertEquals("true", root.attr("active"))
    assertEquals(2, root.childElements.size)

    val nameElem = root.firstChildNamed("name")
    assertNotNull(nameElem)
    assertEquals("Alice & Bob", nameElem.textContent)

    val serialized = XmlWriter(prettyPrint = false).writeElement(root)
    assertEquals(xml, serialized)
  }

  @Test
  fun testMixedContentPreservationInLabels() {
    val xml =
      """<label>Welcome, <output value="/data/first_name"/> (<output value="/data/role"/>)!</label>"""
    val root = XmlParser.parse(xml)

    assertEquals("label", root.name)
    assertEquals(5, root.children.size)
    val textNode = assertIs<XmlText>(root.children[0])
    assertEquals("Welcome, ", textNode.text)
    val outputElem = assertIs<XmlElement>(root.children[1])
    assertEquals("output", outputElem.name)
    assertEquals("/data/first_name", outputElem.attr("value"))

    // Mixed content should not inject extra newlines even when prettyPrint = true
    val serialized = XmlWriter(prettyPrint = true).writeElement(root)
    assertEquals(xml, serialized)
  }

  @Test
  fun testNamespacesAndPrefixedAttributes() {
    val xml =
      """<h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml" xmlns:jr="http://openrosa.org/javarosa"><h:head><h:title>Test</h:title></h:head></h:html>"""
    val root = XmlParser.parse(xml)

    assertEquals("h:html", root.name)
    assertEquals("html", root.localName)
    assertEquals("h", root.prefix)
    assertEquals("http://openrosa.org/javarosa", root.attrExact("xmlns:jr"))

    val head = root.firstChildNamed("head")
    assertNotNull(head)
    assertEquals("h:head", head.name)
    assertEquals("Test", head.firstChildNamed("title")?.textContent)
  }

  @Test
  fun testNumericAndNamedEntityUnescaping() {
    val xml =
      """<note text="Quote &quot; &apos; &lt; &gt; &amp; &#65; &#x42;">Line 1 &amp; Line 2</note>"""
    val root = XmlParser.parse(xml)

    assertEquals("Quote \" ' < > & A B", root.attr("text"))
    assertEquals("Line 1 & Line 2", root.textContent)

    val rewritten = XmlWriter(prettyPrint = false).writeElement(root)
    val reparsed = XmlParser.parse(rewritten)
    assertEquals(root.attr("text"), reparsed.attr("text"))
    assertEquals(root.textContent, reparsed.textContent)
  }

  @Test
  fun testMismatchedClosingTagThrowsIllegalArgumentException() {
    assertFailsWith<IllegalArgumentException> {
      XmlParser.parse("<person><name>Alice</wrong></person>")
    }
  }

  @Test
  fun testSupplementaryPlaneCharacterReferences() {
    // U+1F600 GRINNING FACE is outside the BMP, so it needs a surrogate pair. Decoding it with
    // `Int.toChar()` truncates to the low 16 bits and yields U+F600 (a private-use character).
    val xml = """<note label="&#x1F600; &#128512;">Tree &#x1F333; here</note>"""
    val root = XmlParser.parse(xml)

    assertEquals("\uD83D\uDE00 \uD83D\uDE00", root.attr("label"))
    assertEquals("Tree \uD83C\uDF33 here", root.textContent)

    // Each emoji is a surrogate pair, so it occupies two UTF-16 code units.
    assertEquals(2, "\uD83C\uDF33".length)

    val reparsed = XmlParser.parse(XmlWriter(prettyPrint = false).writeElement(root))
    assertEquals(root.textContent, reparsed.textContent)
    assertEquals(root.attr("label"), reparsed.attr("label"))
  }

  @Test
  fun testOutOfRangeCharacterReferenceIsLeftLiteral() {
    // Beyond U+10FFFF, and an unpaired surrogate half: neither is a legal XML character, so both
    // should be passed through untouched rather than silently mangled.
    val root = XmlParser.parse("<note>&#x110000; &#xD800;</note>")
    assertEquals("&#x110000; &#xD800;", root.textContent)
  }

  @Test
  fun testBareAmpersandDoesNotSwallowFollowingEntity() {
    // The entity scan used to search for ';' without bound, so the bare '&' consumed everything
    // up to the ';' that terminates '&lt;', leaving that entity undecoded.
    val root = XmlParser.parse("<note>a & b &lt; c &amp; d</note>")
    assertEquals("a & b < c & d", root.textContent)

    val attrRoot = XmlParser.parse("""<note text="Tom & Jerry &lt; 5"/>""")
    assertEquals("Tom & Jerry < 5", attrRoot.attr("text"))
  }

  @Test
  fun testUnrecognizedEntityIsPreservedLiterally() {
    val root = XmlParser.parse("<note>5 &nbsp; 10 &notanentity; done</note>")
    assertEquals("5 &nbsp; 10 &notanentity; done", root.textContent)
  }

  @Test
  fun testDocumentEndingInsideAnElementIsRejected() {
    val truncated =
      listOf(
        "<data><name>Alice</name>",
        "<data><name>Alice",
        "<data><name>Alice</name><age>",
        "<data>",
        "<data>text only",
      )
    for (xml in truncated) {
      val error = assertFailsWith<IllegalArgumentException>(xml) { XmlParser.parse(xml) }
      assertContains(error.message.orEmpty(), "is not closed", message = "$xml: ${error.message}")
    }
  }

  @Test
  fun testUnclosedElementErrorNamesTheInnermostOpenElement() {
    val error =
      assertFailsWith<IllegalArgumentException> { XmlParser.parse("<data><group><name>Alice") }
    assertEquals(
      "Unexpected end of XML document: element <name> is not closed (missing </name>)",
      error.message,
    )
  }

  @Test
  fun testDocumentEndingInsideCommentCdataOrProcessingInstructionIsRejected() {
    val truncated =
      mapOf(
        "<data><a>1</a><!-- cut off" to "unterminated comment in element <data>",
        "<data><a><![CDATA[cut off" to "unterminated CDATA section in element <a>",
        "<data><?pi cut off" to "unterminated processing instruction in element <data>",
      )
    for ((xml, expected) in truncated) {
      val error = assertFailsWith<IllegalArgumentException>(xml) { XmlParser.parse(xml) }
      assertContains(error.message.orEmpty(), expected, message = "$xml: ${error.message}")
    }
  }

  @Test
  fun testDocumentEndingInsideAStartTagIsRejected() {
    for (xml in listOf("<data", "<data id=\"1\"", "<data><name", "<data><name/")) {
      assertFailsWith<IllegalArgumentException>(xml) { XmlParser.parse(xml) }
    }
  }

  @Test
  fun testCompleteDocumentWithCommentCdataAndProcessingInstructionStillParses() {
    val root = XmlParser.parse("<data><!-- c --><?pi x?><a><![CDATA[1 < 2]]></a></data>")

    assertEquals("1 < 2", root.firstChildNamed("a")?.textContent)
  }
}

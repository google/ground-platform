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
package org.openforis.collectone.core.forms.serialization

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.serialization.xml.XmlElement
import org.openforis.collectone.core.forms.serialization.xml.XmlParser
import org.openforis.collectone.core.library.LibraryTextProtoSerializer
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.ForeignAttribute
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.PrimaryInstance
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.library.FormTemplateDef
import org.openforis.collectone.proto.library.LibraryBundle

/**
 * Round trips of `FieldBinding.foreign_attributes`: `<bind>` attributes in namespaces ProtoForms
 * doesn't model (e.g. `collectone:concept`, see `docs/technical/model/library/01-concepts.md`).
 */
class ForeignAttributesRoundTripTest {

  private val acmeNamespace = "https://example.org/acme"

  /** Wraps [binds] (and optional extra root [rootNamespaces]) in a minimal XForms document. */
  private fun form(binds: String, rootNamespaces: String = "", modelAttrs: String = ""): String =
    """
    <?xml version="1.0" encoding="UTF-8"?>
    <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml" xmlns:jr="http://openrosa.org/javarosa" xmlns:odk="http://www.opendatakit.org/xforms" xmlns:orx="http://openrosa.org/xforms" $rootNamespaces>
      <h:head>
        <h:title>Foreign attributes</h:title>
        <model odk:xforms-version="1.0.0" $modelAttrs>
          <instance>
            <data id="foreign_attributes">
              <commodity/>
              <notes/>
              <photo/>
            </data>
          </instance>
          $binds
        </model>
      </h:head>
      <h:body>
        <input ref="/data/commodity"><label>Commodity</label></input>
        <input ref="/data/notes"><label>Notes</label></input>
      </h:body>
    </h:html>
    """
      .trimIndent()

  private fun FormDef.binding(path: String): FieldBinding =
    model!!.bindings.first { it.field_path == path }

  private fun parseXml(xml: String): XmlElement = XmlParser.parse(xml)

  private fun XmlElement.bind(nodeset: String): XmlElement =
    firstChildNamed("head")!!.firstChildNamed("model")!!.childrenNamed("bind").first {
      it.attrExact("nodeset") == nodeset
    }

  /**
   * Asserts that XML → proto → XML → proto is lossless and that serializing again yields the same
   * XML. Returns the re-serialized XML.
   */
  private fun assertStableRoundTrip(formDef: FormDef): String {
    val xml1 = XFormsXmlSerializer.serializeFormDef(formDef)
    val reparsed = XFormsXmlSerializer.deserializeFormDef(xml1)
    assertEquals(formDef, reparsed)
    val xml2 = XFormsXmlSerializer.serializeFormDef(reparsed)
    assertEquals(xml1, xml2)
    return xml1
  }

  @Test
  fun testThirdPartyNamespaceAttributeRoundTrips() {
    val xml =
      form(
        rootNamespaces = """xmlns:acme="$acmeNamespace"""",
        binds =
          """
          <bind nodeset="/data/notes" type="string" acme:hint-style="bold" jr:constraintMsg="Too long" acme:required="true()" constraint="string-length(.) &lt; 100"/>
          """,
      )

    val formDef = XFormsXmlSerializer.deserializeFormDef(xml)
    val notes = formDef.binding("notes")
    assertEquals(
      listOf(
        foreignAttribute(acmeNamespace, "acme:hint-style", "bold"),
        foreignAttribute(acmeNamespace, "acme:required", "true()"),
      ),
      notes.foreign_attributes,
    )
    // Modeled attributes are read as before; a foreign attribute whose local name matches a modeled
    // one (`acme:required`) is not mistaken for it.
    assertEquals("Too long", notes.constraint_message)
    assertEquals("string-length(.) < 100", notes.constraint_expression)
    assertEquals("", notes.required_expression)

    val outXml = assertStableRoundTrip(formDef)
    val root = parseXml(outXml)
    assertEquals(acmeNamespace, root.attrExact("xmlns:acme"))
    val bind = root.bind("/data/notes")
    assertEquals("bold", bind.attrExact("acme:hint-style"))
    assertEquals("true()", bind.attrExact("acme:required"))
    assertNull(bind.attrExact("required"))
    // Foreign attributes follow the modeled ones, in their original order.
    assertEquals(
      listOf("acme:hint-style", "acme:required"),
      bind.attributes.keys.toList().takeLast(2),
    )
  }

  @Test
  fun testCollectOneConceptRoundTrips() {
    val xml =
      form(
        rootNamespaces = """xmlns:collectone="$COLLECT_ONE_XFORMS_NAMESPACE"""",
        binds =
          """
          <bind nodeset="/data/commodity" type="string" required="true()" collectone:concept="eudr.commodity@1"/>
          <bind nodeset="/data/notes" type="string"/>
          """,
      )

    val formDef = XFormsXmlSerializer.deserializeFormDef(xml)
    val commodity = formDef.binding("commodity")
    assertEquals(
      listOf(
        foreignAttribute(COLLECT_ONE_XFORMS_NAMESPACE, "collectone:concept", "eudr.commodity@1")
      ),
      commodity.foreign_attributes,
    )
    assertEquals("true()", commodity.required_expression)
    assertTrue(formDef.binding("notes").foreign_attributes.isEmpty())

    val outXml = assertStableRoundTrip(formDef)
    val root = parseXml(outXml)
    assertEquals(COLLECT_ONE_XFORMS_NAMESPACE, root.attrExact("xmlns:$COLLECT_ONE_XFORMS_PREFIX"))
    assertEquals("eudr.commodity@1", root.bind("/data/commodity").attrExact("collectone:concept"))
    assertNull(root.bind("/data/notes").attrExact("collectone:concept"))
    // Declared once, on the root element only.
    assertEquals(1, Regex("xmlns:collectone=").findAll(outXml).count())
  }

  @Test
  fun testNamespacesDeclaredOnModelOrBindAreResolvedAndMovedToRoot() {
    val xml =
      form(
        modelAttrs = """xmlns:collectone="$COLLECT_ONE_XFORMS_NAMESPACE"""",
        binds =
          """
          <bind nodeset="/data/commodity" type="string" collectone:concept="eudr.commodity@1"/>
          <bind xmlns:acme="$acmeNamespace" nodeset="/data/notes" type="string" acme:hint-style="bold"/>
          """,
      )

    val formDef = XFormsXmlSerializer.deserializeFormDef(xml)
    assertEquals(
      listOf(
        foreignAttribute(COLLECT_ONE_XFORMS_NAMESPACE, "collectone:concept", "eudr.commodity@1")
      ),
      formDef.binding("commodity").foreign_attributes,
    )
    // The `xmlns:acme` declaration itself is not a foreign attribute.
    assertEquals(
      listOf(foreignAttribute(acmeNamespace, "acme:hint-style", "bold")),
      formDef.binding("notes").foreign_attributes,
    )

    val root = parseXml(assertStableRoundTrip(formDef))
    assertEquals(COLLECT_ONE_XFORMS_NAMESPACE, root.attrExact("xmlns:collectone"))
    assertEquals(acmeNamespace, root.attrExact("xmlns:acme"))
    assertNull(root.bind("/data/notes").attrExact("xmlns:acme"))
  }

  @Test
  fun testModeledNamespacesAreNotForeign() {
    val xml =
      form(
        rootNamespaces =
          """xmlns:entities="$ODK_ENTITIES_NAMESPACE" xmlns:javarosa="$JAVAROSA_NAMESPACE"""",
        binds =
          """
          <bind nodeset="/data/commodity" type="string" jr:constraintMsg="Pick one" jr:requiredMsg="Required" odk:length="1" entities:saveto="commodity" javarosa:noAppErrorString="x"/>
          <bind nodeset="/data/photo" type="binary" orx:max-pixels="1024" jr:preload="property" jr:preloadParams="deviceid" ev:event="x" xsd:thing="y"/>
          """,
      )

    val formDef = XFormsXmlSerializer.deserializeFormDef(xml)
    val commodity = formDef.binding("commodity")
    assertTrue(commodity.foreign_attributes.isEmpty(), "${commodity.foreign_attributes}")
    assertEquals("Pick one", commodity.constraint_message)
    assertEquals("Required", commodity.required_message)
    assertEquals("commodity", commodity.entity_saveto)
    val photo = formDef.binding("photo")
    // `ev:` and `xsd:` are undeclared here: treated as their conventional namespaces.
    assertTrue(photo.foreign_attributes.isEmpty(), "${photo.foreign_attributes}")
    assertEquals(1024, photo.max_pixels)

    val outXml = XFormsXmlSerializer.serializeFormDef(formDef)
    // Modeled attributes are emitted once, by the modeled serializer, never duplicated.
    assertEquals(1, Regex("jr:constraintMsg=").findAll(outXml).count())
    assertEquals(1, Regex("orx:max-pixels=").findAll(outXml).count())
    assertFalse(outXml.contains("odk:length"))
    assertFalse(outXml.contains("javarosa:"))
  }

  @Test
  fun testPrefixCollisionsKeepFirstBindingAndRenameLater() {
    val otherNamespace = "https://example.org/other"
    val notJavaRosa = "https://example.org/not-javarosa"
    val xml =
      form(
        binds =
          """
          <bind xmlns:acme="$acmeNamespace" nodeset="/data/commodity" type="string" acme:a="1"/>
          <bind xmlns:acme="$otherNamespace" nodeset="/data/notes" type="string" acme:b="2" acme:c="3"/>
          <bind xmlns:jr="$notJavaRosa" nodeset="/data/photo" type="binary" jr:d="4"/>
          """
      )

    val formDef = XFormsXmlSerializer.deserializeFormDef(xml)
    assertEquals(
      listOf(foreignAttribute(acmeNamespace, "acme:a", "1")),
      formDef.binding("commodity").foreign_attributes,
    )
    assertEquals(
      listOf(
        foreignAttribute(otherNamespace, "acme:b", "2"),
        foreignAttribute(otherNamespace, "acme:c", "3"),
      ),
      formDef.binding("notes").foreign_attributes,
    )
    // `jr` rebound to a non-JavaRosa URI is foreign.
    assertEquals(
      listOf(foreignAttribute(notJavaRosa, "jr:d", "4")),
      formDef.binding("photo").foreign_attributes,
    )

    val xml1 = XFormsXmlSerializer.serializeFormDef(formDef)
    val root = parseXml(xml1)
    assertEquals(acmeNamespace, root.attrExact("xmlns:acme"))
    assertEquals(otherNamespace, root.attrExact("xmlns:acme2"))
    assertEquals(JAVAROSA_NAMESPACE, root.attrExact("xmlns:jr"))
    assertEquals(notJavaRosa, root.attrExact("xmlns:jr2"))
    assertEquals("1", root.bind("/data/commodity").attrExact("acme:a"))
    assertEquals("2", root.bind("/data/notes").attrExact("acme2:b"))
    assertEquals("3", root.bind("/data/notes").attrExact("acme2:c"))
    assertEquals("4", root.bind("/data/photo").attrExact("jr2:d"))

    // The renamed prefix shows up in the re-parsed qualified name; namespace and value are kept,
    // and from then on the round trip is stable.
    val reparsed = XFormsXmlSerializer.deserializeFormDef(xml1)
    assertEquals(
      listOf(
        foreignAttribute(otherNamespace, "acme2:b", "2"),
        foreignAttribute(otherNamespace, "acme2:c", "3"),
      ),
      reparsed.binding("notes").foreign_attributes,
    )
    assertEquals(
      listOf(foreignAttribute(notJavaRosa, "jr2:d", "4")),
      reparsed.binding("photo").foreign_attributes,
    )
    assertEquals(xml1, assertStableRoundTrip(reparsed))
  }

  @Test
  fun testUnprefixedOrUndeclaredForeignAttributesFromProto() {
    val formDef =
      FormDef(
        form_id = "from_proto",
        model =
          ModelDef(
            primary_instance = PrimaryInstance(record_schema = RecordSchema(name = "data")),
            bindings =
              listOf(
                FieldBinding(
                  field_path = "commodity",
                  type = DataType.DATA_TYPE_STRING,
                  foreign_attributes =
                    listOf(
                      // No prefix: one is generated.
                      foreignAttribute(acmeNamespace, "hint-style", "bold"),
                      // No namespace (undeclared prefix in the source): emitted as written.
                      foreignAttribute("", "legacy:flag", "on"),
                    ),
                )
              ),
          ),
      )

    val xml1 = XFormsXmlSerializer.serializeFormDef(formDef)
    val root = parseXml(xml1)
    assertEquals(acmeNamespace, root.attrExact("xmlns:ns1"))
    assertNull(root.attrExact("xmlns:legacy"))
    val bind = root.bind("/data/commodity")
    assertEquals("bold", bind.attrExact("ns1:hint-style"))
    assertEquals("on", bind.attrExact("legacy:flag"))

    val reparsed = XFormsXmlSerializer.deserializeFormDef(xml1)
    assertEquals(
      listOf(
        foreignAttribute(acmeNamespace, "ns1:hint-style", "bold"),
        foreignAttribute("", "legacy:flag", "on"),
      ),
      reparsed.binding("commodity").foreign_attributes,
    )
    assertEquals(xml1, XFormsXmlSerializer.serializeFormDef(reparsed))
  }

  private val conceptBinding =
    FieldBinding(
      field_path = "commodity",
      type = DataType.DATA_TYPE_SELECT_ONE,
      required_expression = "true()",
      foreign_attributes =
        listOf(
          foreignAttribute(COLLECT_ONE_XFORMS_NAMESPACE, "collectone:concept", "eudr.commodity@1"),
          foreignAttribute(acmeNamespace, "acme:hint-style", ""),
        ),
    )

  private val conceptForm =
    FormDef(
      form_id = "concepts",
      title = "Concepts",
      model =
        ModelDef(
          primary_instance = PrimaryInstance(record_schema = RecordSchema(name = "data")),
          bindings = listOf(conceptBinding),
        ),
    )

  @Test
  fun testForeignAttributesTextProtoRoundTrip() {
    val textproto = TextProtoSerializer.serializeFormDef(conceptForm)
    assertContains(textproto, "foreign_attributes {")
    assertContains(textproto, "namespace_uri: \"$COLLECT_ONE_XFORMS_NAMESPACE\"")
    assertContains(textproto, "qualified_name: \"collectone:concept\"")
    assertContains(textproto, "value: \"eudr.commodity@1\"")
    assertEquals(conceptForm, TextProtoSerializer.deserializeFormDef(textproto))
  }

  @Test
  fun testForeignAttributesInLibraryTemplateTextProtoRoundTrip() {
    val bundle =
      LibraryBundle(form_templates = listOf(FormTemplateDef(id = "template", form = conceptForm)))
    val textproto = LibraryTextProtoSerializer.serializeBundle(bundle)
    assertContains(textproto, "qualified_name: \"collectone:concept\"")
    assertEquals(bundle, LibraryTextProtoSerializer.deserializeBundle(textproto))
  }

  @Test
  fun testForeignAttributesJsonRoundTrip() {
    val camel = ProtoJsonSerializer.serializeFormDef(conceptForm)
    assertContains(camel, "\"foreignAttributes\"")
    assertContains(camel, "\"qualifiedName\": \"collectone:concept\"")
    assertEquals(conceptForm, ProtoJsonSerializer.deserializeFormDef(camel))

    val snake = ProtoJsonSerializer.serializeFormDef(conceptForm, preserveProtoFieldNames = true)
    assertContains(snake, "\"foreign_attributes\"")
    assertContains(snake, "\"namespace_uri\": \"$COLLECT_ONE_XFORMS_NAMESPACE\"")
    assertEquals(conceptForm, ProtoJsonSerializer.deserializeFormDef(snake))
  }

  @Test
  fun testUnprefixedUnknownBindAttributesRoundTrip() {
    val xml =
      form(
        rootNamespaces = """xmlns:acme="$acmeNamespace"""",
        binds =
          """
          <bind id="b_notes" nodeset="/data/notes" type="string" required="true()" saveIncomplete="true()" acme:hint-style="bold" customFlag=""/>
          """,
      )

    val formDef = XFormsXmlSerializer.deserializeFormDef(xml)
    val notes = formDef.binding("notes")
    assertEquals("true()", notes.required_expression)
    assertEquals(
      listOf(
        foreignAttribute("", "saveIncomplete", "true()"),
        foreignAttribute(acmeNamespace, "acme:hint-style", "bold"),
        foreignAttribute("", "customFlag", ""),
      ),
      notes.foreign_attributes,
    )

    val outXml = assertStableRoundTrip(formDef)
    val bind = parseXml(outXml).bind("/data/notes")
    assertEquals("true()", bind.attrExact("saveIncomplete"))
    assertEquals("bold", bind.attrExact("acme:hint-style"))
    assertEquals("", bind.attrExact("customFlag"))
    assertNull(bind.attrExact("id"))
    assertEquals(
      listOf("saveIncomplete", "acme:hint-style", "customFlag"),
      bind.attributes.keys.toList().takeLast(3),
    )

    // Survives TextProto and ProtoJSON serialization without losing empty namespace_uri.
    val viaTextProto =
      TextProtoSerializer.deserializeFormDef(TextProtoSerializer.serializeFormDef(formDef))
    val viaJson =
      ProtoJsonSerializer.deserializeFormDef(ProtoJsonSerializer.serializeFormDef(viaTextProto))
    assertEquals(formDef, viaJson)
  }

  @Test
  fun testUploadMaxPixelsFallbackHonorsBindPrecedenceAndNamespaces() {
    val xml =
      """
      <?xml version="1.0" encoding="UTF-8"?>
      <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml" xmlns:odk="http://www.opendatakit.org/xforms" xmlns:orx="http://openrosa.org/xforms" xmlns:acme="$acmeNamespace">
        <h:head>
          <h:title>Upload max-pixels</h:title>
          <model odk:xforms-version="1.0.0">
            <instance>
              <data id="upload_max_pixels">
                <from_odk/>
                <from_custom_prefix/>
                <from_unprefixed/>
                <bind_wins/>
                <foreign_ignored/>
              </data>
            </instance>
            <bind nodeset="/data/from_odk" type="binary"/>
            <bind nodeset="/data/from_custom_prefix" type="binary"/>
            <bind nodeset="/data/from_unprefixed" type="binary"/>
            <bind nodeset="/data/bind_wins" type="binary" orx:max-pixels="1024"/>
            <bind nodeset="/data/foreign_ignored" type="binary"/>
          </model>
        </h:head>
        <h:body>
          <upload ref="/data/from_odk" mediatype="image/*" odk:max-pixels="2048"><label>ODK</label></upload>
          <group xmlns:openrosa="$OPENROSA_XFORMS_NAMESPACE">
            <upload ref="/data/from_custom_prefix" mediatype="image/*" openrosa:max-pixels="1600"><label>Custom</label></upload>
          </group>
          <upload ref="/data/from_unprefixed" mediatype="image/*" max-pixels="800"><label>Unprefixed</label></upload>
          <upload ref="/data/bind_wins" mediatype="image/*" odk:max-pixels="4096"><label>Bind wins</label></upload>
          <upload ref="/data/foreign_ignored" mediatype="image/*" acme:max-pixels="512"><label>Foreign</label></upload>
        </h:body>
      </h:html>
      """
        .trimIndent()

    val formDef = XFormsXmlSerializer.deserializeFormDef(xml)
    assertEquals(2048, formDef.binding("from_odk").max_pixels)
    assertEquals(1600, formDef.binding("from_custom_prefix").max_pixels)
    assertEquals(800, formDef.binding("from_unprefixed").max_pixels)
    assertEquals(1024, formDef.binding("bind_wins").max_pixels)
    assertEquals(0, formDef.binding("foreign_ignored").max_pixels)

    val outXml = assertStableRoundTrip(formDef)
    val root = parseXml(outXml)
    assertEquals("2048", root.bind("/data/from_odk").attrExact("orx:max-pixels"))
    assertEquals("1600", root.bind("/data/from_custom_prefix").attrExact("orx:max-pixels"))
    assertEquals("800", root.bind("/data/from_unprefixed").attrExact("orx:max-pixels"))
    assertEquals("1024", root.bind("/data/bind_wins").attrExact("orx:max-pixels"))
    assertNull(root.bind("/data/foreign_ignored").attrExact("orx:max-pixels"))
  }

  @Test
  fun testForeignAttributesSurviveXmlTextProtoJsonChain() {
    val xml =
      form(
        rootNamespaces = """xmlns:collectone="$COLLECT_ONE_XFORMS_NAMESPACE"""",
        binds =
          """<bind nodeset="/data/commodity" type="string" collectone:concept="eudr.commodity@1"/>""",
      )
    val formDef = XFormsXmlSerializer.deserializeFormDef(xml)
    val viaTextProto =
      TextProtoSerializer.deserializeFormDef(TextProtoSerializer.serializeFormDef(formDef))
    val viaJson =
      ProtoJsonSerializer.deserializeFormDef(ProtoJsonSerializer.serializeFormDef(viaTextProto))
    assertEquals(formDef, viaJson)
    assertEquals(
      XFormsXmlSerializer.serializeFormDef(formDef),
      XFormsXmlSerializer.serializeFormDef(viaJson),
    )
  }

  private fun assertSurvivesTextProtoAndJson(formDef: FormDef) {
    val viaTextProto =
      TextProtoSerializer.deserializeFormDef(TextProtoSerializer.serializeFormDef(formDef))
    val viaJson =
      ProtoJsonSerializer.deserializeFormDef(ProtoJsonSerializer.serializeFormDef(viaTextProto))
    assertEquals(formDef, viaJson)
  }

  @Test
  fun testModelAndBodyElementForeignAttributesRoundTrip() {
    val xml =
      """
      <?xml version="1.0" encoding="UTF-8"?>
      <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml" xmlns:jr="http://openrosa.org/javarosa" xmlns:odk="http://www.opendatakit.org/xforms" xmlns:entities="http://www.opendatakit.org/xforms/entities" xmlns:acme="$acmeNamespace">
        <h:head>
          <h:title>Model and Body Foreign Attributes</h:title>
          <model odk:xforms-version="1.1.0" entities:entities-version="2024.1.0" acme:schema-tag="v2" customModelAttr="yes">
            <instance><data id="body_attrs"><note/><section><item_repeat jr:template=""><item_name/></item_repeat></section></data></instance>
            <bind nodeset="/data/note" type="string"/>
            <bind nodeset="/data/section/item_repeat/item_name" type="string"/>
          </model>
        </h:head>
        <h:body>
          <input ref="/data/note" rows="4" acme:appearance="custom-only" acme:widget="textarea"><label>Note</label></input>
          <group ref="/data/section" acme:layout="two-column" data-section="main">
            <label>Section</label>
            <repeat nodeset="/data/section/item_repeat" acme:collapse="true" customRepeat="1">
              <input ref="/data/section/item_repeat/item_name"><label>Item</label></input>
            </repeat>
          </group>
        </h:body>
      </h:html>
      """
        .trimIndent()

    val formDef = XFormsXmlSerializer.deserializeFormDef(xml)
    val model = formDef.model!!
    assertEquals("1.1.0", model.xforms_version)
    assertEquals("2024.1.0", model.entities_version)
    assertEquals(
      listOf(
        foreignAttribute(acmeNamespace, "acme:schema-tag", "v2"),
        foreignAttribute("", "customModelAttr", "yes"),
      ),
      model.foreign_attributes,
    )
    val view = formDef.view!!
    val noteControl = view.components[0].control!!
    assertEquals("", noteControl.appearance)
    assertEquals(
      listOf(
        foreignAttribute("", "rows", "4"),
        foreignAttribute(acmeNamespace, "acme:appearance", "custom-only"),
        foreignAttribute(acmeNamespace, "acme:widget", "textarea"),
      ),
      noteControl.foreign_attributes,
    )
    val sectionGroup = view.components[1].group!!
    assertEquals(
      listOf(
        foreignAttribute(acmeNamespace, "acme:layout", "two-column"),
        foreignAttribute("", "data-section", "main"),
      ),
      sectionGroup.foreign_attributes,
    )
    assertEquals(
      listOf(
        foreignAttribute(acmeNamespace, "acme:collapse", "true"),
        foreignAttribute("", "customRepeat", "1"),
      ),
      sectionGroup.components[0].repeat!!.foreign_attributes,
    )
    val outXml = assertStableRoundTrip(formDef)
    assertEquals(emptyList(), XmlFidelityDiff.diff(inputXml = xml, outputXml = outXml))
    assertSurvivesTextProtoAndJson(formDef)
  }

  @Test
  fun testUnknownBodyElementsRoundTripWithNamespacesAndNesting() {
    val xml =
      """
      <?xml version="1.0" encoding="UTF-8"?>
      <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml" xmlns:jr="http://openrosa.org/javarosa" xmlns:odk="http://www.opendatakit.org/xforms" xmlns:acme="$acmeNamespace">
        <h:head>
          <h:title>Unknown Body Elements</h:title>
          <model odk:xforms-version="1.0.0">
            <instance>
              <data id="unknown_body">
                <pin/>
                <details>
                  <note/>
                </details>
              </data>
            </instance>
            <bind nodeset="/data/pin" type="string"/>
            <bind nodeset="/data/details/note" type="string"/>
          </model>
        </h:head>
        <h:body>
          <secret ref="/data/pin">
            <label>PIN</label>
          </secret>
          <group ref="/data/details">
            <label>Details</label>
            <acme:callout acme:tone="info">Remember to <b>verify</b> ID.</acme:callout>
            <input ref="/data/details/note">
              <label>Note</label>
            </input>
          </group>
        </h:body>
      </h:html>
      """
        .trimIndent()

    val formDef = XFormsXmlSerializer.deserializeFormDef(xml)
    val view = formDef.view!!
    val secretEl = view.components[0].raw_element!!
    assertEquals("secret", secretEl.tag_name)
    assertTrue(secretEl.namespaces.isEmpty())

    val calloutEl = view.components[1].group!!.components[0].raw_element!!
    assertEquals("acme:callout", calloutEl.tag_name)
    assertEquals(mapOf("acme" to acmeNamespace), calloutEl.namespaces)

    val outXml = assertStableRoundTrip(formDef)
    assertEquals(emptyList(), XmlFidelityDiff.diff(inputXml = xml, outputXml = outXml))

    val viaTextProto =
      TextProtoSerializer.deserializeFormDef(TextProtoSerializer.serializeFormDef(formDef))
    val viaJson =
      ProtoJsonSerializer.deserializeFormDef(ProtoJsonSerializer.serializeFormDef(viaTextProto))
    assertEquals(formDef, viaJson)
  }
}

/**
 * A [ForeignAttribute] of [namespaceUri], [qualifiedName] and [value]. The arguments are named
 * because `id` is the first parameter of the generated constructor.
 */
private fun foreignAttribute(
  namespaceUri: String,
  qualifiedName: String,
  value: String,
): ForeignAttribute =
  ForeignAttribute(namespace_uri = namespaceUri, qualified_name = qualifiedName, value_ = value)

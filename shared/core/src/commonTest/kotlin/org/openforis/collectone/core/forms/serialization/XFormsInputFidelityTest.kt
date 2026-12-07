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
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Checks what an XML -> proto -> XML round trip keeps of its **input**, for the cases of
 * [XFormsDataDrivenRoundTripTest].
 *
 * That test proves the round trip is stable (second proto equals the first, second XML equals the
 * first), which a construct dropped by the first parse cannot fail: it is missing from both sides.
 * Here the first serialized XML is compared with the input XML ([XmlFidelityDiff]), and every
 * difference must be listed for its case ([FORM_ACCEPTED_DIFFERENCES],
 * [RECORD_ACCEPTED_DIFFERENCES]), either as an equivalent rewrite or as a named [KnownLoss].
 *
 * The lists are exact. A difference that is not listed fails the test, so a new loss cannot slip
 * in; a listed difference that no longer occurs fails it too, so fixing a loss means deleting its
 * entry and the lists can only shrink to what is true.
 */
class XFormsInputFidelityTest {

  @Test
  fun testFormDefXmlKeepsInputExceptListedDifferences() {
    for (testCase in XFormsDataDrivenRoundTripTest.FORM_ROUND_TRIP_CASES) {
      val formDef = XFormsXmlSerializer.deserializeFormDef(testCase.inputXml)
      val outputXml = XFormsXmlSerializer.serialize(formDef, prettyPrint = true)

      assertOnlyListedDifferences(
        caseName = testCase.name,
        listed = FORM_ACCEPTED_DIFFERENCES[testCase.name],
        actual = XmlFidelityDiff.diff(inputXml = testCase.inputXml, outputXml = outputXml),
      )
    }
  }

  @Test
  fun testRecordInstanceXmlKeepsInputExceptListedDifferences() {
    for (testCase in XFormsDataDrivenRoundTripTest.RECORD_ROUND_TRIP_CASES) {
      val formDef = testCase.formXml?.let { XFormsXmlSerializer.deserializeFormDef(it) }
      val record =
        XFormsXmlSerializer.deserializeRecordInstance(
          xml = testCase.submissionXml,
          formDef = formDef,
        )
      val outputXml =
        XFormsXmlSerializer.serialize(
          record = record,
          rootElementName =
            formDef?.model?.primary_instance?.record_schema?.name?.ifEmpty { "data" } ?: "data",
          prettyPrint = true,
        )

      assertOnlyListedDifferences(
        caseName = testCase.name,
        listed = RECORD_ACCEPTED_DIFFERENCES[testCase.name],
        actual = XmlFidelityDiff.diff(inputXml = testCase.submissionXml, outputXml = outputXml),
      )
    }
  }

  @Test
  fun testAcceptedDifferencesAreListedForExistingCasesOnly() {
    assertEquals(
      XFormsDataDrivenRoundTripTest.FORM_ROUND_TRIP_CASES.map { it.name }.toSet(),
      FORM_ACCEPTED_DIFFERENCES.keys,
    )
    assertEquals(
      XFormsDataDrivenRoundTripTest.RECORD_ROUND_TRIP_CASES.map { it.name }.toSet(),
      RECORD_ACCEPTED_DIFFERENCES.keys,
    )
  }

  @Test
  fun testKnownLossNamesAreUnique() {
    val names = FORM_ACCEPTED_DIFFERENCES.values.flatMap { it.knownLosses }.map { it.name }

    assertEquals(names.distinct(), names)
  }

  private fun assertOnlyListedDifferences(
    caseName: String,
    listed: AcceptedDifferences?,
    actual: List<String>,
  ) {
    val listedLines = listed?.all.orEmpty()
    val unlisted = actual - listedLines.toSet()
    val stale = listedLines - actual.toSet()
    assertTrue(
      unlisted.isEmpty() && stale.isEmpty(),
      buildString {
        append("Input and serialized XML differ from the listed differences in: $caseName\n")
        if (unlisted.isNotEmpty()) {
          append("Not listed (the round trip loses or changes this; fix it, or list it as a ")
          append("known loss if it cannot be fixed now):\n")
          unlisted.forEach { append("  ").append(it).append('\n') }
        }
        if (stale.isNotEmpty()) {
          append("Listed but no longer occurring (remove the entry):\n")
          stale.forEach { append("  ").append(it).append('\n') }
        }
      },
    )
  }
}

/**
 * Input content the round trip is known to drop or change in meaning: a gap to close, not an
 * accepted outcome. [differences] are the [XmlFidelityDiff] lines it causes.
 */
private data class KnownLoss(val name: String, val differences: List<String>)

/**
 * The [XmlFidelityDiff] lines expected between one case's input and its first serialization.
 *
 * @property equivalent Differences that lose nothing: reordering, number formatting, and names
 *   rewritten to the spelling of the ODK XForms spec.
 * @property knownLosses Input content that does not survive the round trip.
 */
private data class AcceptedDifferences(
  val equivalent: List<String>,
  val knownLosses: List<KnownLoss> = emptyList(),
) {
  val all: List<String>
    get() = equivalent + knownLosses.flatMap { it.differences }
}

/** Keyed by `FormRoundTripCase.name`. */
private val FORM_ACCEPTED_DIFFERENCES: Map<String, AcceptedDifferences> =
  mapOf(
    "1. Simple Household Registration Form" to
      AcceptedDifferences(
        equivalent =
          listOf(
            // The serializer declares the spec version when the input has none.
            """+ /h:html/h:head/model/@odk:xforms-version="1.0.0"""",
            // <meta> is written last in the primary instance; no node is added or removed.
            """~ /h:html/h:head/model/instance/data[id=hh_registration] child order: [meta, respondent_name, household_members, registration_date] -> [respondent_name, household_members, registration_date, meta]""",
          )
      ),
    "2. Multi-Lingual Health & Nutrition Survey Form" to
      AcceptedDifferences(
        equivalent =
          listOf(
            // The serializer declares the spec version when the input has none.
            """+ /h:html/h:head/model/@odk:xforms-version="1.0.0"""",
            // <meta> is written last in the primary instance; no node is added or removed.
            """~ /h:html/h:head/model/instance/data[id=child_health_v2] child order: [meta, child_name, symptoms, summary_note] -> [child_name, symptoms, summary_note, meta]""",
            // A select is typed by its body control, and the ODK XForms spec ("Data Types") has no
            // select bind type, so the bind is written as a string. Parsing the output restores it.
            """~ /h:html/h:head/model/bind[nodeset=/data/symptoms]/@type: "select" -> "string"""",
            // The children of <model> are written in a fixed order; their order carries no meaning.
            """~ /h:html/h:head/model child order: [itext, instance, bind[nodeset=/data/meta/instanceID], bind[nodeset=/data/child_name], bind[nodeset=/data/symptoms], bind[nodeset=/data/summary_note]] -> [instance, itext, bind[nodeset=/data/meta/instanceID], bind[nodeset=/data/child_name], bind[nodeset=/data/symptoms], bind[nodeset=/data/summary_note]]""",
          )
      ),
    "3. Cascading Choice & Dynamic Itemset Form with Randomization & Rank" to
      AcceptedDifferences(
        equivalent =
          listOf(
            // The serializer declares the spec version when the input has none.
            """+ /h:html/h:head/model/@odk:xforms-version="1.0.0"""",
            // A select is typed by its body control, and the ODK XForms spec ("Data Types") has no
            // select bind type, so the bind is written as a string. Parsing the output restores it.
            """~ /h:html/h:head/model/bind[nodeset=/data/country]/@type: "select1" -> "string"""",
            """~ /h:html/h:head/model/bind[nodeset=/data/district]/@type: "select1" -> "string"""",
            """~ /h:html/h:head/model/bind[nodeset=/data/crop_priority]/@type: "rank" -> "string"""",
          )
      ),
    "4. Field Plot Monitoring Form with Repeat Groups, GeoConfig, Range & Upload" to
      AcceptedDifferences(
        equivalent =
          listOf(
            // The serializer declares the spec version when the input has none.
            """+ /h:html/h:head/model/@odk:xforms-version="1.0.0"""",
            // <meta> is written last in the primary instance; no node is added or removed.
            """~ /h:html/h:head/model/instance/data[id=bio_monitoring] child order: [meta, plot_center, canopy_cover, plot_photo, plot_count, subplot_group] -> [plot_center, canopy_cover, plot_photo, plot_count, subplot_group, meta]""",
            // The ODK XForms spec ("Bind Attributes") puts `orx:max-pixels` on <bind>; an
            // author-provided `max-pixels` on <upload> is read into `FieldBinding.max_pixels`
            // (when <bind> omits it) and written at the canonical spec location.
            """+ /h:html/h:head/model/bind[nodeset=/data/plot_photo]/@orx:max-pixels="2048"""",
            """- /h:html/h:body/upload[ref=/data/plot_photo]/@odk:max-pixels="2048"""",
            // Whole numbers are written without a fraction; the value is the same.
            """~ /h:html/h:body/input[ref=/data/plot_center]/@accuracyThreshold: "5.0" -> "5"""",
            """~ /h:html/h:body/input[ref=/data/plot_center]/@unacceptableAccuracyThreshold: "15.0" -> "15"""",
          )
      ),
    "5. Encrypted Longitudinal Entity Tracking Form with Actions" to
      AcceptedDifferences(
        equivalent =
          listOf(
            // The ODK XForms spec ("Submission Attributes") puts these in the OpenRosa namespace;
            // the
            // unprefixed spelling of the input is read and the spec spelling written.
            """- /h:html/h:head/model/submission/@auto-delete="true"""",
            """- /h:html/h:head/model/submission/@auto-send="true"""",
            """+ /h:html/h:head/model/submission/@orx:auto-delete="true"""",
            """+ /h:html/h:head/model/submission/@orx:auto-send="true"""",
            // The children of <model> are written in a fixed order; their order carries no meaning.
            """~ /h:html/h:head/model child order: [instance, bind[nodeset=/data/meta/instanceID], bind[nodeset=/data/tree_tag], bind[nodeset=/data/dbh_cm], bind[nodeset=/data/gps_point], submission, setvalue[ref=/data/dbh_cm], odk:setgeopoint[ref=/data/gps_point]] -> [instance, submission, bind[nodeset=/data/meta/instanceID], bind[nodeset=/data/tree_tag], bind[nodeset=/data/dbh_cm], bind[nodeset=/data/gps_point], setvalue[ref=/data/dbh_cm], odk:setgeopoint[ref=/data/gps_point]]""",
          ),
        knownLosses =
          listOf(
            // Requires a `.proto` field on `ModelDef` (e.g. `entities_version` or
            // `foreign_attributes`). `ModelDef.custom_extensions` is `google.protobuf.Any`, which
            // is excluded by client codecs and `ProtoFormsBoundaryTest`.
            KnownLoss(
              name = "model-entities-version",
              differences =
                listOf("""- /h:html/h:head/model/@entities:entities-version="2024.1.0""""),
            )
          ),
      ),
    "6. Compact SMS Survey Form" to
      AcceptedDifferences(
        equivalent =
          listOf(
            // The serializer declares the spec version when the input has none.
            """+ /h:html/h:head/model/@odk:xforms-version="1.0.0""""
          ),
        knownLosses =
          listOf(
            // `FieldBinding.sms_tag` stores the tag value, not which input attribute spelling
            // carried it (`jr:tag`, `jr:smsTag`, `odk:tag`, `tag`, `smsTag`), and always writes
            // `jr:smsTag`. Neither spelling matches the ODK XForms spec ("Compact Record
            // Representation"), which puts `odk:tag` on the instance node; preserving the source
            // spelling requires a `.proto` field (or migrating compact SMS output to instance-node
            // `odk:tag`).
            KnownLoss(
              name = "bind-sms-tag-attribute-renamed",
              differences =
                listOf(
                  """- /h:html/h:head/model/bind[nodeset=/data/clinic_code]/@jr:tag="cc"""",
                  """+ /h:html/h:head/model/bind[nodeset=/data/clinic_code]/@jr:smsTag="cc"""",
                  """- /h:html/h:head/model/bind[nodeset=/data/cases_count]/@jr:tag="cnt"""",
                  """+ /h:html/h:head/model/bind[nodeset=/data/cases_count]/@jr:smsTag="cnt"""",
                ),
            )
          ),
      ),
    "7. Constructs ProtoForms Does Not Model" to
      AcceptedDifferences(
        equivalent =
          listOf(
            // The children of <model> are written in a fixed order; their order carries no meaning.
            """~ /h:html/h:head/model child order: [itext, instance, bind[nodeset=/data/asset_code], bind[nodeset=/data/access_pin], bind[nodeset=/data/asset_photo]] -> [instance, itext, bind[nodeset=/data/asset_code], bind[nodeset=/data/access_pin], bind[nodeset=/data/asset_photo]]"""
          ),
        knownLosses =
          listOf(
            // Requires a `.proto` field on `ModelDef` (e.g. `xforms_version`); `FormDef.version`
            // holds `<data version>`, so the serializer currently emits `"1.0.0"`.
            KnownLoss(
              name = "model-xforms-version-overwritten",
              differences =
                listOf("""~ /h:html/h:head/model/@odk:xforms-version: "1.2.0" -> "1.0.0""""),
            ),
            // Requires a `.proto` field on `LocalizedString` (e.g. `map<string, string>
            // extra_forms`); only the default form and `short`, `guidance`, `image`, `big-image`,
            // `audio`, and `video` are modeled in `translation.proto`.
            KnownLoss(
              name = "itext-value-unknown-form",
              differences =
                listOf(
                  """- /h:html/h:head/model/itext/translation[lang=English]/text[id=asset_code:label]/value[form=markdown]"""
                ),
            ),
            // Requires a `.proto` schema addition (`DataType.TYPE_BARCODE` in `types.proto` or a
            // raw type field on `FieldBinding`); `barcode` currently maps to `TYPE_STRING`.
            KnownLoss(
              name = "bind-type-barcode",
              differences =
                listOf(
                  """~ /h:html/h:head/model/bind[nodeset=/data/asset_code]/@type: "barcode" -> "string""""
                ),
            ),
            // Requires `repeated ForeignAttribute foreign_attributes` on `ControlDef` (and
            // similarly `GroupDef` / `RepeatDef`) in `view_def.proto`. Only `FieldBinding` carries
            // `foreign_attributes`; `ControlDef.custom_extensions` is `google.protobuf.Any`, which
            // is excluded by client codecs and `ProtoFormsBoundaryTest`.
            KnownLoss(
              name = "control-unknown-attribute",
              differences = listOf("""- /h:html/h:body/input[ref=/data/asset_code]/@rows="3""""),
            ),
            // Requires a `.proto` schema addition in `view_def.proto` (e.g. a raw XML variant on
            // `ViewComponent.component` or `ControlType.CONTROL_SECRET`); unmodeled body elements
            // are currently skipped with their subtree.
            KnownLoss(
              name = "body-unknown-element",
              differences = listOf("""- /h:html/h:body/secret[ref=/data/access_pin]"""),
            ),
          ),
      ),
  )

/** Keyed by `RecordRoundTripCase.name`. */
private val RECORD_ACCEPTED_DIFFERENCES: Map<String, AcceptedDifferences> =
  mapOf(
    "Record 1: Simple Household Registration Submission" to
      AcceptedDifferences(equivalent = emptyList()),
    "Record 2: Multi-Select & Nested Group Submission" to
      AcceptedDifferences(equivalent = emptyList()),
    "Record 3: Complex Biodiversity Plot Submission with Nested Repeat Groups & Geospatial" to
      AcceptedDifferences(
        equivalent =
          listOf(
            // Whole decimals are written without a fraction; the value is the same.
            """~ /data/subplot_group/tree_repeat[2]/height_m/text(): "48.0" -> "48""""
          )
      ),
    "Record 4: Schema-less Geospatial Trace & Shape Submission" to
      AcceptedDifferences(
        equivalent =
          listOf(
            // Whole altitudes and accuracies are written without a fraction; the value is the same.
            """~ /data/river_transect/text(): "-3.1 35.1 1200 3.5; -3.2 35.2 1205 4.0" -> "-3.1 35.1 1200 3.5; -3.2 35.2 1205 4"""",
            """~ /data/park_boundary/text(): "-3.1 35.1 1200 3.0; -3.1 35.5 1210 3.0; -3.5 35.5 1220 3.0; -3.1 35.1 1200 3.0" -> "-3.1 35.1 1200 3; -3.1 35.5 1210 3; -3.5 35.5 1220 3; -3.1 35.1 1200 3"""",
          )
      ),
  )

/**
 * A form built from constructs ProtoForms does not model directly, so that any loss is recorded in
 * [FORM_ACCEPTED_DIFFERENCES] instead of going unseen: a declared `odk:xforms-version` other than
 * the one the serializer writes, an itext `<value>` with an unknown `form`, an unprefixed unknown
 * `<bind>` attribute (`saveIncomplete`, now preserved via `FieldBinding.foreign_attributes`), the
 * `barcode` bind type, an unknown control attribute, and a body element that is not a modeled
 * control (`<secret>`, a W3C XForms 1.0 form control).
 *
 * The translation is marked `default="true()"` on purpose. Without it the serializer adds the
 * attribute, and the second parse then differs from the first (`is_default`), which fails the
 * stability test.
 */
internal val UNMODELED_CONSTRUCTS_FORM_XML =
  """
  <?xml version="1.0" encoding="UTF-8"?>
  <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml" xmlns:jr="http://openrosa.org/javarosa" xmlns:odk="http://www.opendatakit.org/xforms" xmlns:orx="http://openrosa.org/xforms">
    <h:head>
      <h:title>Asset Check</h:title>
      <model odk:xforms-version="1.2.0">
        <itext>
          <translation lang="English" default="true()">
            <text id="asset_code:label">
              <value>Asset code</value>
              <value form="markdown">**Asset** code</value>
            </text>
          </translation>
        </itext>
        <instance>
          <data id="asset_check" version="1">
            <asset_code/>
            <access_pin/>
            <asset_photo/>
          </data>
        </instance>
        <bind nodeset="/data/asset_code" type="barcode" saveIncomplete="true()"/>
        <bind nodeset="/data/access_pin" type="string"/>
        <bind nodeset="/data/asset_photo" type="binary" orx:max-pixels="1024"/>
      </model>
    </h:head>
    <h:body>
      <input ref="/data/asset_code" rows="3">
        <label ref="jr:itext('asset_code:label')"/>
      </input>
      <secret ref="/data/access_pin">
        <label>Access PIN</label>
      </secret>
      <upload ref="/data/asset_photo" mediatype="image/*">
        <label>Asset photo</label>
      </upload>
    </h:body>
  </h:html>
  """
    .trimIndent()

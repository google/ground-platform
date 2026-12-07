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
package org.openforis.collectone.core.forms.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer
import org.openforis.collectone.core.forms.ui.compact.CompactFormItem
import org.openforis.collectone.core.forms.ui.compact.CompactFormLayoutState
import org.openforis.collectone.core.forms.ui.compact.CompactQuestionStatus
import org.openforis.collectone.core.forms.ui.compact.buildCompactFormBlocks
import org.openforis.collectone.core.forms.ui.compact.buildCompactFormItems
import org.openforis.collectone.core.forms.ui.compact.compactFormProgress
import org.openforis.collectone.core.forms.ui.compact.compactQuestionNumbers
import org.openforis.collectone.core.forms.ui.compact.compactQuestionStatus
import org.openforis.collectone.core.forms.ui.resources.Res
import org.openforis.collectone.core.forms.ui.resources.forms_review_and_submit

class CompactFormRunnerTest {

  private val formXml =
    """
    <h:html xmlns="http://www.w3.org/2002/xforms"
            xmlns:h="http://www.w3.org/1999/xhtml"
            xmlns:jr="http://openrosa.org/javarosa">
      <h:head>
        <h:title>Compact Layout</h:title>
        <model>
          <instance>
            <data id="compact" version="1">
              <species/>
              <height_m/>
              <giant_notes/>
              <site>
                <soil/>
                <slope/>
              </site>
              <branches>
                <branch_length_m/>
              </branches>
            </data>
          </instance>
          <bind nodeset="/data/species" type="string" required="true()"/>
          <bind nodeset="/data/height_m" type="decimal" constraint=". &gt; 0" jr:constraintMsg="Height must be positive"/>
          <bind nodeset="/data/giant_notes" type="string" relevant="/data/height_m &gt;= 20"/>
          <bind nodeset="/data/site/soil" type="string"/>
          <bind nodeset="/data/site/slope" type="string"/>
          <bind nodeset="/data/branches/branch_length_m" type="decimal"/>
        </model>
      </h:head>
      <h:body>
        <input ref="/data/species"><label>Tree Species</label></input>
        <input ref="/data/height_m"><label>Height (meters)</label></input>
        <input ref="/data/giant_notes"><label>Giant Baobab Notes</label></input>
        <group ref="/data/site" appearance="field-list">
          <label>Site</label>
          <input ref="/data/site/soil"><label>Soil</label></input>
          <input ref="/data/site/slope"><label>Slope</label></input>
        </group>
        <group ref="/data/branches">
          <label>Branch Measurements</label>
          <repeat nodeset="/data/branches">
            <input ref="/data/branches/branch_length_m"><label>Branch Length (m)</label></input>
          </repeat>
        </group>
      </h:body>
    </h:html>
    """
      .trimIndent()

  private fun controller() =
    FormRunnerViewModel(formDef = XFormsXmlSerializer.deserializeFormDef(formXml))

  private fun questionPaths(controller: FormRunnerViewModel) =
    buildCompactFormItems(controller.steps).filterIsInstance<CompactFormItem.Question>().map {
      it.step.stepKey
    }

  @Test
  fun buildCompactFormItems_flattensFieldListGroupsAndDropsReviewStep() {
    val controller = controller()
    val items = buildCompactFormItems(controller.steps)

    // Questions, a heading for the field-list group with its two questions, then the repeat hub.
    // /data/giant_notes is not relevant yet.
    assertEquals(
      listOf("/data/species", "/data/height_m", "/data/site/soil", "/data/site/slope"),
      questionPaths(controller),
    )
    val heading = assertIs<CompactFormItem.GroupHeading>(items[2])
    assertEquals(FormUiText.Verbatim("Site"), heading.step.title)
    assertIs<CompactFormItem.RepeatHub>(items.last())

    // The controller still ends with the "Review & submit" step (submission relies on it), but the
    // compact stack has no entry for it.
    val review = assertIs<FormWizardStep.SummaryStep>(controller.steps.last())
    assertEquals(FormUiText.Resource(Res.string.forms_review_and_submit), review.title)
    assertTrue(
      items.none {
        val step =
          when (it) {
            is CompactFormItem.Question -> it.step
            is CompactFormItem.GroupHeading -> it.step
            is CompactFormItem.RepeatHub -> it.step
          }
        step.stepKey == review.stepKey || step.title == review.title
      }
    )
  }

  @Test
  fun buildCompactFormItems_followsRelevance() {
    val controller = controller()
    controller.updateDouble("/data/height_m", 25.0)
    assertTrue("/data/giant_notes" in questionPaths(controller))
    controller.updateDouble("/data/height_m", 5.0)
    assertFalse("/data/giant_notes" in questionPaths(controller))
  }

  @Test
  fun compactQuestionStatus_reflectsValueSkipAndValidation() {
    val controller = controller()
    fun control(path: String) =
      buildCompactFormItems(controller.steps)
        .filterIsInstance<CompactFormItem.Question>()
        .first { it.step.stepKey == path }
        .step
        .control

    // Empty required question is pending (not invalid) until the collector tries to submit.
    assertEquals(
      CompactQuestionStatus.PENDING,
      compactQuestionStatus(control("/data/species"), isSkipped = false),
    )
    // A required question can't be skipped.
    assertEquals(
      CompactQuestionStatus.PENDING,
      compactQuestionStatus(control("/data/species"), isSkipped = true),
    )
    // Optional empty question marked skipped.
    assertEquals(
      CompactQuestionStatus.SKIPPED,
      compactQuestionStatus(control("/data/height_m"), isSkipped = true),
    )
    // A value wins over a stale skip mark.
    controller.updateDouble("/data/height_m", 12.0)
    assertEquals(
      CompactQuestionStatus.ANSWERED,
      compactQuestionStatus(control("/data/height_m"), isSkipped = true),
    )
    // A value violating its constraint is invalid.
    controller.updateDouble("/data/height_m", -3.0)
    assertEquals(
      CompactQuestionStatus.INVALID,
      compactQuestionStatus(control("/data/height_m"), isSkipped = false),
    )
  }

  @Test
  fun compactFormProgress_countsEveryStatus() {
    val controller = controller()
    val layout = CompactFormLayoutState()
    controller.updateString("/data/species", "Adansonia digitata")
    layout.skip("/data/site/soil")
    controller.updateDouble("/data/height_m", -1.0)

    val progress = compactFormProgress(buildCompactFormItems(controller.steps), layout::isSkipped)
    assertEquals(1, progress.answered)
    assertEquals(1, progress.skipped)
    assertEquals(1, progress.invalid)
    assertEquals(1, progress.pending) // /data/site/slope
    // Four question cards; the "Review & Submit" step is not counted in `n of m answered`.
    assertEquals(4, progress.total)
    assertEquals(0.5f, progress.fraction)
  }

  @Test
  fun layoutState_tracksExpansionAndSkips() {
    val layout = CompactFormLayoutState(initiallyExpandAll = false)
    assertFalse(layout.isExpanded("/data/species"))
    layout.toggle("/data/species")
    assertTrue(layout.isExpanded("/data/species"))

    layout.skip("/data/height_m")
    assertTrue(layout.isSkipped("/data/height_m"))
    assertFalse(layout.isExpanded("/data/height_m"))
    layout.unskip("/data/height_m")
    assertFalse(layout.isSkipped("/data/height_m"))

    layout.expandAll(listOf("/data/a", "/data/b"))
    assertTrue(layout.isExpanded("/data/a") && layout.isExpanded("/data/b"))
    layout.collapseAll(listOf("/data/a", "/data/b"))
    assertFalse(layout.isExpanded("/data/a") || layout.isExpanded("/data/b"))

    // Both the read-only preview and interactive sessions start with every card expanded.
    assertTrue(CompactFormLayoutState().isExpanded("/data/anything"))
    assertTrue(CompactFormLayoutState(initiallyExpandAll = true).isExpanded("/data/anything"))
  }

  @Test
  fun layoutState_autoCollapsesOnceWhenQuestionBecomesAnswered() {
    val layout = CompactFormLayoutState(autoCollapseOnAnswer = true)
    val path = "/data/species"
    assertTrue(layout.isExpanded(path))

    // The first status seen never collapses, even if it's already answered (defaults, calculated).
    assertFalse(layout.onStatusChanged("/data/prefilled", CompactQuestionStatus.ANSWERED))
    assertTrue(layout.isExpanded("/data/prefilled"))

    // Pending → pending keeps the card open; pending → answered collapses it.
    assertFalse(layout.onStatusChanged(path, CompactQuestionStatus.PENDING))
    assertFalse(layout.onStatusChanged(path, CompactQuestionStatus.PENDING))
    assertTrue(layout.isExpanded(path))
    assertTrue(layout.onStatusChanged(path, CompactQuestionStatus.ANSWERED))
    assertFalse(layout.isExpanded(path))

    // A manual re-open wins: an unchanged answered status doesn't collapse the card again.
    layout.toggle(path)
    assertTrue(layout.isExpanded(path))
    assertFalse(layout.onStatusChanged(path, CompactQuestionStatus.ANSWERED))
    assertTrue(layout.isExpanded(path))

    // Clearing the answer and re-answering is a new transition, so it collapses once more.
    assertFalse(layout.onStatusChanged(path, CompactQuestionStatus.PENDING))
    assertTrue(layout.isExpanded(path))
    assertTrue(layout.onStatusChanged(path, CompactQuestionStatus.ANSWERED))
    assertFalse(layout.isExpanded(path))

    // Invalid → answered also counts as becoming answered.
    assertFalse(layout.onStatusChanged("/data/height_m", CompactQuestionStatus.INVALID))
    assertTrue(layout.onStatusChanged("/data/height_m", CompactQuestionStatus.ANSWERED))
    assertFalse(layout.isExpanded("/data/height_m"))

    // When an auto-collapsed card's answer is cleared (e.g. pruned by a cascading select parent
    // change), it re-expands so the collector sees the refreshed choices right away.
    assertFalse(layout.onStatusChanged("/data/height_m", CompactQuestionStatus.PENDING))
    assertTrue(layout.isExpanded("/data/height_m"))
  }

  @Test
  fun layoutState_withoutAutoCollapse_keepsAnsweredCardsExpanded() {
    val readOnly = CompactFormLayoutState(autoCollapseOnAnswer = false)
    assertFalse(readOnly.onStatusChanged("/data/species", CompactQuestionStatus.PENDING))
    assertFalse(readOnly.onStatusChanged("/data/species", CompactQuestionStatus.ANSWERED))
    assertTrue(readOnly.isExpanded("/data/species"))
  }

  @Test
  fun compactQuestionNumbers_assignsOneBasedIndicesInDisplayOrder() {
    val controller = controller()
    controller.addRepeatInstanceAndOpen("/data/branches")
    controller.addRepeatInstanceAndOpen("/data/branches")

    val items = buildCompactFormItems(controller.steps)
    val numbers = compactQuestionNumbers(buildCompactFormBlocks(items))

    assertEquals(
      mapOf(
        "/data/species" to 1,
        "/data/height_m" to 2,
        "/data/site/soil" to 3,
        "/data/site/slope" to 4,
        "/data/branches[1]/branch_length_m" to 5,
        "/data/branches[2]/branch_length_m" to 6,
      ),
      numbers,
    )

    // Filtering out the leading question shifts numbering so the first visible card stays 1.
    val filtered = items.filter {
      it !is CompactFormItem.Question || it.step.stepKey != "/data/species"
    }
    val filteredNumbers = compactQuestionNumbers(buildCompactFormBlocks(filtered))
    assertEquals(1, filteredNumbers["/data/height_m"])
    assertEquals(2, filteredNumbers["/data/site/soil"])
    assertEquals(3, filteredNumbers["/data/site/slope"])
    assertEquals(4, filteredNumbers["/data/branches[1]/branch_length_m"])
    assertEquals(5, filteredNumbers["/data/branches[2]/branch_length_m"])
    assertNull(filteredNumbers["/data/species"])

    // Answering question 2 keeps its index (and inserts conditional giant_notes right after it).
    controller.updateDouble("/data/height_m", 25.0)
    val withConditional =
      compactQuestionNumbers(buildCompactFormBlocks(buildCompactFormItems(controller.steps)))
    assertEquals(1, withConditional["/data/species"])
    assertEquals(2, withConditional["/data/height_m"])
    assertEquals(3, withConditional["/data/giant_notes"])
    assertEquals(4, withConditional["/data/site/soil"])
    assertEquals(5, withConditional["/data/site/slope"])
    assertEquals(6, withConditional["/data/branches[1]/branch_length_m"])
    assertEquals(7, withConditional["/data/branches[2]/branch_length_m"])
  }

  @Test
  fun variantIncompatibility_marksQuestionsSkipped_andSkipsRequiredValidationOnVariant() {
    val formDef = variantFallbackFormDef()

    fun control(c: FormRunnerViewModel, path: String) =
      buildCompactFormItems(c.steps)
        .filterIsInstance<CompactFormItem.Question>()
        .first { it.step.stepKey == path }
        .step
        .control

    // 1. Mobile supports all four field types, so unanswered required GPS and photo block finalize.
    val mobileController = FormRunnerViewModel(formDef = formDef, variant = FormVariant.MOBILE)
    mobileController.updateString("/data/species", "Baobab")
    assertNull(
      incompatibleQuestionTypeForVariant(
        control(mobileController, "/data/gps_point"),
        FormVariant.MOBILE,
      )
    )
    assertNull(
      incompatibleQuestionTypeForVariant(
        control(mobileController, "/data/tree_photo"),
        FormVariant.MOBILE,
      )
    )
    val mobileResult =
      assertIs<FinalizationResult.ValidationFailure>(mobileController.finalizeForm())
    assertEquals(
      setOf("/data/gps_point", "/data/tree_photo"),
      mobileResult.errors.map { it.fieldPath }.toSet(),
    )

    // 2. Web allows both GPS-only and map-enabled geometry (drawn on the web map without GPS
    // lock) as well as photo uploads, so all required fields remain active.
    val webController = FormRunnerViewModel(formDef = formDef, variant = FormVariant.WEB)
    webController.updateString("/data/species", "Baobab")
    assertNull(
      incompatibleQuestionTypeForVariant(control(webController, "/data/gps_point"), FormVariant.WEB)
    )
    assertEquals(
      CompactQuestionStatus.PENDING,
      compactQuestionStatus(
        control(webController, "/data/gps_point"),
        isSkipped = false,
        variant = FormVariant.WEB,
      ),
    )
    assertNull(
      incompatibleQuestionTypeForVariant(control(webController, "/data/map_point"), FormVariant.WEB)
    )
    assertNull(
      incompatibleQuestionTypeForVariant(
        control(webController, "/data/tree_photo"),
        FormVariant.WEB,
      )
    )
    val webResult = assertIs<FinalizationResult.ValidationFailure>(webController.finalizeForm())
    assertEquals(
      setOf("/data/gps_point", "/data/tree_photo"),
      webResult.errors.map { it.fieldPath }.toSet(),
    )

    // 3. Google Earth skips all geometry and media upload fields, allowing submission once
    // compatible required fields are answered.
    assertGoogleEarthVariantSkipsIncompatibleQuestions(formDef, ::control)
  }

  private fun assertGoogleEarthVariantSkipsIncompatibleQuestions(
    formDef: openforis.collectone.v1.forms.FormDef,
    control:
      (
        FormRunnerViewModel,
        String,
      ) -> org.openforis.collectone.core.forms.model.ComponentState.ControlState,
  ) {
    val earthController = FormRunnerViewModel(formDef = formDef, variant = FormVariant.GOOGLE_EARTH)
    earthController.updateString("/data/species", "Baobab")
    assertEquals(
      IncompatibleQuestionType.LOCATION,
      incompatibleQuestionTypeForVariant(
        control(earthController, "/data/gps_point"),
        FormVariant.GOOGLE_EARTH,
      ),
    )
    assertEquals(
      IncompatibleQuestionType.LOCATION,
      incompatibleQuestionTypeForVariant(
        control(earthController, "/data/map_point"),
        FormVariant.GOOGLE_EARTH,
      ),
    )
    assertEquals(
      IncompatibleQuestionType.PHOTO,
      incompatibleQuestionTypeForVariant(
        control(earthController, "/data/tree_photo"),
        FormVariant.GOOGLE_EARTH,
      ),
    )
    val earthProgress =
      compactFormProgress(
        buildCompactFormItems(earthController.steps),
        isSkipped = { false },
        variant = FormVariant.GOOGLE_EARTH,
      )
    assertEquals(1, earthProgress.answered)
    assertEquals(3, earthProgress.skipped)
    assertEquals(0, earthProgress.pending)
    assertIs<FinalizationResult.Success>(earthController.finalizeForm())
  }

  private fun variantFallbackFormDef() =
    XFormsXmlSerializer.deserializeFormDef(
      """
      <h:html xmlns="http://www.w3.org/2002/xforms"
              xmlns:h="http://www.w3.org/1999/xhtml">
        <h:head>
          <h:title>Variant Fallback</h:title>
          <model>
            <instance>
              <data id="variant_fallback" version="1">
                <species/>
                <gps_point/>
                <map_point/>
                <tree_photo/>
              </data>
            </instance>
            <bind nodeset="/data/species" type="string" required="true()"/>
            <bind nodeset="/data/gps_point" type="geopoint" required="true()"/>
            <bind nodeset="/data/map_point" type="geopoint"/>
            <bind nodeset="/data/tree_photo" type="binary" required="true()"/>
          </model>
        </h:head>
        <h:body>
          <input ref="/data/species"><label>Species</label></input>
          <input ref="/data/gps_point"><label>GPS Stake</label></input>
          <input ref="/data/map_point" appearance="placement-map"><label>Map Pin</label></input>
          <upload ref="/data/tree_photo" mediatype="image/*"><label>Tree Photo</label></upload>
        </h:body>
      </h:html>
      """
        .trimIndent()
    )
}

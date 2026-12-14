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
package org.openforis.collectone.app.domain.importer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.seed.FormEditorSamples
import org.openforis.collectone.app.data.seed.SampleSurveysData
import org.openforis.collectone.app.data.seed.SurveyEditorSamples
import org.openforis.collectone.app.domain.exporter.publishedFormXml
import org.openforis.collectone.app.domain.exporter.toEditorDataset
import org.openforis.collectone.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.app.domain.model.editor.DateRule
import org.openforis.collectone.app.domain.model.editor.EditorChoice
import org.openforis.collectone.app.domain.model.editor.EditorChoiceImage
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorRelevance
import org.openforis.collectone.app.domain.model.editor.EditorSection
import org.openforis.collectone.app.domain.model.editor.RelevanceOperator
import org.openforis.collectone.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.app.domain.model.editor.TextPattern
import org.openforis.collectone.app.domain.validation.FormEditorValidator
import org.openforis.collectone.core.forms.media.ChoiceImages
import org.openforis.collectone.ui.WorkbenchExampleForm

/** `EditorForm` → published XForms XML → [FormImport] → the same Form. */
class FormImportRoundTripTest {
  private fun roundTrip(form: EditorForm): EditorForm {
    val draft = SurveyEditorSamples.draft()
    val entry = SurveyEditorForm("f1", form)
    val xml = draft.copy(forms = listOf(entry)).publishedFormXml(entry)
    return assertNotNull(FormImport.fromXml(xml, form.formId, availability = form.availability))
      .form
  }

  private fun assertSameQuestions(expected: EditorForm, actual: EditorForm) {
    assertEquals(expected.formId, actual.formId)
    assertEquals(expected.title, actual.title)
    assertEquals(expected.questions.map { it.name }, actual.questions.map { it.name })
    assertEquals(expected.questions.map { it.label }, actual.questions.map { it.label })
    assertEquals(expected.questions.map { it.type }, actual.questions.map { it.type })
    assertEquals(expected.questions.map { it.required }, actual.questions.map { it.required })
    assertEquals(
      expected.questions.map { it.choiceDatasetId },
      actual.questions.map { it.choiceDatasetId },
    )
    assertEquals(
      expected.questions.map { it.allowAddEntity },
      actual.questions.map { it.allowAddEntity },
    )
    assertEquals(
      expected.questions.map { q -> q.choices.map { it.value to it.label } },
      actual.questions.map { q -> q.choices.map { it.value to it.label } },
    )
    assertEquals(
      expected.questions.map { q -> q.choices.map { it.colorHex } },
      actual.questions.map { q -> q.choices.map { it.colorHex } },
    )
    assertEquals(
      expected.questions.map { q -> q.choices.map { it.image } },
      actual.questions.map { q -> q.choices.map { it.image } },
    )
  }

  @Test
  fun shadeTreeVisit_survivesTheRoundTrip() {
    val expected = FormEditorSamples.shadeTreeVisit()
    val actual = roundTrip(expected)
    assertSameQuestions(expected, actual)
    // Relevance is re-linked by question name → key.
    val byName = actual.questions.associateBy { it.name }
    val count = byName.getValue("shade_tree_count")
    assertEquals(byName.getValue("has_shade_trees").key, count.relevance?.sourceQuestionKey)
    assertEquals(RelevanceOperator.EQUALS, count.relevance?.operator)
    assertEquals("yes", count.relevance?.value)
    val pestNotes = byName.getValue("pest_notes")
    assertEquals(byName.getValue("observed_issues").key, pestNotes.relevance?.sourceQuestionKey)
    assertEquals(RelevanceOperator.INCLUDES, pestNotes.relevance?.operator)
    assertEquals("pests", pestNotes.relevance?.value)
    assertNull(byName.getValue("visit_date").relevance)
    assertEquals("Stand near the center of the plot.", byName.getValue("farm_location").hint)
  }

  @Test
  fun parcelBoundaryCheck_survivesTheRoundTrip() {
    val expected = FormEditorSamples.parcelBoundaryCheck()
    assertSameQuestions(expected, roundTrip(expected))
  }

  @Test
  fun videoAndAudioUploads_importAsPhotoQuestionsWithANote() {
    // Forms saved before video and audio questions were removed still open in the editor.
    val xml =
      """
      <?xml version="1.0"?>
      <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml">
        <h:head>
          <h:title>Old media</h:title>
          <model>
            <instance><data id="old_media"><clip/><note/><leaf/></data></instance>
            <bind nodeset="/data/clip" type="binary"/>
            <bind nodeset="/data/note" type="binary"/>
            <bind nodeset="/data/leaf" type="binary"/>
          </model>
        </h:head>
        <h:body>
          <upload ref="/data/clip" mediatype="video/*"><label>Clip</label></upload>
          <upload ref="/data/note" mediatype="audio/*"><label>Voice note</label></upload>
          <upload ref="/data/leaf" mediatype="image/*"><label>Leaf</label></upload>
        </h:body>
      </h:html>
      """
        .trimIndent()

    val imported = assertNotNull(FormImport.fromXml(xml, "old_media"))

    assertEquals(listOf("clip", "note", "leaf"), imported.form.questions.map { it.name })
    assertTrue(imported.form.questions.all { it.type == EditorQuestionType.PHOTO })
    assertEquals(
      listOf(
        "\"Clip\" uploads \"video/*\"; imported as Photo.",
        "\"Voice note\" uploads \"audio/*\"; imported as Photo.",
      ),
      imported.notes,
    )
  }

  @Test
  fun derivedSampleForms_areStableAcrossPublishAndImport() {
    for (survey in SampleSurveysData.defaultSampleSurveys()) {
      for (form in SampleSurveysData.formsForSurvey(survey.id)) {
        val def = SampleSurveysData.builtInFallbackFormForForm(form)
        val imported =
          assertNotNull(FormImport.fromFormDefinition(def, form.id, form.title), form.id).form
        assertSameQuestions(imported, roundTrip(imported))
      }
    }
  }

  @Test
  fun datasetBackedSelectOneAndSelectMultiple_importWithChoiceDatasetIdAndRoundTrip() {
    val draft = SurveyEditorSamples.draft()
    val base = FormEditorSamples.shadeTreeVisit()
    val withDatasetChoices =
      base.copy(
        questions =
          base.questions.map { q ->
            when (q.name) {
              "has_shade_trees" ->
                q.copy(choiceDatasetId = "farmers", allowAddEntity = true, choices = emptyList())
              "observed_issues" -> q.copy(choiceDatasetId = "tree_species", choices = emptyList())
              else -> q
            }
          }
      )
    val entry = SurveyEditorForm("f1", withDatasetChoices)
    val catalog = draft.datasets.map { it.toEditorDataset(entry.key) }
    val xml = draft.copy(forms = listOf(entry)).publishedFormXml(entry)
    val imported = assertNotNull(FormImport.fromXml(xml, withDatasetChoices.formId)).form
    val byName = imported.questions.associateBy { it.name }
    assertEquals("farmers", byName.getValue("has_shade_trees").choiceDatasetId)
    assertEquals(true, byName.getValue("has_shade_trees").allowAddEntity)
    assertEquals(
      ChoiceSource.DATA_TABLE,
      byName.getValue("has_shade_trees").effectiveChoiceSource(catalog),
    )
    assertEquals("tree_species", byName.getValue("observed_issues").choiceDatasetId)
    assertEquals(false, byName.getValue("observed_issues").allowAddEntity)
    assertEquals(
      ChoiceSource.DATA_TABLE,
      byName.getValue("observed_issues").effectiveChoiceSource(catalog),
    )
  }

  @Test
  fun forestStructureDisplayLogic_importsRelativeSelectedOnSelectOneWithoutWarnings() {
    val imported = assertNotNull(FormImport.fromXml(forestStructureDisplayLogicXml))
    assertEquals(emptyList(), imported.notes)
    assertEquals(emptyList(), FormEditorValidator.validate(imported.form))
    val byName = imported.form.questions.associateBy { it.name }

    val expectedRules =
      listOf(
        Triple("OtherHabitatDescription", "Habitat", "OTR"),
        Triple("EvidenceOfLoggingDescription", "EvidenceOfLogging", "Y"),
        Triple("EvidenceOfFireDescription", "EvidenceOfFire", "Y"),
        Triple("EvidenceOfGrazingDescription", "EvidenceOfGrazing", "Y"),
      )
    for ((targetName, sourceName, expectedValue) in expectedRules) {
      val relevance = byName.getValue(targetName).relevance
      assertEquals(byName.getValue(sourceName).key, relevance?.sourceQuestionKey)
      assertEquals(RelevanceOperator.EQUALS, relevance?.operator)
      assertEquals(expectedValue, relevance?.value)
    }
  }

  private val forestStructureDisplayLogicXml: String =
    """
    <?xml version="1.0"?>
    <h:html xmlns="http://www.w3.org/2002/xforms"
            xmlns:h="http://www.w3.org/1999/xhtml"
            xmlns:jr="http://openrosa.org/javarosa">
      <h:head>
        <h:title>Forest Structure Form</h:title>
        <model>
          <itext>
            <translation lang="English">
              <text id="habitat"><value>Habitat</value></text>
              <text id="other_describe"><value>Other (describe)</value></text>
              <text id="other_habitat_description"><value>Describe other habitat</value></text>
              <text id="evidence_of_logging"><value>Evidence of logging</value></text>
              <text id="evidence_of_logging_description"><value>Describe logging evidence</value></text>
              <text id="evidence_of_fire"><value>Evidence of fire/burning</value></text>
              <text id="evidence_of_fire_description"><value>Describe fire/burning evidence</value></text>
              <text id="evidence_of_grazing"><value>Evidence of grazing</value></text>
              <text id="evidence_of_grazing_description"><value>Describe grazing evidence</value></text>
              <text id="yes"><value>Yes</value></text>
              <text id="no"><value>No</value></text>
            </translation>
          </itext>
          <instance>
            <Data id="ForestStructure">
              <Habitat/>
              <OtherHabitatDescription/>
              <EvidenceOfLogging/>
              <EvidenceOfLoggingDescription/>
              <EvidenceOfFire/>
              <EvidenceOfFireDescription/>
              <EvidenceOfGrazing/>
              <EvidenceOfGrazingDescription/>
            </Data>
          </instance>
          <bind nodeset="Habitat" type="select1" required="false()"/>
          <bind nodeset="OtherHabitatDescription" type="string" required="false()" relevant="selected(../Habitat, 'OTR')"/>
          <bind nodeset="EvidenceOfLogging" type="select1" required="false()"/>
          <bind nodeset="EvidenceOfLoggingDescription" type="string" required="false()" relevant="selected(../EvidenceOfLogging, 'Y')"/>
          <bind nodeset="EvidenceOfFire" type="select1" required="false()"/>
          <bind nodeset="EvidenceOfFireDescription" type="string" required="false()" relevant="selected(../EvidenceOfFire, 'Y')"/>
          <bind nodeset="EvidenceOfGrazing" type="select1" required="false()"/>
          <bind nodeset="EvidenceOfGrazingDescription" type="string" required="false()" relevant="selected(../EvidenceOfGrazing, 'Y')"/>
        </model>
      </h:head>
      <h:body>
        <group>
          <select1 ref="Habitat">
            <label ref="jr:itext('habitat')"/>
            <item><label ref="jr:itext('other_describe')"/><value>OTR</value></item>
          </select1>
          <input ref="OtherHabitatDescription">
            <label ref="jr:itext('other_habitat_description')"/>
          </input>
        </group>
        <select1 ref="EvidenceOfLogging">
          <label ref="jr:itext('evidence_of_logging')"/>
          <item><label ref="jr:itext('yes')"/><value>Y</value></item>
          <item><label ref="jr:itext('no')"/><value>N</value></item>
        </select1>
        <input ref="EvidenceOfLoggingDescription">
          <label ref="jr:itext('evidence_of_logging_description')"/>
        </input>
        <select1 ref="EvidenceOfFire">
          <label ref="jr:itext('evidence_of_fire')"/>
          <item><label ref="jr:itext('yes')"/><value>Y</value></item>
          <item><label ref="jr:itext('no')"/><value>N</value></item>
        </select1>
        <input ref="EvidenceOfFireDescription">
          <label ref="jr:itext('evidence_of_fire_description')"/>
        </input>
        <select1 ref="EvidenceOfGrazing">
          <label ref="jr:itext('evidence_of_grazing')"/>
          <item><label ref="jr:itext('yes')"/><value>Y</value></item>
          <item><label ref="jr:itext('no')"/><value>N</value></item>
        </select1>
        <input ref="EvidenceOfGrazingDescription">
          <label ref="jr:itext('evidence_of_grazing_description')"/>
        </input>
      </h:body>
    </h:html>
    """
      .trimIndent()

  @Test
  fun validationAndCustomRootRelevance_importCleanlyAndRoundTrip() {
    val xml =
      """
      <?xml version="1.0"?>
      <h:html xmlns="http://www.w3.org/2002/xforms"
              xmlns:h="http://www.w3.org/1999/xhtml"
              xmlns:jr="http://openrosa.org/javarosa">
        <h:head>
          <h:title>Household Survey</h:title>
          <model>
            <instance>
              <HouseholdSurvey id="HouseholdSurvey1">
                <SurveyorCode/>
                <SurveyorID/>
                <HeadOfHouseholdAge/>
                <ChildBirthdate/>
                <ChildColors/>
                <Email/>
              </HouseholdSurvey>
            </instance>
            <bind nodeset="/HouseholdSurvey/SurveyorCode" type="string" constraint="string-length(.) &gt;= 2 and string-length(.) &lt;= 8 and regex(., '[A-Za-z]{2}[0-9]{2}')" jr:constraintMsg="Invalid code"/>
            <bind nodeset="/HouseholdSurvey/SurveyorID" type="string" relevant="selected(/HouseholdSurvey/SurveyorCode, '')"/>
            <bind nodeset="/HouseholdSurvey/HeadOfHouseholdAge" type="int" constraint=". &gt;= 0 and . &lt; 120" jr:constraintMsg="Age must be between 0 and 120."/>
            <bind nodeset="/HouseholdSurvey/ChildBirthdate" type="date" constraint=". &lt;= today()" jr:constraintMsg="No future dates"/>
            <bind nodeset="/HouseholdSurvey/ChildColors" type="select" constraint="count-selected(.) = 2" jr:constraintMsg="Pick 2 colors"/>
            <bind nodeset="/HouseholdSurvey/Email" type="string" constraint="regex(., '^[^@\s]+@[^@\s]+\.[^@\s]+$')"/>
          </model>
        </h:head>
        <h:body>
          <input ref="/HouseholdSurvey/SurveyorCode"><label>Surveyor Code</label></input>
          <input ref="/HouseholdSurvey/SurveyorID"><label>Surveyor ID</label></input>
          <input ref="/HouseholdSurvey/HeadOfHouseholdAge"><label>Age</label></input>
          <input ref="/HouseholdSurvey/ChildBirthdate"><label>Birthdate</label></input>
          <select ref="/HouseholdSurvey/ChildColors">
            <label>Colors</label>
            <item><label>Red</label><value>red</value></item>
            <item><label>Blue</label><value>blue</value></item>
            <item><label>Green</label><value>green</value></item>
          </select>
          <input ref="/HouseholdSurvey/Email"><label>Email</label></input>
        </h:body>
      </h:html>
      """
        .trimIndent()

    val imported = assertNotNull(FormImport.fromXml(xml))
    assertEquals(emptyList(), imported.notes)
    val byName = imported.form.questions.associateBy { it.name }

    val codeVal = assertNotNull(byName.getValue("SurveyorCode").validation)
    assertEquals("2", codeVal.min)
    assertEquals("8", codeVal.max)
    assertEquals(TextPattern.CUSTOM, codeVal.pattern)
    assertEquals("[A-Za-z]{2}[0-9]{2}", codeVal.customPattern)
    assertEquals("Invalid code", codeVal.message)

    val idRel = assertNotNull(byName.getValue("SurveyorID").relevance)
    assertEquals(byName.getValue("SurveyorCode").key, idRel.sourceQuestionKey)
    assertEquals(RelevanceOperator.EQUALS, idRel.operator)
    assertEquals("", idRel.value)

    val ageVal = assertNotNull(byName.getValue("HeadOfHouseholdAge").validation)
    assertEquals("0", ageVal.min)
    assertEquals("120", ageVal.max)
    assertEquals("Age must be between 0 and 120.", ageVal.message)

    val dateVal = assertNotNull(byName.getValue("ChildBirthdate").validation)
    assertEquals(DateRule.NOT_IN_FUTURE, dateVal.dateRule)
    assertEquals("No future dates", dateVal.message)

    val colorsVal = assertNotNull(byName.getValue("ChildColors").validation)
    assertEquals("2", colorsVal.min)
    assertEquals("2", colorsVal.max)
    assertEquals("Pick 2 colors", colorsVal.message)

    val emailVal = assertNotNull(byName.getValue("Email").validation)
    assertEquals(TextPattern.EMAIL, emailVal.pattern)
  }

  @Test
  fun multiLanguageLabelsHintsAndChoices_roundTripThroughItext() {
    val draft =
      SurveyEditorSamples.draft()
        .copy(
          details =
            SurveyEditorSamples.draft()
              .details
              .copy(defaultLanguage = "en", supportedLanguages = listOf("en", "es", "fr"))
        )
    val base = FormEditorSamples.shadeTreeVisit()
    val translated =
      base.copy(
        questions =
          base.questions.map { q ->
            when (q.name) {
              "farm_location" ->
                q.copy(
                  labelTranslations = mapOf("es" to "Ubicación de la finca", "fr" to "Emplacement"),
                  hintTranslations = mapOf("es" to "Párese cerca del centro."),
                )
              "has_shade_trees" ->
                q.copy(
                  labelTranslations = mapOf("es" to "¿Hay árboles de sombra?"),
                  choices =
                    q.choices.map { c ->
                      when (c.value) {
                        "yes" -> c.copy(labelTranslations = mapOf("es" to "Sí", "fr" to "Oui"))
                        "no" -> c.copy(labelTranslations = mapOf("es" to "No", "fr" to "Non"))
                        else -> c
                      }
                    },
                )
              else -> q
            }
          }
      )
    val entry = SurveyEditorForm("f1", translated)
    val xml = draft.copy(forms = listOf(entry)).publishedFormXml(entry)
    val imported =
      assertNotNull(
          FormImport.fromXml(xml, translated.formId, availability = translated.availability)
        )
        .form
    assertSameQuestions(translated, imported)

    val byName = imported.questions.associateBy { it.name }
    val farmLoc = byName.getValue("farm_location")
    assertEquals("Farm location", farmLoc.label)
    assertEquals("Ubicación de la finca", farmLoc.labelIn("es", "en"))
    assertEquals("Emplacement", farmLoc.labelIn("fr", "en"))
    assertEquals("Stand near the center of the plot.", farmLoc.hint)
    assertEquals("Párese cerca del centro.", farmLoc.hintIn("es", "en"))

    val shadeTrees = byName.getValue("has_shade_trees")
    assertEquals("Are shade trees present?", shadeTrees.label)
    assertEquals("¿Hay árboles de sombra?", shadeTrees.labelIn("es", "en"))
    val yesChoice = shadeTrees.choices.first { it.value == "yes" }
    assertEquals("Yes", yesChoice.label)
    assertEquals("Sí", yesChoice.labelIn("es", "en"))
    assertEquals("Oui", yesChoice.labelIn("fr", "en"))
  }

  @Test
  fun exampleFormsAndCustomChoices_preserveColorsAndImagesAcrossRoundTrip() {
    var totalChoicesWithColor = 0
    var totalChoicesWithImage = 0
    for (example in WorkbenchExampleForm.entries) {
      val imported =
        assertNotNull(
            FormImport.fromFormDefinition(example.formDefinition, example.id, example.title),
            example.id,
          )
          .form
      val manualChoiceQuestions =
        imported.questions.filter { it.type.hasChoices && !it.usesDatasetChoices }
      for (question in manualChoiceQuestions) {
        val hasColors = question.choices.any { it.colorHex != null }
        val hasImages = question.choices.any { it.image != null }
        assertTrue(
          !(hasColors && hasImages),
          "${example.id} question ${question.name} must not mix colors and images",
        )
        for (choice in question.choices) {
          assertTrue(
            choice.colorHex == null || choice.image == null,
            "${example.id} choice ${choice.value} must not have both color and image",
          )
          if (choice.colorHex != null) totalChoicesWithColor++
          if (choice.image != null) totalChoicesWithImage++
        }
      }
      val roundTripped = roundTrip(imported)
      assertSameQuestions(imported, roundTripped)
    }
    assertTrue(totalChoicesWithColor > 0, "Expected example forms to contain choices with color")
    assertTrue(totalChoicesWithImage > 0, "Expected example forms to contain choices with image")

    val sampleIcon = assertNotNull(ChoiceImages.lookup("jr://images/commodity_type-coffee.png"))
    val customImage = EditorChoiceImage(mimeType = sampleIcon.mimeType, base64 = sampleIcon.base64)
    val base = FormEditorSamples.shadeTreeVisit()
    val withVisualChoices =
      base.copy(
        questions =
          base.questions.map { q ->
            when (q.name) {
              "has_shade_trees" ->
                q.copy(
                  choices =
                    q.choices.mapIndexed { idx, c ->
                      c.copy(colorHex = if (idx == 0) "#2E7D32" else "#C62828", image = null)
                    }
                )
              "observed_issues" ->
                q.copy(
                  choices = q.choices.map { c -> c.copy(colorHex = null, image = customImage) }
                )
              else -> q
            }
          }
      )
    val roundTripped = roundTrip(withVisualChoices)
    assertSameQuestions(withVisualChoices, roundTripped)

    // Two forms with identical question and choice names carry independent custom images without
    // colliding through any shared global registry.
    val secondImage = EditorChoiceImage(mimeType = "image/jpeg", base64 = "/9j/4AAQSkZJRg==")
    val secondForm =
      withVisualChoices.copy(
        formId = "shade_tree_visit_v2",
        questions =
          withVisualChoices.questions.map { q ->
            if (q.name == "observed_issues") {
              q.copy(choices = q.choices.map { c -> c.copy(image = secondImage) })
            } else {
              q
            }
          },
      )
    val firstXml = EditorXFormsGenerator.toXml(withVisualChoices)
    val secondXml = EditorXFormsGenerator.toXml(secondForm)
    val firstImportedAfterSecond =
      assertNotNull(FormImport.fromXml(firstXml, withVisualChoices.formId)).form
    val secondImported = assertNotNull(FormImport.fromXml(secondXml, secondForm.formId)).form
    assertSameQuestions(withVisualChoices, firstImportedAfterSecond)
    assertSameQuestions(secondForm, secondImported)
  }

  @Test
  fun formSections_singletonAndRepeated_surviveTheRoundTrip() {
    val qRoot =
      EditorQuestion(
        key = "q_has_trees",
        name = "has_trees",
        label = "Are there trees on site?",
        type = EditorQuestionType.SELECT_ONE,
        choices = listOf(EditorChoice("yes", "Yes"), EditorChoice("no", "No")),
      )
    val qPlotDetails =
      EditorQuestion(
        key = "q_plot_name",
        name = "plot_name",
        label = "Plot name",
        type = EditorQuestionType.TEXT,
        sectionId = "sec_plot",
      )
    val qTreeSpecies =
      EditorQuestion(
        key = "q_tree_species",
        name = "tree_species",
        label = "Tree species",
        type = EditorQuestionType.TEXT,
        sectionId = "sec_trees",
      )
    val qTreeHeight =
      EditorQuestion(
        key = "q_tree_height",
        name = "tree_height",
        label = "Tree height (m)",
        type = EditorQuestionType.NUMBER,
        sectionId = "sec_trees",
      )
    val secPlot =
      EditorSection(
        id = "sec_plot",
        title = "Plot details",
        repeatable = false,
      )
    val secTrees =
      EditorSection(
        id = "sec_trees",
        title = "Trees",
        repeatable = true,
        repeatCountExpression = "3",
        relevance = EditorRelevance(qRoot.key, RelevanceOperator.EQUALS, "yes"),
      )
    val form =
      EditorForm(
        formId = "section_test_form",
        title = "Section Test Form",
        questions = listOf(qRoot, qPlotDetails, qTreeSpecies, qTreeHeight),
        sections = listOf(secPlot, secTrees),
      )

    val actual = roundTrip(form)
    assertEquals(form.title, actual.title)
    assertEquals(4, actual.questions.size)
    assertEquals(2, actual.sections.size)

    val importedSecPlot = assertNotNull(actual.sections.find { it.id == "sec_plot" })
    assertEquals("Plot details", importedSecPlot.title)
    assertFalse(importedSecPlot.repeatable)

    val importedSecTrees = assertNotNull(actual.sections.find { it.id == "sec_trees" })
    assertEquals("Trees", importedSecTrees.title)
    assertTrue(importedSecTrees.repeatable)
    assertEquals("3", importedSecTrees.repeatCountExpression)
    val relevance = assertNotNull(importedSecTrees.relevance)
    val expectedSourceKey = actual.questions.find { it.name == "has_trees" }?.key
    assertEquals(expectedSourceKey, relevance.sourceQuestionKey)
    assertEquals(RelevanceOperator.EQUALS, relevance.operator)
    assertEquals("yes", relevance.value)

    assertEquals("sec_plot", actual.questions.find { it.name == "plot_name" }?.sectionId)
    assertEquals("sec_trees", actual.questions.find { it.name == "tree_species" }?.sectionId)
    assertEquals("sec_trees", actual.questions.find { it.name == "tree_height" }?.sectionId)
  }
}

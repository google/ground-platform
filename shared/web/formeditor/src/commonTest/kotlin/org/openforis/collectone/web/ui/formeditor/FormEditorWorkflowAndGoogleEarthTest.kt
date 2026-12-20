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
package org.openforis.collectone.web.ui.formeditor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.seed.FormEditorSamples
import org.openforis.collectone.app.domain.model.FormAvailability
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorIssueMessage
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorSaveTo
import org.openforis.collectone.app.domain.model.editor.EntityIdSource
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.app.domain.model.message
import org.openforis.collectone.app.domain.model.messageKey
import org.openforis.collectone.ui.FormUiText
import org.openforis.collectone.web.ui.surveyeditor.formEditorViewModel
import org.openforis.collectone.web.ui.surveyeditor.ui

class FormEditorWorkflowAndGoogleEarthTest {

  @Test
  fun state_updateCollectDataButtonLabelOverridesButtonLabelAndFallsBackToTitleWhenBlank() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    assertEquals("", state.ui.form.collectDataButtonLabel)
    assertEquals("Shade Tree Farm Visit", state.ui.form.effectiveCollectDataButtonLabel)

    state.editor.updateCollectDataButtonLabel("Record shade visit")
    assertEquals("Record shade visit", state.ui.form.collectDataButtonLabel)
    assertEquals("Record shade visit", state.ui.form.effectiveCollectDataButtonLabel)

    state.editor.updateTitle("Updated Shade Tree Visit")
    assertEquals("Record shade visit", state.ui.form.effectiveCollectDataButtonLabel)

    state.editor.updateCollectDataButtonLabel("   ")
    assertEquals("Updated Shade Tree Visit", state.ui.form.effectiveCollectDataButtonLabel)
  }

  @Test
  fun undoRedo_rewindsAndReplaysFormMutationsAndSelection_andClearsRedoOnNewEdit() {
    val initialForm = FormEditorSamples.shadeTreeVisit()
    val state = formEditorViewModel(initialForm)
    assertFalse(state.ui.canUndo)
    assertFalse(state.ui.canRedo)
    assertTrue(state.ui.undoStack.isEmpty())
    assertTrue(state.ui.redoStack.isEmpty())

    // 1. Update form title.
    state.editor.updateTitle("Renamed Form")
    assertTrue(state.ui.canUndo)
    assertFalse(state.ui.canRedo)
    assertEquals(1, state.ui.undoStack.size)
    assertEquals("Renamed Form", state.ui.form.title)

    // 2. Add a question (changes selection to the newly added question).
    val selectedBeforeAdd = state.ui.selectedKey
    state.questions.addQuestion(EditorQuestionType.NUMBER)
    val addedKey = assertNotNull(state.ui.selectedKey)
    assertEquals(initialForm.questions.size + 1, state.ui.form.questions.size)
    assertEquals(2, state.ui.undoStack.size)

    // 3. Change question type (atomic single mutation).
    state.questions.changeType(addedKey, EditorQuestionType.TEXT)
    assertEquals(EditorQuestionType.TEXT, state.ui.form.find(addedKey)?.type)
    assertEquals(3, state.ui.undoStack.size)

    // Undo step 3 (changeType): restores NUMBER type.
    state.editor.undo()
    assertEquals(EditorQuestionType.NUMBER, state.ui.form.find(addedKey)?.type)
    assertEquals(2, state.ui.undoStack.size)
    assertEquals(1, state.ui.redoStack.size)
    assertTrue(state.ui.canUndo)
    assertTrue(state.ui.canRedo)

    // Undo step 2 (addQuestion): removes added question and restores previous selection.
    state.editor.undo()
    assertEquals(initialForm.questions.size, state.ui.form.questions.size)
    assertEquals(selectedBeforeAdd, state.ui.selectedKey)
    assertEquals(1, state.ui.undoStack.size)
    assertEquals(2, state.ui.redoStack.size)

    // Undo step 1 (updateTitle): restores initial form.
    state.editor.undo()
    assertEquals(initialForm, state.ui.form)
    assertFalse(state.ui.canUndo)
    assertTrue(state.ui.canRedo)
    assertEquals(3, state.ui.redoStack.size)

    // Replay step 1 and step 2.
    state.editor.redo()
    assertEquals("Renamed Form", state.ui.form.title)
    state.editor.redo()
    assertEquals(initialForm.questions.size + 1, state.ui.form.questions.size)
    assertEquals(addedKey, state.ui.selectedKey)
    assertEquals(EditorQuestionType.NUMBER, state.ui.form.find(addedKey)?.type)
    assertTrue(state.ui.canRedo)

    // Making a new edit after undo clears the remaining redo stack.
    state.editor.updateCollectDataButtonLabel("Fresh label")
    assertFalse(state.ui.canRedo)
    assertTrue(state.ui.redoStack.isEmpty())
    assertEquals("Fresh label", state.ui.form.collectDataButtonLabel)
  }

  @Test
  fun multiLanguageEditing_updatesTranslationsPreservesDefaultAndSyncsPreviewController() {
    val state =
      formEditorViewModel(
        form = FormEditorSamples.shadeTreeVisit(),
        library =
          org.openforis.collectone.web.ui.formeditor.FormLibraryContext(
            language = "en",
            supportedLanguages = listOf("en", "es"),
          ),
      )
    assertEquals("en", state.ui.defaultLanguage)
    assertEquals("en", state.ui.activeLanguage)
    assertTrue(state.ui.isDefaultLanguageSelected)

    // Switch to Spanish ("es") and translate Q1/Q2 labels/hints and Q3 label + choice labels.
    state.editor.selectLanguage("es")
    assertEquals("es", state.ui.activeLanguage)
    assertFalse(state.ui.isDefaultLanguageSelected)

    state.questions.updateQuestionLabel("q1", "Fecha de visita")
    state.questions.updateQuestionLabel("q2", "Registre la ubicación de la finca")
    state.questions.updateQuestionHint("q2", "Párese cerca del centro de la parcela.")
    state.questions.updateQuestionLabel("q3", "¿Hay árboles de sombra en la parcela?")
    state.choices.updateChoiceLabel("q3", 0, "Sí")
    state.choices.updateChoiceLabel("q3", 1, "No")

    val q1 = assertNotNull(state.ui.form.find("q1"))
    assertEquals("Visit date", q1.label)
    assertEquals("Fecha de visita", q1.labelIn("es", "en"))

    val q2 = assertNotNull(state.ui.form.find("q2"))
    assertEquals("Farm location", q2.label)
    assertEquals("Registre la ubicación de la finca", q2.labelIn("es", "en"))
    assertEquals("Stand near the center of the plot.", q2.hint)
    assertEquals("Párese cerca del centro de la parcela.", q2.hintIn("es", "en"))

    val q3 = assertNotNull(state.ui.form.find("q3"))
    assertEquals("Are shade trees present?", q3.label)
    assertEquals("¿Hay árboles de sombra en la parcela?", q3.labelIn("es", "en"))
    // Choice value and dependent relevance on q4 remain unchanged when translating choice labels.
    assertEquals("yes", q3.choices[0].value)
    assertEquals("Yes", q3.choices[0].label)
    assertEquals("Sí", q3.choices[0].labelIn("es", "en"))
    assertEquals("yes", state.ui.form.find("q4")?.relevance?.value)

    // Generated XForms XML includes <itext> with both en (default) and es translations.
    assertTrue("<itext>" in state.ui.xformsXml)
    assertTrue("""<translation lang="en" default="true()">""" in state.ui.xformsXml)
    assertTrue("""<translation lang="es">""" in state.ui.xformsXml)
    assertTrue("Registre la ubicación de la finca" in state.ui.xformsXml)
    assertTrue("¿Hay árboles de sombra en la parcela?" in state.ui.xformsXml)

    // Starting preview while "es" is selected initializes the preview controller to "es" and
    // switching back to "en" updates the preview controller's activeLanguage live.
    state.preview.startPreview()
    val controller = assertNotNull(state.preview.previewController.value)
    assertEquals("es", controller.formState.activeLanguage)
    assertEquals(FormUiText.Verbatim("Fecha de visita"), controller.steps.first().title)

    state.editor.selectLanguage("en")
    assertEquals("en", controller.formState.activeLanguage)
    assertEquals(FormUiText.Verbatim("Visit date"), controller.steps.first().title)
  }

  @Test
  fun openInGoogleEarth_requiresWebAndSelectedMapFeatureUpdate_andAutoClearsWithUndo() {
    val mapLayer = sampleMapLayerDataset()
    val dataTable = sampleDataTableDataset()
    val state =
      formEditorViewModel(
        form =
          EditorForm(
            formId = "f1",
            title = "Plot survey",
            questions = listOf(q("q1")),
            availability = FormAvailability.MOBILE,
          ),
        datasets = listOf(mapLayer, dataTable),
      )
    assertFalse(state.ui.canOpenInGoogleEarth)
    assertFalse(state.ui.form.openInGoogleEarth)

    // Cannot enable while web availability is off or while form is in SaveToMode.CREATE.
    state.editor.updateOpenInGoogleEarth(true)
    assertFalse(state.ui.form.openInGoogleEarth)
    state.editor.updateAvailability(FormAvailability.BOTH)
    assertFalse(state.ui.canOpenInGoogleEarth)
    state.editor.updateOpenInGoogleEarth(true)
    assertFalse(state.ui.form.openInGoogleEarth)

    // Switching to SaveToMode.UPDATE picks mapLayer with SELECTED_FEATURE -> now eligible.
    state.saveTo.setSaveToMode(SaveToMode.UPDATE)
    assertTrue(state.ui.canOpenInGoogleEarth)
    state.editor.updateOpenInGoogleEarth(true)
    assertTrue(state.ui.form.openInGoogleEarth)

    // Turning web availability off clears Open in Google Earth; undo restores both.
    state.editor.updateAvailability(FormAvailability.MOBILE)
    assertFalse(state.ui.form.openInGoogleEarth)
    state.editor.undo()
    assertEquals(FormAvailability.BOTH, state.ui.form.availability)
    assertTrue(state.ui.form.openInGoogleEarth)

    // Switching lookup to QUESTION clears Open in Google Earth; undo restores both.
    state.saveTo.setIdSource(EntityIdSource.QUESTION)
    assertFalse(state.ui.canOpenInGoogleEarth)
    assertTrue(state.ui.updatesMapLayerByQuestion)
    assertFalse(state.ui.form.openInGoogleEarth)
    state.editor.undo()
    assertEquals(EntityIdSource.SELECTED_FEATURE, state.ui.form.saveTo.idSource)
    assertTrue(state.ui.form.openInGoogleEarth)

    // Retargeting from a Map layer to a Data table clears Open in Google Earth; undo restores both.
    state.saveTo.setTargetDataset(dataTable.id)
    assertFalse(state.ui.canOpenInGoogleEarth)
    assertFalse(state.ui.updatesMapLayerByQuestion)
    assertFalse(state.ui.form.openInGoogleEarth)
    state.editor.undo()
    assertEquals(mapLayer.id, state.ui.form.saveTo.targetDatasetId)
    assertTrue(state.ui.form.openInGoogleEarth)

    // Switching back to SaveToMode.CREATE clears Open in Google Earth; undo restores both.
    state.saveTo.setSaveToMode(SaveToMode.CREATE)
    assertFalse(state.ui.canOpenInGoogleEarth)
    assertFalse(state.ui.form.openInGoogleEarth)
    state.editor.undo()
    assertEquals(SaveToMode.UPDATE, state.ui.form.saveTo.mode)
    assertTrue(state.ui.form.openInGoogleEarth)
  }

  @Test
  fun openInGoogleEarth_flagsGeometryAndMediaQuestionsUntilResolvedOrDisabled() {
    val mapLayer = sampleMapLayerDataset()
    val state =
      formEditorViewModel(
        form =
          FormEditorSamples.shadeTreeVisit()
            .copy(
              saveTo =
                EditorSaveTo(
                  mode = SaveToMode.UPDATE,
                  targetDatasetId = mapLayer.id,
                  mappings =
                    listOf(
                      org.openforis.collectone.app.domain.model.editor.EditorFieldMapping(
                        "q1",
                        "visit_date",
                      )
                    ),
                )
            ),
        datasets = listOf(mapLayer),
      )
    state.editor.updateAvailability(FormAvailability.BOTH)
    assertTrue(state.ui.issues.isEmpty())
    assertTrue(state.ui.googleEarthIncompatibleQuestions.isEmpty())

    // Enabling Open in Google Earth flags q2 (LOCATION) and q5 (PHOTO).
    state.editor.updateOpenInGoogleEarth(true)
    assertEquals(listOf("q2", "q5"), state.ui.googleEarthIncompatibleQuestions.map { it.key })
    assertEquals(
      listOf(EditorIssueMessage.GOOGLE_EARTH_INCOMPATIBLE_QUESTION),
      state.ui.issuesFor("q2").map { it.message.messageKey },
    )
    assertEquals(
      listOf(EditorIssueMessage.GOOGLE_EARTH_INCOMPATIBLE_QUESTION),
      state.ui.issuesFor("q5").map { it.message.messageKey },
    )
    assertTrue(state.ui.issuesFor("q1").isEmpty())

    // Changing q5 from PHOTO to TEXT clears its Google Earth incompatibility issue.
    state.questions.changeType("q5", EditorQuestionType.TEXT)
    assertEquals(listOf("q2"), state.ui.googleEarthIncompatibleQuestions.map { it.key })
    assertTrue(state.ui.issuesFor("q5").isEmpty())

    // Turning off Open in Google Earth clears the remaining Google Earth incompatibility issues.
    state.editor.updateOpenInGoogleEarth(false)
    assertTrue(state.ui.googleEarthIncompatibleQuestions.isEmpty())
    assertTrue(state.ui.issues.isEmpty())
  }

  @Test
  fun questionTypeAvailability_disablesIncompatibleTypesForEnabledVariants() {
    val state =
      formEditorViewModel(
        form = FormEditorSamples.shadeTreeVisit(),
        datasets = listOf(sampleMapLayerDataset()),
      )

    // Mobile-only: every question type is available.
    assertEquals(
      EditorQuestionType.entries.toSet(),
      EditorQuestionType.entries.filter(state.ui::isQuestionTypeAvailable).toSet(),
    )

    // Web enabled (without Google Earth): all question types, including geometry, remain available.
    state.editor.updateAvailability(FormAvailability.BOTH)
    assertEquals(
      EditorQuestionType.entries.toSet(),
      EditorQuestionType.entries.filter(state.ui::isQuestionTypeAvailable).toSet(),
    )

    // Web + Google Earth enabled: both geometry and media types are unavailable.
    state.saveTo.setSaveToMode(SaveToMode.UPDATE)
    state.editor.updateOpenInGoogleEarth(true)
    assertEquals(
      setOf(
        EditorQuestionType.LOCATION,
        EditorQuestionType.LINE,
        EditorQuestionType.POLYGON,
        EditorQuestionType.PHOTO,
        EditorQuestionType.VIDEO,
        EditorQuestionType.AUDIO,
      ),
      EditorQuestionType.entries.filterNot(state.ui::isQuestionTypeAvailable).toSet(),
    )

    // Disabling web clears Google Earth and restores availability of all question types.
    state.editor.updateAvailability(FormAvailability.MOBILE)
    assertEquals(
      EditorQuestionType.entries.toSet(),
      EditorQuestionType.entries.filter(state.ui::isQuestionTypeAvailable).toSet(),
    )
  }
}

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
package org.openforis.collectone.web.domain.model.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityProperty
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.app.domain.model.editor.withDataset
import org.openforis.collectone.app.domain.model.editor.withForm

class SurveyDraftEditingTransitionsTest {
  private fun sampleActive(
    state: SurveyLifecycleState = SurveyLifecycleState.PUBLISHED
  ): ActiveSurveyDraft {
    val q1 =
      EditorQuestion(key = "q1", name = "name", type = EditorQuestionType.TEXT, label = "Name")
    val q2 =
      EditorQuestion(key = "q2", name = "notes", type = EditorQuestionType.TEXT, label = "Notes")
    val form = SurveyEditorForm("f1", EditorForm("form-1", "Form 1", listOf(q1, q2)))
    val dataset =
      EntityDataset(
        key = "d1",
        kind = DatasetKind.DATA_TABLE,
        id = "ds_1",
        displayName = "Plots",
        keyProperty = "id",
        labelProperty = "id",
        properties = listOf(EntityProperty("id", "ID")),
      )
    val saved =
      SurveyEditorDraft.blank(surveyId = "s1")
        .copy(forms = listOf(form), datasets = listOf(dataset))
    return ActiveSurveyDraft(
      surveyId = "s1",
      saved = saved,
      survey =
        SurveyPreviewItem(
          id = "s1",
          title = "Survey",
          description = "",
          location = "",
          isDownloaded = false,
          entityCount = 0,
          state = state,
        ),
    )
  }

  @Test
  fun commitFormEdit_recordsMutationAndSelectionAtomically_andRewindFormRestoresBoth() {
    val active = sampleActive()
    val initial =
      SurveyDraftEditingSession(forms = mapOf("f1" to FormEditingState(selectedKey = "q1")))

    val edited =
      SurveyDraftEditingTransitions.commitFormEdit(
        session = initial,
        active = active,
        formKey = "f1",
        applySuggestedGridSpacing = false,
        selectAfter = { "q2" },
      ) { edit ->
        edit.copy(draft = edit.draft.withForm("f1") { it.copy(title = "Renamed Form") })
      }

    assertEquals("Renamed Form", edited.draft(active).forms.single().form.title)
    assertEquals("q2", edited.forms["f1"]?.selectedKey)
    assertEquals(1, edited.forms["f1"]?.undoRedo?.undoStack?.size)
    assertTrue(edited.forms["f1"]?.undoRedo?.redoStack?.isEmpty() == true)

    val undone =
      SurveyDraftEditingTransitions.rewindForm(
        session = edited,
        active = active,
        formKey = "f1",
        toUndo = true,
      )
    assertEquals("Form 1", undone.draft(active).forms.single().form.title)
    assertEquals("q1", undone.forms["f1"]?.selectedKey)
    assertTrue(undone.forms["f1"]?.undoRedo?.undoStack?.isEmpty() == true)
    assertEquals(1, undone.forms["f1"]?.undoRedo?.redoStack?.size)

    val redone =
      SurveyDraftEditingTransitions.rewindForm(
        session = undone,
        active = active,
        formKey = "f1",
        toUndo = false,
      )
    assertEquals("Renamed Form", redone.draft(active).forms.single().form.title)
    assertEquals("q2", redone.forms["f1"]?.selectedKey)
  }

  @Test
  fun commitDatasetEdit_recordsMutationAtomically_andRewindDatasetRestoresIt() {
    val active = sampleActive()
    val initial = SurveyDraftEditingSession()

    val edited =
      SurveyDraftEditingTransitions.commitDatasetEdit(
        session = initial,
        active = active,
        datasetKey = "d1",
        applySuggestedGridSpacing = false,
      ) { edit ->
        edit.copy(draft = edit.draft.withDataset("d1") { it.copy(displayName = "Trees") })
      }

    assertEquals("Trees", edited.draft(active).datasets.single().displayName)
    assertEquals(1, edited.datasetUndoRedo["d1"]?.undoStack?.size)

    val undone =
      SurveyDraftEditingTransitions.rewindDataset(
        session = edited,
        active = active,
        datasetKey = "d1",
        toUndo = true,
      )
    assertEquals("Plots", undone.draft(active).datasets.single().displayName)
    assertFalse(undone.isPromptingWorkingCopy)
  }

  @Test
  fun recordFormMutation_recordsExternalDiff_andClearsStaleSelection() {
    val active = sampleActive()
    val initial =
      SurveyDraftEditingSession(forms = mapOf("f1" to FormEditingState(selectedKey = "q2")))
    val before = active.saved
    val after =
      before.withForm("f1") { form ->
        form.copy(questions = form.questions.filterNot { it.key == "q2" })
      }

    val recorded =
      SurveyDraftEditingTransitions.recordFormMutation(
        session = initial,
        active = active,
        formKey = "f1",
        before = before,
        after = after,
      )

    assertNull(recorded.forms["f1"]?.selectedKey)
    assertEquals(1, recorded.forms["f1"]?.undoRedo?.undoStack?.size)
  }

  @Test
  fun readOnlySurvey_ignoresFormAndDatasetCommitsAndRewinds() {
    val closed = sampleActive(state = SurveyLifecycleState.CLOSED)
    val initial = SurveyDraftEditingSession()

    val afterFormEdit =
      SurveyDraftEditingTransitions.commitFormEdit(
        session = initial,
        active = closed,
        formKey = "f1",
        applySuggestedGridSpacing = false,
      ) { edit ->
        edit.copy(draft = edit.draft.withForm("f1") { it.copy(title = "Blocked") })
      }
    val afterDatasetEdit =
      SurveyDraftEditingTransitions.commitDatasetEdit(
        session = initial,
        active = closed,
        datasetKey = "d1",
        applySuggestedGridSpacing = false,
      ) { edit ->
        edit.copy(draft = edit.draft.withDataset("d1") { it.copy(displayName = "Blocked") })
      }

    assertSame(initial, afterFormEdit)
    assertSame(initial, afterDatasetEdit)
  }
}

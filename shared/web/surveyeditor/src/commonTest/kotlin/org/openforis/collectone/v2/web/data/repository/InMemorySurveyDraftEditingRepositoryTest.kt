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
package org.openforis.collectone.v2.web.data.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.data.datasource.local.store.InMemoryLocalStore
import org.openforis.collectone.v2.app.data.datasource.local.store.runNow
import org.openforis.collectone.v2.app.data.repository.SurveyEditorRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.v2.app.data.seed.SampleSurveysData
import org.openforis.collectone.v2.app.data.seed.SurveyEditorSamples
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.withDataset
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftEdit
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftNotice
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.domain.usecase.SurveyLifecycleFixture
import org.openforis.collectone.v2.web.ui.surveyeditor.FakeSurveyEditorRepository

class InMemorySurveyDraftEditingRepositoryTest {
  private val saved = SurveyEditorSamples.draft()
  private val editorRepository = FakeSurveyEditorRepository(saved)
  private val repository =
    InMemorySurveyDraftEditingRepository(
      SurveyRepositoryImpl(InMemoryLocalStore()),
      editorRepository,
    )

  private fun SurveyEditorDraft.titled(title: String) = copy(details = details.copy(title = title))

  private fun retitle(title: String): (SurveyDraftEdit) -> SurveyDraftEdit = {
    it.copy(draft = it.draft.titled(title))
  }

  @Test
  fun untilTheFirstEdit_theDraftIsTheSavedOne() {
    assertEquals(saved, repository.activeSurvey.value.saved)
    assertEquals(saved, repository.draft)
    assertEquals(saved, repository.opened)
    assertNull(repository.session.value.draft)
    assertFalse(repository.isReadOnly)
    assertTrue(editorRepository.autosaved.isEmpty())
  }

  @Test
  fun edit_freezesTheOpenedDraft_andChangesDraftSectionAndNoticeTogether() {
    repository.edit {
      SurveyDraftEdit(
        draft = it.draft.titled("Renamed"),
        section = SurveyEditorSection.Sharing,
        notice = SurveyDraftNotice.AccessRestrictedWithoutOrganization,
      )
    }

    val session = repository.session.value
    assertEquals(repository.activeSurvey.value.surveyId, session.surveyId)
    assertEquals(saved, session.opened)
    assertEquals("Renamed", session.draft?.details?.title)
    assertEquals(SurveyEditorSection.Sharing, session.section)
    assertEquals(SurveyDraftNotice.AccessRestrictedWithoutOrganization, session.notice)
    assertEquals("Renamed", repository.draft.details.title)
    assertEquals(saved, repository.opened)
  }

  @Test
  fun edit_thatChangesNothing_leavesTheSessionAsItIs() {
    val before = repository.session.value

    repository.edit { it }

    assertSame(before, repository.session.value)
  }

  @Test
  fun edit_endsThePromptToContinueAWorkingCopy() {
    repository.update { it.copy(isPromptingWorkingCopy = true) }

    repository.edit(retitle("Renamed"))

    assertFalse(repository.session.value.isPromptingWorkingCopy)
  }

  @Test
  fun editedDraft_isAutosaved_exceptWhileSavingOrPrompting() {
    repository.edit(retitle("One"))
    assertEquals(listOf("One"), editorRepository.autosaved.map { it.second.details.title })

    repository.update { it.copy(isSaving = true) }
    repository.edit(retitle("Two"))
    assertEquals(listOf("One"), editorRepository.autosaved.map { it.second.details.title })

    repository.update { it.copy(isSaving = false) }
    assertEquals(listOf("One", "Two"), editorRepository.autosaved.map { it.second.details.title })

    repository.update {
      it.copy(draft = it.draft?.titled("Restored"), isPromptingWorkingCopy = true)
    }
    assertEquals(listOf("One", "Two"), editorRepository.autosaved.map { it.second.details.title })
  }

  @Test
  fun editForDataset_recordsTheChange_andRewindDatasetUndoesAndRedoesIt() {
    val key = saved.datasets.first().key
    val name = saved.datasets.first().description

    repository.editForDataset(key) {
      it.copy(
        draft = it.draft.withDataset(key) { dataset -> dataset.copy(description = "$name 2") }
      )
    }
    assertEquals("$name 2", repository.draft.datasets.first().description)

    repository.rewindDataset(key, toUndo = true)
    assertEquals(name, repository.draft.datasets.first().description)

    repository.rewindDataset(key, toUndo = false)
    assertEquals("$name 2", repository.draft.datasets.first().description)
  }

  @Test
  fun rewindDataset_withoutHistory_changesNothing() {
    val before = repository.session.value

    repository.rewindDataset(saved.datasets.first().key, toUndo = true)

    assertSame(before, repository.session.value)
  }

  @Test
  fun restoreDraft_storesTheDraftAsItIs() {
    val restored = saved.titled("Restored")

    repository.restoreDraft(restored)

    assertSame(restored, repository.session.value.draft)
    assertEquals(saved, repository.session.value.opened)
  }

  @Test
  fun replaceDraft_replacesTheDraft_andOpensTheGivenSection() {
    repository.replaceDraft({ it.titled("Replaced") })
    assertEquals("Replaced", repository.draft.details.title)
    assertEquals(SurveyEditorSection.Details, repository.session.value.section)

    repository.replaceDraft({ it }, section = SurveyEditorSection.Sharing)
    assertEquals(SurveyEditorSection.Sharing, repository.session.value.section)
    assertEquals(saved, repository.opened)
  }

  @Test
  fun closedSurvey_isReadOnly_andIgnoresEveryChangeOfTheDraft() {
    val lifecycle = SurveyLifecycleFixture()
    runNow { lifecycle.surveyRepository.setActiveSurveyId(SampleSurveysData.CLOSED_SURVEY_ID) }
    val closed =
      InMemorySurveyDraftEditingRepository(
        lifecycle.surveyRepository,
        SurveyEditorRepositoryImpl(lifecycle.store),
        lifecycle.impactEventRepository,
      )
    val before = closed.session.value

    closed.edit(retitle("Renamed"))
    closed.replaceDraft({ it.titled("Replaced") })
    closed.restoreDraft(closed.draft.titled("Restored"))

    assertTrue(closed.isReadOnly)
    assertSame(before, closed.session.value)
  }

  @Test
  fun sessionOfASurveyTheStoreDoesNotShowYet_isEditable() {
    val lifecycle = SurveyLifecycleFixture()
    runNow { lifecycle.surveyRepository.setActiveSurveyId(SampleSurveysData.CLOSED_SURVEY_ID) }
    val closed =
      InMemorySurveyDraftEditingRepository(
        lifecycle.surveyRepository,
        SurveyEditorRepositoryImpl(lifecycle.store),
        lifecycle.impactEventRepository,
      )

    closed.update { it.copy(surveyId = "new-survey", opened = saved, draft = saved) }
    closed.edit(retitle("Renamed"))

    assertFalse(closed.isReadOnly)
    assertEquals("new-survey", closed.surveyId)
    assertEquals("Renamed", closed.draft.details.title)
  }
}

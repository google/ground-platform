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
package org.openforis.collectone.app.domain.usecase

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.data.repository.LocalStoreTransactionRunner
import org.openforis.collectone.app.data.repository.SurveyEditorRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.app.domain.model.MapThumbnailTheme
import org.openforis.collectone.app.domain.model.SurveyLifecycleState

class CreateSurveyUseCaseTest {
  @Test
  fun newSurvey_getsANewRandomUuid_whateverTheTitle() {
    val store = seededStore()
    val useCase =
      CreateSurveyUseCase(
        SurveyRepositoryImpl(store),
        SurveyEditorRepositoryImpl(store),
        LocalStoreTransactionRunner(store),
      )

    val first = useCase.newSurvey("Plots", emptyList(), "maya@example.org")
    val second = useCase.newSurvey("Plots", listOf(first), "maya@example.org")

    assertTrue(UUID.matches(first.id), first.id)
    assertTrue(UUID.matches(second.id), second.id)
    assertTrue(first.id != second.id)
  }

  @Test
  fun newSurvey_startsInDraft_andCyclesThumbnailThemes() {
    val store = seededStore()
    val surveyRepository = SurveyRepositoryImpl(store)
    val useCase =
      CreateSurveyUseCase(
        surveyRepository,
        SurveyEditorRepositoryImpl(store),
        LocalStoreTransactionRunner(store),
      )
    val existing = runNow { surveyRepository.getSurveys() }

    val survey = useCase.newSurvey("Mangrove Nursery Audit", existing, "maya@example.org")
    assertTrue(UUID.matches(survey.id), survey.id)
    assertEquals("No survey area yet", survey.location)
    assertEquals("maya@example.org", survey.ownerEmail)
    assertEquals(0, survey.entityCount)
    assertFalse(survey.isDownloaded)
    assertEquals(SurveyLifecycleState.DRAFT, survey.state)
    assertTrue(survey.isDraft)
    assertFalse(survey.isClosed)
    assertEquals(
      MapThumbnailTheme.entries[existing.size % MapThumbnailTheme.entries.size],
      survey.thumbnailTheme,
    )

    val untitled = useCase.newSurvey("   ", existing, "maya@example.org")
    assertEquals(CreateSurveyUseCase.DEFAULT_TITLE, untitled.title)
    assertEquals("No survey area yet", untitled.location)
    assertEquals(SurveyLifecycleState.DRAFT, untitled.state)
  }

  @Test
  fun invoke_storesTheSurveyWithABlankOwnedDraft_andActivatesIt() {
    val store = seededStore()
    val surveyRepository = SurveyRepositoryImpl(store)
    val editorRepository = SurveyEditorRepositoryImpl(store)
    val useCase =
      CreateSurveyUseCase(surveyRepository, editorRepository, LocalStoreTransactionRunner(store))
    val existing = runNow { surveyRepository.getSurveys() }
    val survey = useCase.newSurvey("Mangrove Nursery Audit", existing, "maya@example.org")

    runNow { useCase(survey, ownerName = "Maya Lin") }

    val stored = runNow { surveyRepository.getSurveys() }
    assertEquals(existing.size + 1, stored.size)
    assertEquals(survey, stored.last())
    assertEquals(survey.id, runNow { surveyRepository.getActiveSurveyId() })
    val draft = runNow { editorRepository.getDraft(survey.id) }
    assertEquals("Mangrove Nursery Audit", draft.details.title)
    assertEquals("maya@example.org", draft.sharing.ownerEmail)
    assertEquals("Maya Lin", draft.sharing.ownerProfile?.displayName)
  }

  private companion object {
    /** A version 4 UUID in canonical lowercase form. */
    val UUID = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")
  }
}

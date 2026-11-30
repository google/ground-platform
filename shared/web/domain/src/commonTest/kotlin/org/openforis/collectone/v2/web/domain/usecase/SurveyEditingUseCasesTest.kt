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
package org.openforis.collectone.v2.web.domain.usecase

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import org.openforis.collectone.v2.app.data.datasource.local.store.runNow
import org.openforis.collectone.v2.app.data.datasource.local.store.seededStore
import org.openforis.collectone.v2.app.data.repository.AuthRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.SurveyEditorRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.v2.app.domain.model.QuotaCheckResult
import org.openforis.collectone.v2.app.domain.model.SurveyLifecycleState

/** The use cases behind saving, restoring, deleting, and closing a survey from its editor. */
class SurveyEditingUseCasesTest {
  private val store = seededStore()
  private val surveys = SurveyRepositoryImpl(store)
  private val editor = SurveyEditorRepositoryImpl(store)
  private val surveyId = runNow { surveys.getSurveys().first().id }
  private val saved = runNow { editor.getDraft(surveyId) }
  private val edited = saved.copy(details = saved.details.copy(description = "Edited"))

  @Test
  fun saveSurveyDraft_storesTheDraft_andDropsTheWorkingCopy() {
    val save = SaveSurveyDraftUseCase(editor)
    runNow { editor.autosaveDraft(surveyId, edited) }

    runNow { save.save(surveyId, edited, previous = saved) }

    assertEquals("Edited", runNow { editor.getDraft(surveyId) }.details.description)
    assertNull(runNow { editor.getWorkingCopyDraft(surveyId) })
  }

  @Test
  fun saveSurveyDraft_checksTheDesignAgainstTheQuotaLimitsThatApply() {
    val save = SaveSurveyDraftUseCase(editor)
    val organizations = runNow { OrganizationRepositoryImpl(store).getOrganizations() }
    val limited =
      saved.copy(
        details =
          saved.details.copy(quotaLimits = saved.details.quotaLimits.copy(maxFormsPerSurvey = 1))
      )
    val twoForms = limited.copy(forms = limited.forms + limited.forms.map { it.copy(key = "x") })

    assertIs<QuotaCheckResult.Allowed>(save.checkQuota(saved, organizations))
    assertIs<QuotaCheckResult.Exceeded>(save.checkQuota(twoForms, organizations))
  }

  @Test
  fun getRestorableWorkingCopy_returnsAWorkingCopyThatDiffersFromTheSavedDesign() {
    val restorable = GetRestorableWorkingCopyUseCase(editor)
    assertNull(runNow { restorable(surveyId) })

    runNow { editor.autosaveDraft(surveyId, edited) }
    val found = assertNotNull(runNow { restorable(surveyId) })

    assertEquals("Edited", found.workingCopy.details.description)
    assertEquals(saved.details.description, found.saved.details.description)
    assertTrue(restorable.isRestorable(edited, saved))
    // Allocating keys alone is not an edit worth restoring.
    assertFalse(restorable.isRestorable(saved.copy(nextKeyId = saved.nextKeyId + 3), saved))
    assertFalse(restorable.isRestorable(null, saved))
  }

  @Test
  fun deleteSurvey_removesTheSurvey_itsWorkingCopy_andTheActiveSurvey() {
    val delete = DeleteSurveyUseCase(surveys, editor)
    val other = runNow { surveys.getSurveys().last().id }
    runNow {
      surveys.setActiveSurveyId(surveyId)
      editor.autosaveDraft(surveyId, edited)
    }

    runNow { delete(surveyId) }

    assertTrue(runNow { surveys.getSurveys() }.none { it.id == surveyId })
    assertEquals("", runNow { surveys.getActiveSurveyId() })
    assertNull(runNow { editor.getWorkingCopyDraft(surveyId) })
    // Deleting a survey that isn't the active one leaves the active survey alone.
    val remaining = runNow { surveys.getSurveys() }.first().id
    runNow {
      surveys.setActiveSurveyId(remaining)
      delete(other, discardWorkingCopyOf = null)
    }
    assertEquals(remaining, runNow { surveys.getActiveSurveyId() })
  }

  @Test
  fun setStateAndFindStopped_returnsTheSurvey_onlyWhenItJustStoppedCollecting() {
    val lifecycle = SurveyLifecycleUseCase(surveys, AuthRepositoryImpl(), null, Clock.System)
    val published = runNow {
      surveys.getSurveys()
    }
      .first { it.state == SurveyLifecycleState.PUBLISHED }

    val closed = runNow {
      lifecycle.setStateAndFindStopped(published.id, SurveyLifecycleState.CLOSED)
    }
    val archived = runNow {
      lifecycle.setStateAndFindStopped(published.id, SurveyLifecycleState.ARCHIVED)
    }
    val reopened = runNow {
      lifecycle.setStateAndFindStopped(published.id, SurveyLifecycleState.PUBLISHED)
    }

    assertEquals(published.id, closed?.id)
    assertEquals(SurveyLifecycleState.CLOSED, closed?.state)
    assertNull(archived)
    assertNull(reopened)
    assertEquals(
      SurveyLifecycleState.PUBLISHED,
      runNow { surveys.getSurveys() }.first { it.id == published.id }.state,
    )
  }
}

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
package org.openforis.collectone.web.domain.usecase

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.data.repository.AuthRepositoryImpl
import org.openforis.collectone.app.data.repository.LocalStoreTransactionRunner
import org.openforis.collectone.app.data.repository.SurveyEditorRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.app.data.seed.SurveyEditorSamples
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.usecase.CreateSurveyUseCase
import org.openforis.collectone.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.web.domain.model.editor.WizardDraftEdits

/** The rules and use cases behind the steps of the Survey Creation Wizard. */
class WizardStepRulesTest {
  private val store = seededStore()
  private val surveys = SurveyRepositoryImpl(store)
  private val editor = SurveyEditorRepositoryImpl(store)
  private val draft = SurveyEditorSamples.draft()

  @Test
  fun collectorConsent_getsTheDefaultNoticeOnlyWhenRequiredWithoutOne() {
    assertEquals(
      SurveyWizardRules.DEFAULT_COLLECTOR_CONSENT_TEXT,
      SurveyWizardRules.collectorConsentNotice(required = true, current = " "),
    )
    assertEquals("Mine", SurveyWizardRules.collectorConsentNotice(required = true, "Mine"))
    assertEquals("", SurveyWizardRules.collectorConsentNotice(required = false, ""))

    val consent = WizardDraftEdits.withCollectorConsent(draft.sharing, true, "Mine")
    assertTrue(consent.collectorConsentRequired)
    assertEquals("Mine", consent.collectorConsentText)
    assertEquals(draft.sharing.policy, consent.policy)
  }

  @Test
  fun layerEdits_clearALayerForImportedFeatures() {
    val filled = draft.datasets.first { it.rows.isNotEmpty() }

    val target = WizardDraftEdits.asImportTarget(filled)
    assertTrue(target.rows.isEmpty())
    assertEquals(filled.properties, target.properties)
  }

  @Test
  fun startWizardSurvey_createsABlankDraftSurvey() {
    val auth = AuthRepositoryImpl()
    runNow { auth.signInWithGoogle() }
    val create =
      CreateSurveyUseCase(
        surveys,
        editor,
        LocalStoreTransactionRunner(store),
      )
    val start = StartWizardSurveyUseCase(surveys, auth, create)
    val before = runNow { surveys.getSurveys() }

    val blank = runNow { start.createBlankSurvey() }

    assertEquals(before, blank.existingSurveys)
    assertTrue(blank.draft.forms.isEmpty())
    val stored = runNow { surveys.getSurveys() }.first { it.id == blank.survey.id }
    assertEquals(CreateSurveyUseCase.DEFAULT_TITLE, stored.title)
    assertEquals(SurveyLifecycleState.DRAFT, stored.state)
    assertTrue(before.none { it.id == blank.survey.id })
    assertEquals(blank.draft.sharing, runNow { editor.getDraft(blank.survey.id) }.sharing)
  }

  @Test
  fun finishWizardSurvey_savesTheDraft_andBringsTheSurveyListInLine() {
    val finish = FinishWizardSurveyUseCase(surveys, outboxSyncRepository = null)
    val survey = runNow { surveys.getSurveys() }.first()
    val saved = runNow { editor.getDraft(survey.id) }
    val edited = saved.copy(details = saved.details.copy(title = "  ", description = " Described "))
    var saves = 0

    val title = finish.finalTitle(edited)
    val error = runNow {
      finish(survey.id, title, edited) {
        saves++
        edited
      }
    }
    val failure = runNow { finish(survey.id, title, edited) { error("offline") } }

    assertEquals(CreateSurveyUseCase.DEFAULT_TITLE, title)
    assertEquals(
      "Mau",
      finish.finalTitle(edited.copy(details = edited.details.copy(title = " Mau "))),
    )
    assertNull(error)
    assertEquals(1, saves)
    val listed = runNow { surveys.getSurveys() }.first { it.id == survey.id }
    assertEquals(title, listed.title)
    assertEquals("Described", listed.description)
    assertEquals(SurveyLifecycleState.DRAFT, listed.state)
    assertEquals(
      edited.datasets.filter { it.kind == DatasetKind.MAP_LAYER }.sumOf { it.rows.size },
      listed.entityCount,
    )
    assertNotNull(failure)
  }

  @Test
  fun deleteUnfinished_deletesTheSurveyAndItsWorkingCopy_leavingTheActiveSurveyAsItIs() {
    val delete = DeleteSurveyUseCase(surveys, editor)
    val survey = runNow { surveys.getSurveys() }.first()
    val saved = runNow { editor.getDraft(survey.id) }
    runNow {
      surveys.setActiveSurveyId(survey.id)
      editor.autosaveDraft(survey.id, saved.copy(details = saved.details.copy(title = "Edited")))
    }

    runNow { delete.deleteUnfinished(survey.id) }

    assertTrue(runNow { surveys.getSurveys() }.none { it.id == survey.id })
    assertNull(runNow { editor.getWorkingCopyDraft(survey.id) })
    assertEquals(survey.id, runNow { surveys.getActiveSurveyId() })
  }
}

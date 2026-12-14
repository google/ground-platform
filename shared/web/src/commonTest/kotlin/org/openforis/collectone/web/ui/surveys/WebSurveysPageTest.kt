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
package org.openforis.collectone.web.ui.surveys

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.web.ui.WebAppState

class WebSurveysPageTest {
  private val state = WebAppState(dataHolder = sampleDataHolder())
  private val user = state.viewModels.onboarding.uiState.value.profile.email

  @Test
  fun chips_areAllAndMine() {
    assertEquals(listOf(SurveyListFilter.All, SurveyListFilter.Mine), SurveyListFilter.chips())
  }

  @Test
  fun accessLabel_distinguishesOwnerFromShared() {
    val surveys = state.viewModels.dashboardSurveys.uiState.value.surveys
    val sample = surveys.first()
    assertEquals(SurveyAccessLabel.OWNER, WebSurveysList.accessLabel(sample, sample.ownerEmail))
    assertEquals(
      SurveyAccessLabel.OWNER,
      WebSurveysList.accessLabel(sample, sample.ownerEmail.uppercase()),
    )
    assertEquals(
      SurveyAccessLabel.SHARED,
      WebSurveysList.accessLabel(sample, "stranger@example.org"),
    )
  }

  @Test
  fun filter_byOwnershipAndQuery() {
    val surveys = state.viewModels.dashboardSurveys.uiState.value.surveys
    val owner = surveys.first().ownerEmail
    val mine = WebSurveysList.filter(surveys, owner, SurveyListFilter.Mine)
    assertTrue(mine.isNotEmpty())
    assertTrue(mine.all { it.ownerEmail.equals(owner, ignoreCase = true) })

    val byQuery = WebSurveysList.filter(surveys, user, SurveyListFilter.All, "mekong")
    assertEquals(listOf("00000035-caf4-571e-b907-f506f92666ab"), byQuery.map { it.id })
    assertTrue(WebSurveysList.filter(surveys, user, SurveyListFilter.All, "zzz").isEmpty())
  }

  @Test
  fun sections_placeClosedSurveysLast_preservingRelativeOrder() {
    val template = state.viewModels.dashboardSurveys.uiState.value.surveys.first()
    val surveys =
      listOf(
        template.copy(id = "closed-1", state = SurveyLifecycleState.CLOSED),
        template.copy(id = "open-1", state = SurveyLifecycleState.PUBLISHED),
        template.copy(id = "archived", state = SurveyLifecycleState.ARCHIVED),
        template.copy(id = "draft", state = SurveyLifecycleState.DRAFT),
        template.copy(id = "closed-2", state = SurveyLifecycleState.CLOSED),
      )

    val sections = WebSurveysList.sections(surveys)

    assertEquals(1, sections.size)
    assertEquals(
      listOf("open-1", "draft", "closed-1", "archived", "closed-2"),
      sections.single().surveys.map { it.id },
    )
    assertTrue(WebSurveysList.sections(emptyList()).isEmpty())
  }

  @Test
  fun createSurvey_addsAnOwnedSurveyAndOpensIt() {
    val testState = WebAppState(dataHolder = sampleDataHolder())
    val before = testState.viewModels.dashboardSurveys.uiState.value.surveys.size
    val id = testState.createSurvey(title = "Mangrove Nursery Audit")
    assertEquals(before + 1, testState.viewModels.dashboardSurveys.uiState.value.surveys.size)
    val created = testState.viewModels.dashboardSurveys.uiState.value.surveys.last()
    assertEquals(id, created.id)
    assertEquals("Mangrove Nursery Audit", created.title)
    assertEquals(user, created.ownerEmail)
    assertEquals(id, testState.viewModels.dashboardSurveys.uiState.value.activeSurveyId)
    assertEquals(user, testState.dataHolder.appData.value.editorDraft.sharing.ownerEmail)
    // A second survey with the same title gets its own random ID; a blank title gets a default.
    assertNotEquals(id, testState.createSurvey("Mangrove Nursery Audit"))
    val untitled = testState.createSurvey("   ")
    assertEquals(
      "Untitled survey",
      testState.viewModels.dashboardSurveys.uiState.value.surveys.first { it.id == untitled }.title,
    )
  }

  @Test
  fun openSurveyOnWeb_switchesActiveSurveyWithoutDownloadingIt() {
    val testState = WebAppState(dataHolder = sampleDataHolder())
    val target =
      testState.viewModels.dashboardSurveys.uiState.value.surveys.first {
        it.id != testState.viewModels.dashboardSurveys.uiState.value.activeSurveyId
      }
    val wasDownloaded = target.isDownloaded
    testState.openSurveyOnWeb(target.id)
    assertEquals(target.id, testState.viewModels.dashboardSurveys.uiState.value.activeSurveyId)
    assertEquals(
      wasDownloaded,
      testState.viewModels.dashboardSurveys.uiState.value.surveys
        .first { it.id == target.id }
        .isDownloaded,
    )
    assertTrue(testState.viewModels.dashboardSurveys.uiState.value.hasOpenableActiveSurvey)
    // Unknown IDs are ignored.
    testState.openSurveyOnWeb("survey-missing")
    assertEquals(target.id, testState.viewModels.dashboardSurveys.uiState.value.activeSurveyId)
  }
}

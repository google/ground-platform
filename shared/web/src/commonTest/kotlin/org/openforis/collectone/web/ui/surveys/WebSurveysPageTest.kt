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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.web.ui.WebAppState
import org.openforis.collectone.web.ui.organization

class WebSurveysPageTest {
  private val state = WebAppState(dataHolder = sampleDataHolder())
  private val user = state.viewModels.onboarding.uiState.value.profile.email
  private val kfs =
    state.viewModels.dashboardSurveys.uiState.value.organization(
      SampleOrganizationsData.KENYA_FOREST_SERVICE
    )!!
  private val mekong =
    state.viewModels.dashboardSurveys.uiState.value.organization(
      SampleOrganizationsData.MEKONG_MANGROVE_ALLIANCE
    )!!
  private val templateTesters =
    state.viewModels.dashboardSurveys.uiState.value.organization(
      SampleOrganizationsData.TEMPLATE_TESTERS
    )!!

  @Test
  fun chips_areAllMineAndOnePerMembership() {
    val chips =
      SurveyListFilter.chipsFor(state.viewModels.dashboardSurveys.uiState.value.organizations, user)
    assertEquals(
      listOf(
        SurveyListFilter.All,
        SurveyListFilter.Mine,
        SurveyListFilter.InOrganization(kfs),
        SurveyListFilter.InOrganization(mekong),
        SurveyListFilter.InOrganization(templateTesters),
      ),
      chips,
    )
    // The listed community the user hasn't joined isn't a chip.
    assertTrue(
      chips.none {
        (it as? SurveyListFilter.InOrganization)?.organization?.name == "Open Foris Community"
      }
    )
  }

  @Test
  fun accessLabel_prefersOwnershipThenOrganizationRole() {
    val surveys = state.viewModels.dashboardSurveys.uiState.value.surveys
    val organizations = state.viewModels.dashboardSurveys.uiState.value.organizations
    fun label(id: String) =
      WebSurveysList.accessLabel(surveys.first { it.id == id }, organizations, user)
    // Maya owns this personal survey.
    assertEquals(SurveyAccessLabel.OWNER, label("00000034-c088-5ab9-8b98-e6bccb3dca71"))
    // Owned by someone else in an organization she manages.
    assertEquals(
      SurveyAccessLabel.ORGANIZATION_MANAGER,
      label("00000033-6b50-51cd-ac94-baea2ea06d65"),
    )
    // Owned by someone else in an organization she's a member of.
    assertEquals(
      SurveyAccessLabel.ORGANIZATION_MEMBER,
      label("00000035-caf4-571e-b907-f506f92666ab"),
    )
    // Ownership wins over organization role.
    assertEquals(SurveyAccessLabel.OWNER, label("00000036-1a1c-5c51-997f-28b67d813aa3"))
    // Neither owner nor member: shared explicitly.
    val stranger =
      surveys
        .first { it.id == "00000033-6b50-51cd-ac94-baea2ea06d65" }
        .copy(organizationId = "org-unknown")
    assertEquals(
      SurveyAccessLabel.SHARED,
      WebSurveysList.accessLabel(stranger, organizations, user),
    )
  }

  @Test
  fun filter_byOwnershipOrganizationAndQuery() {
    val surveys = state.viewModels.dashboardSurveys.uiState.value.surveys
    val organizations = state.viewModels.dashboardSurveys.uiState.value.organizations
    val mine = WebSurveysList.filter(surveys, organizations, user, SurveyListFilter.Mine)
    assertTrue(mine.isNotEmpty())
    assertTrue(mine.all { it.ownerEmail == user })

    // Personal surveys (not belonging to any organization) appear under "My surveys" even when
    // the signed-in user is not the original owner (e.g., shared personal surveys or demo users).
    val mineForOtherUser =
      WebSurveysList.filter(
        surveys,
        organizations,
        "other.user@example.org",
        SurveyListFilter.Mine,
      )
    val personalSurveys =
      WebSurveysList.sections(surveys, organizations).first { it.organization == null }.surveys
    assertEquals(personalSurveys.map { it.id }, mineForOtherUser.map { it.id })

    val inKfs =
      WebSurveysList.filter(surveys, organizations, user, SurveyListFilter.InOrganization(kfs))
    assertEquals(3, inKfs.size)
    assertTrue(inKfs.all { it.organizationId == kfs.id })

    // Free text matches the organization name too.
    val byOrgName =
      WebSurveysList.filter(surveys, organizations, user, SurveyListFilter.All, "mekong")
    assertEquals(listOf("00000035-caf4-571e-b907-f506f92666ab"), byOrgName.map { it.id })
    assertTrue(
      WebSurveysList.filter(surveys, organizations, user, SurveyListFilter.All, "zzz").isEmpty()
    )
  }

  @Test
  fun sections_groupByOrganizationWithPersonalLast() {
    val sections =
      WebSurveysList.sections(
        state.viewModels.dashboardSurveys.uiState.value.surveys,
        state.viewModels.dashboardSurveys.uiState.value.organizations,
      )
    assertEquals(listOf(kfs, mekong, templateTesters, null), sections.map { it.organization })
    assertEquals(
      state.viewModels.dashboardSurveys.uiState.value.surveys.size,
      sections.sumOf { it.surveys.size },
    )
    assertNull(sections.last().organization)
    // Organizations without surveys get no section.
    assertTrue(
      sections.none { it.organization?.id == SampleOrganizationsData.OPEN_FORIS_COMMUNITY }
    )
  }

  @Test
  fun sections_placeClosedSurveysLastWithinEachSection_preservingRelativeOrder() {
    val template = state.viewModels.dashboardSurveys.uiState.value.surveys.first()
    val surveys =
      listOf(
        template.copy(
          id = "org-closed-1",
          organizationId = kfs.id,
          state = SurveyLifecycleState.CLOSED,
        ),
        template.copy(
          id = "org-open-1",
          organizationId = kfs.id,
          state = SurveyLifecycleState.PUBLISHED,
        ),
        template.copy(
          id = "org-archived",
          organizationId = kfs.id,
          state = SurveyLifecycleState.ARCHIVED,
        ),
        template.copy(
          id = "org-draft",
          organizationId = kfs.id,
          state = SurveyLifecycleState.DRAFT,
        ),
        template.copy(
          id = "org-closed-2",
          organizationId = kfs.id,
          state = SurveyLifecycleState.CLOSED,
        ),
        template.copy(
          id = "personal-closed",
          organizationId = null,
          state = SurveyLifecycleState.CLOSED,
        ),
        template.copy(
          id = "personal-open",
          organizationId = null,
          state = SurveyLifecycleState.PUBLISHED,
        ),
      )

    val sections = WebSurveysList.sections(surveys, listOf(kfs))

    assertEquals(
      listOf("org-open-1", "org-draft", "org-closed-1", "org-archived", "org-closed-2"),
      sections[0].surveys.map { it.id },
    )
    assertEquals(
      listOf("personal-open", "personal-closed"),
      sections[1].surveys.map { it.id },
    )
  }

  @Test
  fun createSurvey_addsAnOwnedSurveyInTheChosenOrganizationAndOpensIt() {
    val testState = WebAppState(dataHolder = sampleDataHolder())
    val before = testState.viewModels.dashboardSurveys.uiState.value.surveys.size
    val id = testState.createSurvey(title = "Mangrove Nursery Audit", organizationId = kfs.id)
    assertEquals(before + 1, testState.viewModels.dashboardSurveys.uiState.value.surveys.size)
    val created = testState.viewModels.dashboardSurveys.uiState.value.surveys.last()
    assertEquals(id, created.id)
    assertEquals("Mangrove Nursery Audit", created.title)
    assertEquals(user, created.ownerEmail)
    assertEquals(kfs.id, created.organizationId)
    assertEquals(id, testState.viewModels.dashboardSurveys.uiState.value.activeSurveyId)
    assertEquals(kfs.id, testState.dataHolder.appData.value.editorDraft.details.organizationId)
    assertEquals(user, testState.dataHolder.appData.value.editorDraft.sharing.ownerEmail)
    // A second survey with the same title gets its own random ID; a blank title gets a default.
    assertNotEquals(id, testState.createSurvey("Mangrove Nursery Audit"))
    val personal = testState.createSurvey("   ")
    assertEquals(
      "Untitled survey",
      testState.viewModels.dashboardSurveys.uiState.value.surveys.first { it.id == personal }.title,
    )
    assertNull(
      testState.viewModels.dashboardSurveys.uiState.value.surveys
        .first { it.id == personal }
        .organizationId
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

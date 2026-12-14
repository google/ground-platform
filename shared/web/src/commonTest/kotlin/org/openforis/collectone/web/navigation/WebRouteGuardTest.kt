/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.web.navigation

import kotlin.test.Test
import kotlin.test.assertEquals

class WebRouteGuardTest {

  private val synced =
    WebRouteAccess(
      hasCompletedInitialSync = true,
      surveyIds = setOf("survey-1", "survey-2"),
      activeSurveyId = "survey-1",
      canManageActiveSurvey = true,
    )

  private fun decide(
    route: WebRoute,
    access: WebRouteAccess = synced,
    hasBeenShown: Boolean = false,
  ) = WebRouteGuard.decide(route, access, hasBeenShown)

  private val unavailable = NavigationNotice.LINK_UNAVAILABLE

  @Test
  fun surveyPages_showTheActiveSurvey_andWaitWhileAnotherKnownSurveyOpens() {
    assertEquals(RouteDecision.Show, decide(SurveyDashboardRoute("survey-1")))
    assertEquals(RouteDecision.Show, decide(SurveyEditorRoute("survey-1")))
    assertEquals(RouteDecision.Wait, decide(SurveyDashboardRoute("survey-2")))
  }

  @Test
  fun anUnknownSurvey_waitsForTheInitialSync_thenGoesToTheSurveysListWithANotice() {
    val syncing = synced.copy(hasCompletedInitialSync = false)

    assertEquals(RouteDecision.Wait, decide(SurveyDashboardRoute("survey-9"), syncing))
    assertEquals(
      RouteDecision.Redirect(SurveysRoute, unavailable),
      decide(SurveyDashboardRoute("survey-9")),
    )
    assertEquals(
      RouteDecision.Redirect(SurveysRoute, unavailable),
      decide(SurveyEditorRoute("survey-9")),
    )
  }

  @Test
  fun aSurveyThatGoesAwayAfterShowing_returnsToTheSurveysListSilently() {
    assertEquals(
      RouteDecision.Redirect(SurveysRoute, notice = null),
      decide(SurveyDashboardRoute("survey-9"), hasBeenShown = true),
    )
  }

  @Test
  fun theSurveyEditor_ofASurveyTheUserCantManage_opensItsDashboard() {
    assertEquals(
      RouteDecision.Redirect(SurveyDashboardRoute("survey-1"), notice = null),
      decide(SurveyEditorRoute("survey-1"), synced.copy(canManageActiveSurvey = false)),
    )
  }

  @Test
  fun pagesWithoutAccessRules_alwaysShow() {
    for (route in listOf(SurveysRoute, CreateSurveyRoute())) {
      assertEquals(RouteDecision.Show, decide(route, synced.copy(hasCompletedInitialSync = false)))
    }
  }
}

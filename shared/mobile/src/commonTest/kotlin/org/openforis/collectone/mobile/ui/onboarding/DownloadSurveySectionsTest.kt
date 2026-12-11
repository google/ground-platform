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
package org.openforis.collectone.mobile.ui.onboarding

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.SurveyPreviewItem

/**
 * [downloadSurveySections] groups Download survey's list by organization name, in case-insensitive
 * order, with the surveys of no known organization last.
 */
class DownloadSurveySectionsTest {
  private fun survey(
    id: String,
    organizationId: String? = null,
    state: SurveyLifecycleState = SurveyLifecycleState.PUBLISHED,
  ) =
    SurveyPreviewItem(
      id = id,
      title = id,
      description = "",
      location = "",
      isDownloaded = false,
      entityCount = 0,
      organizationId = organizationId,
      state = state,
    )

  private fun List<Pair<String, List<SurveyPreviewItem>>>.ids() = map { (title, surveys) ->
    title to surveys.map { it.id }
  }

  @Test
  fun organizations_sortCaseInsensitively_andPublicComesLast() {
    val sections =
      downloadSurveySections(
        surveys =
          listOf(
            survey("public-1"),
            survey("zeta-1", "z"),
            survey("acme-1", "a"),
            survey("zeta-2", "z"),
          ),
        organizationNames = mapOf("z" to "Zeta Trust", "a" to "acme"),
        publicSectionTitle = "Public",
      )

    assertEquals(
      listOf(
        "acme" to listOf("acme-1"),
        "Zeta Trust" to listOf("zeta-1", "zeta-2"),
        "Public" to listOf("public-1"),
      ),
      sections.ids(),
    )
  }

  @Test
  fun surveyOfAnUnknownOrganization_goesToThePublicSection() {
    val sections =
      downloadSurveySections(
        surveys = listOf(survey("s1", "not-a-member"), survey("s2", "a")),
        organizationNames = mapOf("a" to "Acme"),
        publicSectionTitle = "Public",
      )

    assertEquals(listOf("Acme" to listOf("s2"), "Public" to listOf("s1")), sections.ids())
  }

  @Test
  fun noPublicSurveys_leavesOutThePublicSection() {
    val sections =
      downloadSurveySections(
        surveys = listOf(survey("s1", "a")),
        organizationNames = mapOf("a" to "Acme"),
        publicSectionTitle = "Public",
      )

    assertEquals(listOf("Acme" to listOf("s1")), sections.ids())
  }

  @Test
  fun organizationsWithTheSameName_shareOneSection() {
    val sections =
      downloadSurveySections(
        surveys = listOf(survey("s1", "a"), survey("s2", "b")),
        organizationNames = mapOf("a" to "Forest Service", "b" to "Forest Service"),
        publicSectionTitle = "Public",
      )

    assertEquals(listOf("Forest Service" to listOf("s1", "s2")), sections.ids())
  }

  @Test
  fun noSurveys_noSections() {
    assertTrue(downloadSurveySections(emptyList(), mapOf("a" to "Acme"), "Public").isEmpty())
  }

  @Test
  fun closedSurveys_sortToTheEndOfEachOrganizationAndPublicSection() {
    val sections =
      downloadSurveySections(
        surveys =
          listOf(
            survey("acme-closed-1", "a", SurveyLifecycleState.CLOSED),
            survey("acme-open-1", "a", SurveyLifecycleState.PUBLISHED),
            survey("acme-archived", "a", SurveyLifecycleState.ARCHIVED),
            survey("acme-open-2", "a", SurveyLifecycleState.PUBLISHED),
            survey("pub-closed", null, SurveyLifecycleState.CLOSED),
            survey("pub-open", null, SurveyLifecycleState.PUBLISHED),
          ),
        organizationNames = mapOf("a" to "Acme"),
        publicSectionTitle = "Public",
      )

    assertEquals(
      listOf(
        "Acme" to listOf("acme-open-1", "acme-open-2", "acme-closed-1", "acme-archived"),
        "Public" to listOf("pub-open", "pub-closed"),
      ),
      sections.ids(),
    )
  }

  @Test
  fun matchingStatusFilter_filtersOpenClosedAndAllSurveys() {
    val surveys =
      listOf(
        survey("open-1", state = SurveyLifecycleState.PUBLISHED),
        survey("closed-1", state = SurveyLifecycleState.CLOSED),
        survey("archived-1", state = SurveyLifecycleState.ARCHIVED),
        survey("open-2", state = SurveyLifecycleState.PUBLISHED),
      )

    assertEquals(
      listOf("open-1", "closed-1", "archived-1", "open-2"),
      surveys.matchingStatusFilter(DownloadSurveyFilter.ALL).map { it.id },
    )
    assertEquals(
      listOf("open-1", "open-2"),
      surveys.matchingStatusFilter(DownloadSurveyFilter.OPEN).map { it.id },
    )
    assertEquals(
      listOf("closed-1", "archived-1"),
      surveys.matchingStatusFilter(DownloadSurveyFilter.CLOSED).map { it.id },
    )
  }

  private fun isPinned(headerIndex: Int, firstVisibleIndex: Int, scrollOffset: Int) =
    isSectionHeaderPinned(
      headerIndex = headerIndex,
      firstVisibleItemIndex = firstVisibleIndex,
      firstVisibleItemScrollOffset = scrollOffset,
    )

  @Test
  fun sectionHeader_atItsOwnPlace_isNotPinned() {
    // The list hasn't scrolled, or has scrolled only within the items before the heading.
    assertFalse(isPinned(headerIndex = 0, firstVisibleIndex = 0, scrollOffset = 0))
    assertFalse(isPinned(headerIndex = 4, firstVisibleIndex = 2, scrollOffset = 30))
    assertFalse(isPinned(headerIndex = 4, firstVisibleIndex = 4, scrollOffset = 0))
  }

  @Test
  fun sectionHeader_scrolledPastItsOwnPlace_isPinned() {
    assertTrue(isPinned(headerIndex = 0, firstVisibleIndex = 0, scrollOffset = 1))
    assertTrue(isPinned(headerIndex = 0, firstVisibleIndex = 1, scrollOffset = 0))
    assertTrue(isPinned(headerIndex = 4, firstVisibleIndex = 6, scrollOffset = 12))
  }
}

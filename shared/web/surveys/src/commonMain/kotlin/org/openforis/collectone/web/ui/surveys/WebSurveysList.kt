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

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.web_personal_surveys
import org.openforis.collectone.web.resources.web_survey_access_owner
import org.openforis.collectone.web.resources.web_survey_access_shared
import org.openforis.collectone.web.resources.web_survey_filter_all
import org.openforis.collectone.web.resources.web_survey_filter_mine

/** Filter chips on the web surveys page. */
sealed interface SurveyListFilter {
  /** Every survey the user can open. */
  data object All : SurveyListFilter

  /** Surveys the user owns. */
  data object Mine : SurveyListFilter

  companion object {
    /** The chips to show: `All` and `My surveys`. */
    fun chips(): List<SurveyListFilter> = listOf(All, Mine)
  }
}

/** Display label of this filter chip: `All` or `My surveys`. */
val SurveyListFilter.label: String
  @Composable
  get() =
    when (this) {
      SurveyListFilter.All -> stringResource(Res.string.web_survey_filter_all)
      SurveyListFilter.Mine -> stringResource(Res.string.web_survey_filter_mine)
    }

/** How the signed-in user relates to a survey, shown as a chip on its card. */
enum class SurveyAccessLabel(val label: StringResource) {
  OWNER(Res.string.web_survey_access_owner),
  SHARED(Res.string.web_survey_access_shared),
}

/** A group of survey cards under one heading on the web surveys page. */
data class SurveyListSection(val surveys: List<SurveyPreviewItem>) {
  val title: String
    @Composable get() = stringResource(Res.string.web_personal_surveys)
}

/** Pure list logic behind the web surveys page, kept free of Compose so it can be unit tested. */
object WebSurveysList {
  /** Relationship between [userEmail] and [survey]. */
  fun accessLabel(survey: SurveyPreviewItem, userEmail: String): SurveyAccessLabel =
    if (survey.ownerEmail.equals(userEmail, ignoreCase = true)) {
      SurveyAccessLabel.OWNER
    } else {
      SurveyAccessLabel.SHARED
    }

  /** Surveys matching [filter] and the free-text [query] (title, description, or location). */
  fun filter(
    surveys: List<SurveyPreviewItem>,
    userEmail: String,
    filter: SurveyListFilter,
    query: String = "",
  ): List<SurveyPreviewItem> {
    val trimmed = query.trim()
    return surveys.filter { survey ->
      val inFilter =
        when (filter) {
          SurveyListFilter.All -> true
          SurveyListFilter.Mine -> survey.ownerEmail.equals(userEmail, ignoreCase = true)
        }
      inFilter &&
        (trimmed.isEmpty() ||
          survey.title.contains(trimmed, ignoreCase = true) ||
          survey.description.contains(trimmed, ignoreCase = true) ||
          survey.location.contains(trimmed, ignoreCase = true))
    }
  }

  /**
   * Groups [surveys] into a single section, with closed surveys last (so they sit right before the
   * "Create survey" card), preserving relative order among active surveys and among closed surveys.
   */
  fun sections(surveys: List<SurveyPreviewItem>): List<SurveyListSection> =
    if (surveys.isEmpty()) {
      emptyList()
    } else {
      listOf(SurveyListSection(surveys = surveys.sortedBy { survey -> survey.isClosed }))
    }
}

/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.v2.web.ui.impact

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.v2.web.domain.model.ImpactSummary
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.wizard_impact_adding_up
import org.openforis.collectone.v2.web.resources.wizard_impact_all_countries
import org.openforis.collectone.v2.web.resources.wizard_impact_all_of_collect_one
import org.openforis.collectone.v2.web.resources.wizard_impact_all_surveys
import org.openforis.collectone.v2.web.resources.wizard_impact_download_pdf
import org.openforis.collectone.v2.web.resources.wizard_impact_filter_country
import org.openforis.collectone.v2.web.resources.wizard_impact_filter_survey
import org.openforis.collectone.v2.web.resources.wizard_impact_global_subtitle_full
import org.openforis.collectone.v2.web.resources.wizard_impact_global_subtitle_published
import org.openforis.collectone.v2.web.resources.wizard_impact_no_numbers_for_this
import org.openforis.collectone.v2.web.resources.wizard_impact_organization_subtitle
import org.openforis.collectone.v2.web.resources.wizard_impact_survey_subtitle
import org.openforis.collectone.v2.web.resources.wizard_impact_title
import org.openforis.collectone.v2.web.ui.common.DropdownSelector
import org.openforis.collectone.v2.web.ui.impact.summary.ImpactContentMaxWidth
import org.openforis.collectone.v2.web.ui.impact.summary.ImpactSummaryContent

/**
 * The survey Impact tab of the web dashboard: what the survey's data adds up to, grouped by goal,
 * how it was used, and a PDF summary download.
 */
@Composable
internal fun SurveyImpactPane(
  summary: ImpactSummary?,
  isLoading: Boolean,
  onDownload: () -> Unit,
  modifier: Modifier = Modifier,
) {
  ImpactPage(
    title = stringResource(Res.string.wizard_impact_title),
    subtitle = stringResource(Res.string.wizard_impact_survey_subtitle),
    isLoading = isLoading,
    summary = summary,
    onDownload = onDownload,
    modifier = modifier,
  )
}

/**
 * One organization's numbers on the Impact page: its members' full view (filterable by survey and
 * country) or its published view (filterable by country only, since survey names aren't published),
 * with a PDF summary download.
 *
 * @param banner shown under the title, e.g. what the organization publishes.
 * @param headerActions extra buttons next to the download button.
 */
@Composable
internal fun OrganizationImpactPane(
  state: OrganizationImpactUiState?,
  isLoading: Boolean,
  onSurveyFilterChange: (String?) -> Unit,
  onCountryFilterChange: (String?) -> Unit,
  onDownload: () -> Unit,
  modifier: Modifier = Modifier,
  title: String = stringResource(Res.string.wizard_impact_title),
  subtitle: String = stringResource(Res.string.wizard_impact_organization_subtitle),
  banner: @Composable () -> Unit = {},
  headerActions: @Composable () -> Unit = {},
) {
  ImpactPage(
    title = title,
    subtitle = subtitle,
    isLoading = isLoading,
    summary = state?.summary,
    onDownload = onDownload,
    modifier = modifier,
    banner = banner,
    headerActions = headerActions,
    filters = {
      if (state != null && (state.surveys.isNotEmpty() || state.countries.size > 1)) {
        val allSurveys = stringResource(Res.string.wizard_impact_all_surveys)
        val allCountries = stringResource(Res.string.wizard_impact_all_countries)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          if (state.surveys.isNotEmpty()) {
            DropdownSelector(
              label = stringResource(Res.string.wizard_impact_filter_survey),
              selectedText =
                state.surveys.firstOrNull { it.id == state.filter.surveyId }?.title ?: allSurveys,
              options = listOf(null) + state.surveys.map { it.id },
              optionText = { id ->
                state.surveys.firstOrNull { it.id == id }?.title ?: allSurveys
              },
              onSelect = onSurveyFilterChange,
              modifier = Modifier.width(320.dp),
            )
          }
          DropdownSelector(
            label = stringResource(Res.string.wizard_impact_filter_country),
            selectedText =
              state.countries.firstOrNull { it.code == state.filter.countryCode }?.name
                ?: allCountries,
            options = listOf(null) + state.countries.map { it.code },
            optionText = { code ->
              state.countries.firstOrNull { it.code == code }?.name ?: allCountries
            },
            onSelect = onCountryFilterChange,
            modifier = Modifier.width(220.dp),
          )
        }
      }
    },
  )
}

/**
 * Numbers across all of Collect One: main goal totals from global standard fields,
 * organization-suggested indicators kept separate, countries, and how many map areas are kept
 * private. Everyone sees the published view; Managers of `"All users"` see every standard field.
 */
@Composable
internal fun GlobalImpactPane(
  summary: ImpactSummary?,
  isLoading: Boolean,
  onDownload: () -> Unit,
  modifier: Modifier = Modifier,
  banner: @Composable () -> Unit = {},
) {
  ImpactPage(
    title = stringResource(Res.string.wizard_impact_all_of_collect_one),
    subtitle =
      stringResource(
        if (summary?.isPublished == false) Res.string.wizard_impact_global_subtitle_full
        else Res.string.wizard_impact_global_subtitle_published
      ),
    isLoading = isLoading,
    summary = summary,
    onDownload = onDownload,
    modifier = modifier,
    banner = banner,
  )
}

@Composable
private fun ImpactPage(
  title: String,
  subtitle: String,
  isLoading: Boolean,
  summary: ImpactSummary?,
  onDownload: () -> Unit,
  modifier: Modifier = Modifier,
  banner: @Composable () -> Unit = {},
  headerActions: @Composable () -> Unit = {},
  filters: @Composable () -> Unit = {},
) {
  Column(
    modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
    verticalArrangement = Arrangement.spacedBy(24.dp),
  ) {
    Row(
      modifier = Modifier.widthIn(max = ImpactContentMaxWidth).fillMaxWidth(),
      verticalAlignment = Alignment.Top,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
          subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(Modifier.width(16.dp))
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        headerActions()
        if (summary != null && !summary.isBelowPublicationThreshold) {
          OutlinedButton(onClick = onDownload) {
            Icon(
              Icons.Outlined.Download,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.wizard_impact_download_pdf))
          }
        }
      }
    }
    Box(modifier = Modifier.widthIn(max = ImpactContentMaxWidth)) { banner() }
    filters()
    when {
      summary != null -> ImpactSummaryContent(summary)
      isLoading ->
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
          Text(
            stringResource(Res.string.wizard_impact_adding_up),
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      else ->
        Text(
          stringResource(Res.string.wizard_impact_no_numbers_for_this),
          style = MaterialTheme.typography.bodyMedium,
        )
    }
  }
}

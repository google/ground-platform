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
package org.openforis.collectone.v2.web.ui.impact.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.web.domain.model.ImpactFormat
import org.openforis.collectone.v2.web.domain.model.ImpactSummary
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.wizard_impact_by_country_and_map_area
import org.openforis.collectone.v2.web.resources.wizard_impact_by_country_and_map_area_supporting
import org.openforis.collectone.v2.web.resources.wizard_impact_countries
import org.openforis.collectone.v2.web.resources.wizard_impact_fewer_than_10
import org.openforis.collectone.v2.web.resources.wizard_impact_map_areas_kept_private
import org.openforis.collectone.v2.web.resources.wizard_impact_map_areas_with_numbers
import org.openforis.collectone.v2.web.resources.wizard_impact_map_features_in_private_areas
import org.openforis.collectone.v2.web.resources.wizard_impact_no_countries
import org.openforis.collectone.v2.web.resources.wizard_impact_not_enough_data_body
import org.openforis.collectone.v2.web.resources.wizard_impact_not_enough_data_title
import org.openforis.collectone.v2.web.resources.wizard_impact_organizations_not_included
import org.openforis.collectone.v2.web.resources.wizard_impact_organizations_not_included_detail
import org.openforis.collectone.v2.web.ui.text.PUBLICATION_MIN_FEATURES
import org.openforis.collectone.v2.web.ui.text.impactMeasurementText
import org.openforis.collectone.v2.web.ui.text.resolve

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GlobalPrivacy(summary: ImpactSummary) {
  ImpactSection(
    stringResource(Res.string.wizard_impact_by_country_and_map_area),
    stringResource(Res.string.wizard_impact_by_country_and_map_area_supporting),
  ) {
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      OutlinedCard(modifier = Modifier.width(IndicatorCardWidth)) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            stringResource(Res.string.wizard_impact_countries),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (summary.countries.isEmpty()) {
            Text(
              stringResource(Res.string.wizard_impact_no_countries),
              style = MaterialTheme.typography.bodyMedium,
            )
          }
          summary.countries.forEach { country ->
            LabeledCount(
              country.countryName,
              if (country.isSuppressed) {
                stringResource(Res.string.wizard_impact_fewer_than_10)
              } else {
                val area = impactMeasurementText(ImpactFormat.hectares(country.areaHa)).resolve()
                "${ImpactFormat.count(country.featureCount)} · $area"
              },
            )
          }
        }
      }
      summary.cells?.let { cells ->
        StatCard(
          label = stringResource(Res.string.wizard_impact_map_areas_kept_private),
          value = ImpactFormat.count(cells.suppressedCellCount.toLong()),
          detail =
            pluralStringResource(
              Res.plurals.wizard_impact_map_areas_with_numbers,
              cells.publishedCellCount,
              ImpactFormat.count(cells.publishedCellCount.toLong()),
            ) +
              " · " +
              pluralStringResource(
                Res.plurals.wizard_impact_map_features_in_private_areas,
                cells.suppressedFeatureCount.toQuantity(),
                ImpactFormat.count(cells.suppressedFeatureCount),
              ),
          modifier = Modifier.width(IndicatorCardWidth),
        )
      }
      if (summary.excludedOrganizationCount > 0) {
        StatCard(
          label = stringResource(Res.string.wizard_impact_organizations_not_included),
          value = ImpactFormat.count(summary.excludedOrganizationCount.toLong()),
          detail = stringResource(Res.string.wizard_impact_organizations_not_included_detail),
          modifier = Modifier.width(IndicatorCardWidth),
        )
      }
    }
  }
}

/** Shown instead of published numbers while an organization has too few map features. */
@Composable
internal fun BelowThresholdCard() {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = MaterialTheme.shapes.medium,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Icon(Icons.Outlined.Info, contentDescription = null)
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          stringResource(Res.string.wizard_impact_not_enough_data_title),
          style = MaterialTheme.typography.titleSmall,
        )
        Text(
          stringResource(Res.string.wizard_impact_not_enough_data_body, PUBLICATION_MIN_FEATURES),
          style = MaterialTheme.typography.bodyMedium,
        )
      }
    }
  }
}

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
package org.openforis.collectone.v2.app.ui.datacollection.form

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.resources.Res
import org.openforis.collectone.v2.app.resources.app_completed
import org.openforis.collectone.v2.app.resources.app_select
import org.openforis.collectone.v2.app.resources.app_selected_check
import org.openforis.collectone.v2.app.resources.app_submission_count
import org.openforis.collectone.v2.app.ui.common.GeoIdText
import org.openforis.collectone.v2.app.ui.common.geoIdLabelAffixes
import org.openforis.collectone.v2.app.ui.datacollection.submissions.SyncStatusIndicatorBadge
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.app.ui.text.wayfindingBadge
import org.openforis.collectone.v2.core.forms.ui.BadgeTone
import org.openforis.collectone.v2.core.forms.ui.TonalBadge
import org.openforis.collectone.v2.core.forms.ui.controls.AssistChip
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedCard

@Composable
internal fun EntityRefCandidateOptionCard(
  isEligible: Boolean,
  wayfindingBadge: String,
  candidate: GeospatialEntityItem,
  isSelected: Boolean,
  onSelect: () -> Unit,
) {
  OutlinedCard(
    onClick = { if (isEligible) onSelect() },
    enabled = isEligible,
    modifier =
      Modifier.fillMaxWidth()
        .then(
          if (isSelected) {
            Modifier.border(
              width = 1.5.dp,
              color = MaterialTheme.colorScheme.primary,
              shape = MaterialTheme.shapes.small,
            )
          } else {
            Modifier
          }
        ),
    shape = MaterialTheme.shapes.small,
    colors =
      CardDefaults.outlinedCardColors(
        containerColor =
          if (isSelected) {
            MaterialTheme.colorScheme.secondaryContainer
          } else {
            MaterialTheme.colorScheme.surface
          },
        contentColor =
          if (isSelected) {
            MaterialTheme.colorScheme.onSecondaryContainer
          } else {
            MaterialTheme.colorScheme.onSurface
          },
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text =
              listOf(candidate.markerSymbol, candidate.label)
                .filter { it.isNotEmpty() }
                .joinToString(" "),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color =
              if (isSelected) {
                MaterialTheme.colorScheme.onSecondaryContainer
              } else {
                MaterialTheme.colorScheme.onSurface
              },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
          )
          if (candidate.hasWorkflowStatus) {
            TonalBadge(
              text = candidate.mapStatusSummaryBadge,
              tone =
                when (candidate.markerSymbol) {
                  "✓" -> BadgeTone.PRIMARY
                  "◐" -> BadgeTone.TERTIARY
                  else -> BadgeTone.WARNING
                },
            )
          }
          SyncStatusIndicatorBadge(syncStatus = candidate.syncStatus)
        }
        val (geoIdPrefix, geoIdSuffix) = geoIdLabelAffixes()
        GeoIdText(
          entity = candidate,
          prefix = geoIdPrefix,
          suffix =
            if (wayfindingBadge.isNotEmpty()) "$geoIdSuffix • $wayfindingBadge" else geoIdSuffix,
          style = MaterialTheme.typography.labelSmall,
          color =
            if (isSelected) {
              MaterialTheme.colorScheme.onSecondaryContainer
            } else {
              MaterialTheme.colorScheme.primary
            },
        )
        Text(
          text =
            candidate.geometry?.type?.let { "${stringResource(it.labelRes)} • " }.orEmpty() +
              pluralStringResource(
                Res.plurals.app_submission_count,
                candidate.submissionCount,
                candidate.submissionCount,
              ),
          style = MaterialTheme.typography.labelSmall,
          color =
            if (isSelected) {
              MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
      }

      Spacer(modifier = Modifier.width(8.dp))

      if (isSelected) {
        TonalBadge(
          text = stringResource(Res.string.app_selected_check),
          tone = BadgeTone.PRIMARY,
        )
      } else if (isEligible) {
        AssistChip(
          onClick = onSelect,
          label = {
            Text(
              text = stringResource(Res.string.app_select),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              softWrap = false,
            )
          },
        )
      } else {
        TonalBadge(
          text = stringResource(Res.string.app_completed),
          tone = BadgeTone.NEUTRAL,
        )
      }
    }
  }
}

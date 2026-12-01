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
package org.openforis.collectone.v2.app.ui.datacollection.submissions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.CardDefaults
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
import org.openforis.collectone.v2.app.domain.model.FormSubmissionsGroup
import org.openforis.collectone.v2.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.v2.app.domain.model.SubmissionViewer
import org.openforis.collectone.v2.app.domain.model.updatedAtLabel
import org.openforis.collectone.v2.app.resources.Res
import org.openforis.collectone.v2.app.resources.app_form_action_subtitle
import org.openforis.collectone.v2.app.resources.app_latest
import org.openforis.collectone.v2.app.resources.app_submission_details
import org.openforis.collectone.v2.app.resources.app_target_no_feature
import org.openforis.collectone.v2.app.resources.app_target_no_feature_with_location
import org.openforis.collectone.v2.app.resources.app_target_with_entity
import org.openforis.collectone.v2.app.ui.common.collectorNameText
import org.openforis.collectone.v2.app.ui.text.coordinatesText
import org.openforis.collectone.v2.app.ui.text.targetTypeText
import org.openforis.collectone.v2.core.forms.ui.BadgeTone
import org.openforis.collectone.v2.core.forms.ui.TonalBadge
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedCard

/**
 * Shared component that renders chronological submissions grouped by form (`FormSubmissionGroup`),
 * used in both [EntityBottomSheetCard] (for a single entity's `1:N` submissions) and
 * [BottomSheetSearchableListContent] (for survey-wide submissions).
 */
@Composable
internal fun FormGroupedSubmissionsSection(
  groups: List<FormSubmissionsGroup>,
  viewer: SubmissionViewer,
  showTargetEntityLabel: Boolean,
  showFormActionSubtitle: Boolean,
  onSelectSubmission: (SubmissionPreviewItem) -> Unit,
  showSyncStatus: Boolean = true,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    groups.forEach { group ->
      val form = group.form
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        // Form Title Group Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(13.dp),
              )
              Text(
                text = form.title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            if (showFormActionSubtitle) {
              Text(
                text =
                  stringResource(Res.string.app_form_action_subtitle, form.ctaLabel, form.version),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }

        group.submissions.forEachIndexed { index, sub ->
          OutlinedCard(
            onClick = { onSelectSubmission(sub) },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            colors =
              CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                if (showTargetEntityLabel) {
                  val location = sub.location
                  val targetDisplayLabel =
                    if (sub.hasAttachedEntity) {
                      stringResource(
                        Res.string.app_target_with_entity,
                        sub.targetTypeText.resolve(),
                        sub.entityLabel,
                      )
                    } else if (location != null) {
                      stringResource(
                        Res.string.app_target_no_feature_with_location,
                        sub.targetTypeText.resolve(),
                        coordinatesText(location).resolve(),
                      )
                    } else {
                      stringResource(Res.string.app_target_no_feature, sub.targetTypeText.resolve())
                    }
                  Text(
                    text = targetDisplayLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
                Row(
                  horizontalArrangement = Arrangement.spacedBy(5.dp),
                  verticalAlignment = Alignment.Top,
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Person,
                    contentDescription = null,
                    tint =
                      if (showTargetEntityLabel) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                      } else {
                        MaterialTheme.colorScheme.onSurface
                      },
                    modifier = Modifier.padding(top = MetadataIconTopInset).size(13.dp),
                  )
                  Text(
                    text = collectorNameText(viewer, sub).resolve(),
                    style =
                      if (showTargetEntityLabel) {
                        MaterialTheme.typography.labelSmall
                      } else {
                        MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                      },
                    color =
                      if (showTargetEntityLabel) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                      } else {
                        MaterialTheme.colorScheme.onSurface
                      },
                  )
                  if (index == 0 && !showTargetEntityLabel) {
                    TonalBadge(
                      text = stringResource(Res.string.app_latest),
                      tone = BadgeTone.SECONDARY,
                    )
                  }
                }
                Row(
                  verticalAlignment = Alignment.Top,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = MetadataIconTopInset).size(11.dp),
                  )
                  Text(
                    text = "${sub.updatedAtLabel} • ${sub.formVersion}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }

              IconButton(onClick = { onSelectSubmission(sub) }, modifier = Modifier.size(32.dp)) {
                Icon(
                  imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                  contentDescription = stringResource(Res.string.app_submission_details),
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

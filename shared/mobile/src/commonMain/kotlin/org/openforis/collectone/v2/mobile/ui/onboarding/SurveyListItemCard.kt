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
package org.openforis.collectone.v2.mobile.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.v2.app.ui.common.ClosedSurveyThumbnailScrim
import org.openforis.collectone.v2.app.ui.common.SurveyVisibilityIcon
import org.openforis.collectone.v2.app.ui.common.grayscale
import org.openforis.collectone.v2.app.ui.map.SurveyMapThumbnail
import org.openforis.collectone.v2.core.forms.ui.BadgeTone
import org.openforis.collectone.v2.core.forms.ui.TonalBadge
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.DropdownMenuItem
import org.openforis.collectone.v2.core.forms.ui.controls.FilledTonalButton
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.v2.mobile.resources.Res
import org.openforis.collectone.v2.mobile.resources.mobile_available_offline
import org.openforis.collectone.v2.mobile.resources.mobile_download
import org.openforis.collectone.v2.mobile.resources.mobile_open
import org.openforis.collectone.v2.mobile.resources.mobile_remove_from_device
import org.openforis.collectone.v2.mobile.resources.mobile_survey_badge_private_submissions
import org.openforis.collectone.v2.mobile.resources.mobile_survey_badge_public_data
import org.openforis.collectone.v2.mobile.resources.mobile_survey_download_content_description
import org.openforis.collectone.v2.mobile.resources.mobile_survey_more_options_content_description
import org.openforis.collectone.v2.mobile.resources.mobile_survey_open_content_description
import org.openforis.collectone.v2.mobile.resources.mobile_unavailable

/**
 * Individual survey card showing:
 * - Map thumbnail placeholder (`SurveyMapThumbnail`), with an overflow menu on downloaded surveys
 *   (`Remove from device`, [onRemoveClick])
 * - Survey title and visibility icon
 * - Survey location & coordinates
 * - Organization the survey belongs to, if any
 * - Survey description
 * - `Available offline` next to the action to open the survey in the Main Survey UI (`Open`) on
 *   downloaded surveys, or a Download CTA
 *
 * Downloaded and other surveys share one outline; the action row tells them apart.
 */
@Composable
internal fun SurveyListItemCard(
  survey: SurveyPreviewItem,
  organizationName: String?,
  isDarkTheme: Boolean,
  onDownloadClick: () -> Unit,
  onRemoveClick: () -> Unit,
  onOpenSurveyClick: () -> Unit,
  traversalIndex: Float = 0f,
) {
  val cardBg =
    if (survey.isDownloaded) {
      MaterialTheme.colorScheme.surfaceContainerLow
    } else {
      MaterialTheme.colorScheme.surface
    }

  OutlinedCard(
    onClick = if (survey.isDownloaded) onOpenSurveyClick else onDownloadClick,
    modifier =
      Modifier.fillMaxWidth().height(308.dp).semantics(mergeDescendants = true) {
        role = Role.Button
        contentDescription = survey.title
        this.traversalIndex = traversalIndex
      },
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.outlinedCardColors(containerColor = cardBg),
    border = BorderStroke(width = 1.dp, color = MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      Box(modifier = Modifier.fillMaxWidth().height(136.dp)) {
        // The action row shows the downloaded status, so the thumbnail carries no badge.
        SurveyMapThumbnail(
          thumbnail = survey.thumbnail,
          isDownloaded = false,
          modifier = Modifier.fillMaxSize().grayscale(survey.isClosed),
        )
        if (survey.isClosed) {
          ClosedSurveyThumbnailScrim()
        }
        if (survey.isUnavailable) {
          Box(modifier = Modifier.align(Alignment.TopStart).padding(8.dp)) {
            TonalBadge(
              text = stringResource(Res.string.mobile_unavailable),
              tone = BadgeTone.ERROR,
              outlined = true,
            )
          }
        }
        if (survey.isDownloaded) {
          SurveyCardOverflowMenu(
            surveyTitle = survey.title,
            onRemoveClick = onRemoveClick,
            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
          )
        }
      }
      HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
      Column(
        modifier = Modifier.fillMaxWidth().weight(1f).padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().grayscale(survey.isClosed),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Text(
              text = survey.title,
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
              fontWeight = FontWeight.Bold,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            SurveyVisibilityIcon(
              survey = survey,
              publicDataLabel = stringResource(Res.string.mobile_survey_badge_public_data),
              privateSubmissionsLabel =
                stringResource(Res.string.mobile_survey_badge_private_submissions),
              showTooltip = false,
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.LocationOn,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(12.dp),
            )
            Text(
              text =
                if (organizationName != null) {
                  "${survey.location} · $organizationName"
                } else {
                  survey.location
                },
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Text(
            text = survey.description.ifBlank { " " },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 16.sp,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }

        SurveyCardActionRow(
          survey = survey,
          onDownloadClick = onDownloadClick,
          onOpenSurveyClick = onOpenSurveyClick,
        )
      }
    }
  }
}

/**
 * Bottom row of a survey card: `Available offline` and the `Open` button on a downloaded survey,
 * the `Download` button otherwise.
 */
@Composable
private fun SurveyCardActionRow(
  survey: SurveyPreviewItem,
  onDownloadClick: () -> Unit,
  onOpenSurveyClick: () -> Unit,
) {
  val openDescription =
    stringResource(Res.string.mobile_survey_open_content_description, survey.title)
  val downloadDescription =
    stringResource(Res.string.mobile_survey_download_content_description, survey.title)
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (survey.isDownloaded) {
      Row(
        modifier = Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Outlined.OfflinePin,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = stringResource(Res.string.mobile_available_offline),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      FilledTonalButton(
        onClick = onOpenSurveyClick,
        modifier =
          Modifier.height(40.dp).semantics(mergeDescendants = true) {
            role = Role.Button
            contentDescription = openDescription
          },
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
      ) {
        Text(
          text = stringResource(Res.string.mobile_open),
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          softWrap = false,
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
          contentDescription = null,
          modifier = Modifier.size(14.dp),
        )
      }
    } else {
      Spacer(modifier = Modifier.weight(1f))
      Button(
        onClick = onDownloadClick,
        modifier =
          Modifier.height(40.dp).semantics(mergeDescendants = true) {
            role = Role.Button
            contentDescription = downloadDescription
          },
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Download,
          contentDescription = null,
          modifier = Modifier.size(15.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = stringResource(Res.string.mobile_download),
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          softWrap = false,
        )
      }
    }
  }
}

/**
 * Overflow menu of a downloaded survey's card, over the top-right corner of its thumbnail. `Remove
 * from device` calls [onRemoveClick], which asks for confirmation before anything is removed.
 */
@Composable
private fun SurveyCardOverflowMenu(
  surveyTitle: String,
  onRemoveClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var isExpanded by remember { mutableStateOf(false) }
  Box(modifier = modifier) {
    // No fill, so the map shows through. The thumbnail is imagery, not a themed surface: the dots
    // are light with a dark edge, like the thumbnail's place labels, to read on any of it.
    IconButton(onClick = { isExpanded = true }) {
      Icon(
        imageVector = Icons.Outlined.MoreVert,
        contentDescription = null,
        tint = Color.Black.copy(alpha = 0.55f),
        modifier = Modifier.offset(x = 1.dp, y = 1.dp),
      )
      Icon(
        imageVector = Icons.Outlined.MoreVert,
        contentDescription =
          stringResource(Res.string.mobile_survey_more_options_content_description, surveyTitle),
        tint = Color.White,
      )
    }
    DropdownMenu(expanded = isExpanded, onDismissRequest = { isExpanded = false }) {
      DropdownMenuItem(
        text = { Text(stringResource(Res.string.mobile_remove_from_device)) },
        leadingIcon = { Icon(imageVector = Icons.Outlined.Delete, contentDescription = null) },
        onClick = {
          isExpanded = false
          onRemoveClick()
        },
      )
    }
  }
}

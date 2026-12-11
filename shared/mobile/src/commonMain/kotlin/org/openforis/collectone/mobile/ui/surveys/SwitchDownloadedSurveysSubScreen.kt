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
package org.openforis.collectone.mobile.ui.surveys

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.ui.common.ClosedSurveyThumbnailScrim
import org.openforis.collectone.app.ui.common.SurveyVisibilityIcon
import org.openforis.collectone.app.ui.common.grayscale
import org.openforis.collectone.app.ui.common.verticalScrollWithMouseDrag
import org.openforis.collectone.app.ui.map.SurveyMapThumbnail
import org.openforis.collectone.app.ui.text.labelRes
import org.openforis.collectone.mobile.resources.Res
import org.openforis.collectone.mobile.resources.mobile_back
import org.openforis.collectone.mobile.resources.mobile_browse_more_surveys
import org.openforis.collectone.mobile.resources.mobile_downloaded_surveys_count
import org.openforis.collectone.mobile.resources.mobile_downloaded_surveys_title
import org.openforis.collectone.mobile.resources.mobile_survey_badge_current
import org.openforis.collectone.mobile.resources.mobile_survey_badge_private_submissions
import org.openforis.collectone.mobile.resources.mobile_survey_badge_public_data
import org.openforis.collectone.mobile.resources.mobile_survey_location_entity_count
import org.openforis.collectone.mobile.resources.mobile_unavailable
import org.openforis.collectone.ui.BadgeTone
import org.openforis.collectone.ui.SurfaceAlphas
import org.openforis.collectone.ui.TonalBadge
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.OutlinedCard

/**
 * Separate screen accessible from the `"Surveys"` navigation drawer option showing ONLY the surveys
 * which have already been downloaded to the device, plus a primary action button (`"Browse &
 * download more surveys"`) which navigates to the full `Download surveys` screen.
 *
 * Tapping a survey's card opens it (or switches to it); the cards have no buttons of their own.
 *
 * @param downloadedSurveys the surveys downloaded to the device. The one with [activeSurveyId] (the
 *   survey the user has open) is listed first, highlighted, and marked `Current survey`.
 * @param onOpenSurvey opens a survey in the Main Survey UI.
 * @param onBrowseMoreSurveys opens the full `Download surveys` screen.
 * @param onBack closes the sub-screen from the Back arrow at the top left; null hides the arrow
 *   (when there is nothing to return to).
 */
@Composable
internal fun SwitchDownloadedSurveysSubScreen(
  downloadedSurveys: List<SurveyPreviewItem>,
  activeSurveyId: String,
  onOpenSurvey: (surveyId: String) -> Unit,
  onBrowseMoreSurveys: () -> Unit,
  onBack: (() -> Unit)?,
) {
  val downloadedList =
    remember(downloadedSurveys, activeSurveyId) {
      currentSurveyFirst(downloadedSurveys, activeSurveyId)
    }

  Box(modifier = Modifier.fillMaxSize()) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .verticalScrollWithMouseDrag(rememberScrollState())
          .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 84.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      SwitchDownloadedSurveysHeader(count = downloadedList.size, onBack = onBack)

      downloadedList.forEach { survey ->
        DownloadedSurveyCard(
          survey = survey,
          isActive = survey.id == activeSurveyId,
          onClick = { onOpenSurvey(survey.id) },
        )
      }
    }

    Button(
      onClick = onBrowseMoreSurveys,
      modifier =
        Modifier.align(Alignment.BottomCenter)
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 16.dp)
          .height(48.dp),
      shape = MaterialTheme.shapes.medium,
      elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp, pressedElevation = 8.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.Download,
        contentDescription = null,
        modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = stringResource(Res.string.mobile_browse_more_surveys),
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
      )
    }
  }
}

@Composable
private fun SwitchDownloadedSurveysHeader(count: Int, onBack: (() -> Unit)?) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (onBack != null) {
        IconButton(onClick = onBack) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = stringResource(Res.string.mobile_back),
          )
        }
      } else {
        Icon(
          imageVector = Icons.Outlined.SwapHoriz,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(22.dp),
        )
      }
      Column {
        Text(
          text = stringResource(Res.string.mobile_downloaded_surveys_title),
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = pluralStringResource(Res.plurals.mobile_downloaded_surveys_count, count, count),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun DownloadedSurveyCard(
  survey: SurveyPreviewItem,
  isActive: Boolean,
  onClick: () -> Unit,
) {
  OutlinedCard(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().height(260.dp),
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(width = 1.dp, color = MaterialTheme.colorScheme.outlineVariant),
    colors =
      CardDefaults.outlinedCardColors(
        containerColor =
          if (isActive) MaterialTheme.colorScheme.secondaryContainer
          else MaterialTheme.colorScheme.surface,
        contentColor =
          if (isActive) MaterialTheme.colorScheme.onSecondaryContainer
          else MaterialTheme.colorScheme.onSurface,
      ),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      DownloadedSurveyCardThumbnail(survey = survey, isActive = isActive)
      HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
      DownloadedSurveyCardBody(
        survey = survey,
        isActive = isActive,
        modifier = Modifier.fillMaxWidth().weight(1f).padding(14.dp),
      )
    }
  }
}

@Composable
private fun DownloadedSurveyCardThumbnail(survey: SurveyPreviewItem, isActive: Boolean) {
  Box(modifier = Modifier.fillMaxWidth().height(120.dp)) {
    SurveyMapThumbnail(
      thumbnail = survey.thumbnail,
      isDownloaded = false,
      modifier = Modifier.fillMaxSize().grayscale(survey.isClosed),
    )
    if (survey.isClosed) {
      ClosedSurveyThumbnailScrim()
    }
    if (isActive || survey.isClosed || survey.isUnavailable) {
      Row(
        modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (isActive) {
          TonalBadge(
            text = stringResource(Res.string.mobile_survey_badge_current),
            tone = BadgeTone.PRIMARY,
            outlined = true,
          )
        }
        if (survey.isClosed) {
          TonalBadge(
            text = stringResource(survey.state.labelRes),
            tone = BadgeTone.NEUTRAL,
            outlined = true,
          )
        }
        if (survey.isUnavailable) {
          TonalBadge(
            text = stringResource(Res.string.mobile_unavailable),
            tone = BadgeTone.ERROR,
            outlined = true,
          )
        }
      }
    }
  }
}

@Composable
private fun DownloadedSurveyCardBody(
  survey: SurveyPreviewItem,
  isActive: Boolean,
  modifier: Modifier = Modifier,
) {
  val titleColor =
    if (isActive) MaterialTheme.colorScheme.onSecondaryContainer
    else MaterialTheme.colorScheme.onSurface
  val metaColor =
    if (isActive) MaterialTheme.colorScheme.onSecondaryContainer
    else MaterialTheme.colorScheme.primary
  val descColor =
    if (isActive) MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = SurfaceAlphas.STRONG)
    else MaterialTheme.colorScheme.onSurfaceVariant
  val iconTint =
    if (isActive) MaterialTheme.colorScheme.onSecondaryContainer
    else MaterialTheme.colorScheme.onSurfaceVariant

  Column(
    modifier = modifier.grayscale(survey.isClosed),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Text(
        text = survey.title,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = titleColor,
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
        tint = iconTint,
      )
    }
    Text(
      text =
        pluralStringResource(
          Res.plurals.mobile_survey_location_entity_count,
          survey.entityCount,
          survey.location,
          survey.entityCount,
        ),
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
      color = metaColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = survey.description.ifBlank { " " },
      style = MaterialTheme.typography.bodySmall,
      color = descColor,
      minLines = 2,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

/**
 * [surveys] with the survey the user has open ([currentSurveyId]) moved to the top; the others keep
 * their order. Unchanged when no survey in the list has that ID.
 */
internal fun currentSurveyFirst(
  surveys: List<SurveyPreviewItem>,
  currentSurveyId: String,
): List<SurveyPreviewItem> {
  val (current, others) = surveys.partition { it.id == currentSurveyId }
  return current + others
}

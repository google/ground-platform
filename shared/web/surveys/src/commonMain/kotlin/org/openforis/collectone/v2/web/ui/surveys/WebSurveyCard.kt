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
package org.openforis.collectone.v2.web.ui.surveys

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.v2.app.ui.common.ClosedSurveyThumbnailScrim
import org.openforis.collectone.v2.app.ui.common.SurveyVisibilityIcon
import org.openforis.collectone.v2.app.ui.common.grayscale
import org.openforis.collectone.v2.app.ui.map.SurveyMapThumbnail
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.core.forms.ui.BadgeTone
import org.openforis.collectone.v2.core.forms.ui.TonalBadge
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.Card
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.web_no_description_yet
import org.openforis.collectone.v2.web.resources.web_outcome_prompt_label
import org.openforis.collectone.v2.web.resources.web_private_submissions
import org.openforis.collectone.v2.web.resources.web_public_data
import org.openforis.collectone.v2.web.resources.web_survey_location_count

internal val SurveyCardWidth = 320.dp

private val SurveyCardHeroHeight = 140.dp

/**
 * Opacity of a closed survey's map thumbnail, so the card reads as inactive but stays clickable.
 */
private const val CLOSED_SURVEY_THUMBNAIL_ALPHA = 0.5f

/**
 * One survey on the web surveys page (and, later, on an organization's Surveys tab). Closed and
 * archived surveys are labeled; [showOutcomePrompt] adds the "Was this data used?" badge, which
 * runs [onOutcomePromptClick].
 */
@Composable
fun WebSurveyCard(
  survey: SurveyPreviewItem,
  access: SurveyAccessLabel,
  isActive: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  showOutcomePrompt: Boolean = false,
  onOutcomePromptClick: () -> Unit = {},
  outlined: Boolean = false,
  traversalIndex: Float = 0f,
) {
  Card(
    onClick = onClick,
    modifier =
      modifier.width(SurveyCardWidth).semantics(mergeDescendants = true) {
        role = Role.Button
        contentDescription = survey.title
        this.traversalIndex = traversalIndex
      },
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border =
      when {
        isActive -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        outlined -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        else -> null
      },
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      WebSurveyCardHero(
        survey = survey,
        showOutcomePrompt = showOutcomePrompt,
        onOutcomePromptClick = onOutcomePromptClick,
      )
      HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
      WebSurveyCardBody(
        survey = survey,
        access = access,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
private fun WebSurveyCardHero(
  survey: SurveyPreviewItem,
  showOutcomePrompt: Boolean,
  onOutcomePromptClick: () -> Unit,
) {
  Box(modifier = Modifier.fillMaxWidth().height(SurveyCardHeroHeight)) {
    SurveyMapThumbnail(
      thumbnail = survey.thumbnail,
      isDownloaded = false,
      modifier =
        Modifier.fillMaxSize()
          .grayscale(survey.isClosed)
          .alpha(if (survey.isClosed) CLOSED_SURVEY_THUMBNAIL_ALPHA else 1f),
    )
    if (survey.isClosed) {
      ClosedSurveyThumbnailScrim()
    }
    val hasOverlayBadge = survey.isDraft || survey.isClosed
    if (hasOverlayBadge) {
      Row(
        modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (survey.isDraft) {
          TonalBadge(
            text = stringResource(survey.state.labelRes),
            tone = BadgeTone.WARNING,
            outlined = true,
          )
        } else if (survey.isClosed) {
          TonalBadge(
            text = stringResource(survey.state.labelRes),
            tone = BadgeTone.NEUTRAL,
            outlined = true,
          )
        }
      }
    }
    if (showOutcomePrompt) {
      OutcomePromptBadge(
        onClick = onOutcomePromptClick,
        modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
      )
    }
  }
}

@Composable
private fun WebSurveyCardBody(
  survey: SurveyPreviewItem,
  access: SurveyAccessLabel,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.padding(14.dp)) {
    Column(modifier = Modifier.fillMaxWidth().grayscale(survey.isClosed)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
      ) {
        Text(
          text = survey.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          lineHeight = 18.sp,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        SurveyVisibilityIcon(
          survey = survey,
          publicDataLabel = stringResource(Res.string.web_public_data),
          privateSubmissionsLabel = stringResource(Res.string.web_private_submissions),
        )
      }
      Spacer(modifier = Modifier.height(4.dp))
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
          text = survey.location,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = survey.description.ifBlank { stringResource(Res.string.web_no_description_yet) },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        lineHeight = 16.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Spacer(modifier = Modifier.height(12.dp))
    WebSurveyCardFooter(survey = survey, access = access)
  }
}

@Composable
private fun WebSurveyCardFooter(
  survey: SurveyPreviewItem,
  access: SurveyAccessLabel,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    val isOwner = access == SurveyAccessLabel.OWNER
    val badgeContentColor =
      if (isOwner) MaterialTheme.colorScheme.onPrimaryContainer
      else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
      modifier = Modifier.weight(1f, fill = false),
      shape = MaterialTheme.shapes.extraSmall,
      color =
        if (isOwner) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
      contentColor = badgeContentColor,
    ) {
      Text(
        text = stringResource(access.label),
        style = MaterialTheme.typography.labelSmall,
        color = badgeContentColor,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        softWrap = false,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
      )
    }
    Spacer(modifier = Modifier.width(8.dp))
    Text(
      text =
        pluralStringResource(
          Res.plurals.web_survey_location_count,
          survey.entityCount,
          survey.entityCount,
        ),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      fontWeight = FontWeight.Normal,
      maxLines = 1,
      softWrap = false,
    )
  }
}

/** Gentle tonal badge asking whether a closed survey's data was used; opens the outcome card. */
@Composable
private fun OutcomePromptBadge(onClick: () -> Unit, modifier: Modifier = Modifier) {
  val outcomePromptLabel = stringResource(Res.string.web_outcome_prompt_label)
  Surface(
    onClick = onClick,
    modifier =
      modifier.semantics(mergeDescendants = true) {
        role = Role.Button
        contentDescription = outcomePromptLabel
      },
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.tertiaryContainer,
    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Outlined.Lightbulb,
        contentDescription = null,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = outcomePromptLabel,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
      )
    }
  }
}

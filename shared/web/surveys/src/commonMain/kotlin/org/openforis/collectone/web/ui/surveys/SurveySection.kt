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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal val SurveyCardSpacing = 16.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SurveySection(
  section: SurveyListSection,
  userEmail: String,
  activeSurveyId: String,
  onOpenSurvey: (String) -> Unit,
  traversalIndex: Float = 0f,
  /**
   * Starts a new survey from an action card at the end of the section's surveys; `null` hides it.
   */
  onCreateSurvey: (() -> Unit)? = null,
) {
  Column(
    modifier =
      Modifier.semantics {
        isTraversalGroup = true
        this.traversalIndex = traversalIndex
      },
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    SectionHeading(section = section)
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(SurveyCardSpacing),
      verticalArrangement = Arrangement.spacedBy(SurveyCardSpacing),
    ) {
      section.surveys.forEachIndexed { index, survey ->
        WebSurveyCard(
          survey = survey,
          access = WebSurveysList.accessLabel(survey, userEmail),
          isActive = survey.id == activeSurveyId,
          onClick = { onOpenSurvey(survey.id) },
          modifier = Modifier.fillMaxRowHeight(),
          traversalIndex = (index + 1).toFloat(),
        )
      }
      if (onCreateSurvey != null) {
        CreateSurveyCard(
          onClick = onCreateSurvey,
          modifier = Modifier.fillMaxRowHeight(),
          traversalIndex = (section.surveys.size + 1).toFloat(),
        )
      }
    }
  }
}

@Composable
private fun SectionHeading(section: SurveyListSection) {
  Row(
    modifier =
      Modifier.semantics(mergeDescendants = true) {
        heading()
        traversalIndex = 0f
      },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(
      imageVector = Icons.Outlined.Groups,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(28.dp),
    )
    Text(
      text = section.title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
    )
    Text(
      text = "${section.surveys.size}",
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

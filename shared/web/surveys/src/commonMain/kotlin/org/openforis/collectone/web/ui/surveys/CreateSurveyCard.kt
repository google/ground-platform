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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.ui.controls.Card
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.create_survey_hero
import org.openforis.collectone.web.resources.web_create_survey

/**
 * Minimum height of the body below the hero when no survey card beside it sets the row's height.
 */
private val CreateSurveyCardBodyMinHeight = 120.dp

/**
 * Placeholder card of the web surveys page that starts a new survey: as wide as a [WebSurveyCard],
 * with an illustrated hero matching [WebSurveyCard]'s thumbnail slot and a "Create survey" action
 * below.
 */
@Composable
internal fun CreateSurveyCard(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  traversalIndex: Float = 0f,
) {
  val label = stringResource(Res.string.web_create_survey)
  Card(
    onClick = onClick,
    modifier =
      modifier.width(SurveyCardWidth).semantics(mergeDescendants = true) {
        role = Role.Button
        contentDescription = label
        this.traversalIndex = traversalIndex
      },
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      Image(
        painter = painterResource(Res.drawable.create_survey_hero),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxWidth().height(SurveyCardHeroHeight),
      )
      HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
      // Fills the remaining card height when a row of survey cards sets its height, and keeps a
      // minimum otherwise.
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .weight(1f, fill = true)
            .heightIn(min = CreateSurveyCardBodyMinHeight)
            .padding(16.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
          ) {
            Icon(
              imageVector = Icons.Outlined.Add,
              contentDescription = null,
              modifier = Modifier.padding(12.dp).size(24.dp),
            )
          }
          Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }
  }
}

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
package org.openforis.collectone.v2.web.ui.surveyeditor.care

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.ui.AppStaticColors
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.wizard_care_criterion_met
import org.openforis.collectone.v2.web.resources.wizard_care_criterion_not_met
import org.openforis.collectone.v2.web.resources.wizard_care_excluded_from_aggregates
import org.openforis.collectone.v2.web.resources.wizard_care_learn_more

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CareDetailsSection(
  conformity: CareConformity,
  expanded: Boolean,
  rowRequesters: MutableMap<String, BringIntoViewRequester>,
  onShowExplainer: () -> Unit,
) {
  AnimatedVisibility(
    visible = expanded,
    enter = expandVertically() + fadeIn(),
    exit = shrinkVertically() + fadeOut(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 4.dp).padding(top = 4.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Column(
        modifier = Modifier.padding(start = 34.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        conformity.excludedOrganizationName?.let { organizationName ->
          Text(
            text =
              stringResource(
                Res.string.wizard_care_excluded_from_aggregates,
                organizationName,
              ),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
          )
        }
        TextButton(
          onClick = onShowExplainer,
          contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
        ) {
          Icon(
            Icons.AutoMirrored.Outlined.HelpOutline,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text(stringResource(Res.string.wizard_care_learn_more))
        }
      }
      conformity.criteria.forEach { criterion ->
        val requester = rowRequesters.getOrPut(criterion.code) { BringIntoViewRequester() }
        CareCriterionRow(criterion, Modifier.bringIntoViewRequester(requester))
      }
    }
  }
}

/**
 * One CARE / FPIC criterion: a check when the survey meets it or a warning when it doesn't, its
 * code, title, and source standard, and what it means for this survey in its current state.
 */
@Composable
private fun CareCriterionRow(criterion: CareGovernanceCriterion, modifier: Modifier = Modifier) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
    contentColor = MaterialTheme.colorScheme.onSurface,
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector =
          if (criterion.isSatisfied) Icons.Filled.CheckCircle else Icons.Outlined.Warning,
        contentDescription =
          stringResource(
            if (criterion.isSatisfied) Res.string.wizard_care_criterion_met
            else Res.string.wizard_care_criterion_not_met
          ),
        tint =
          if (criterion.isSatisfied) MaterialTheme.colorScheme.primary else AppStaticColors.Yellow,
        modifier = Modifier.padding(top = 1.dp).size(18.dp),
      )
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "${criterion.code} · ${stringResource(criterion.title)}",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = stringResource(criterion.standard),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Text(
          text = stringResource(criterion.description),
          style = MaterialTheme.typography.bodySmall,
          color =
            if (criterion.isSatisfied) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }
}

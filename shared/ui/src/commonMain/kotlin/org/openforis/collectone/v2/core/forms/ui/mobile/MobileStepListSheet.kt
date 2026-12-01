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
package org.openforis.collectone.v2.core.forms.ui.mobile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.model.ValidationStatus
import org.openforis.collectone.v2.core.forms.ui.BadgeTone
import org.openforis.collectone.v2.core.forms.ui.FormRunnerViewModel
import org.openforis.collectone.v2.core.forms.ui.FormWizardStep
import org.openforis.collectone.v2.core.forms.ui.TonalBadge
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.v2.core.forms.ui.resolve
import org.openforis.collectone.v2.core.forms.ui.resources.Res
import org.openforis.collectone.v2.core.forms.ui.resources.forms_all_form_steps
import org.openforis.collectone.v2.core.forms.ui.resources.forms_close_step_list
import org.openforis.collectone.v2.core.forms.ui.resources.forms_step_list_item

/**
 * The list of all form steps shown in the bottom sheet the step counter chip opens: a heading with
 * a close button, and one row per step that jumps to it (closing the sheet) when tapped.
 */
@Composable
internal fun StepListSheetContent(controller: FormRunnerViewModel) {
  val colors = MaterialTheme.colorScheme
  val uiState by controller.uiState.collectAsState()
  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = stringResource(Res.string.forms_all_form_steps, uiState.totalSteps),
        style = MaterialTheme.typography.titleMedium,
        color = colors.onSurface,
        modifier = Modifier.weight(1f).semantics { heading() },
      )
      IconButton(onClick = { controller.closeOverview() }) {
        Icon(
          imageVector = Icons.Default.Close,
          contentDescription = stringResource(Res.string.forms_close_step_list),
        )
      }
    }
    Column(
      modifier =
        Modifier.weight(1f, fill = false)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      uiState.steps.forEachIndexed { idx, step ->
        val isCurrent = idx == uiState.currentStepIndex
        OutlinedCard(
          onClick = { controller.jumpToStep(idx) },
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.medium,
          colors =
            CardDefaults.outlinedCardColors(
              containerColor =
                if (isCurrent) colors.primaryContainer else colors.surfaceContainerLowest,
              contentColor = if (isCurrent) colors.onPrimaryContainer else colors.onSurface,
            ),
          border =
            BorderStroke(
              width = if (isCurrent) 2.dp else 1.dp,
              color = if (isCurrent) colors.primary else colors.outlineVariant,
            ),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              if (step.breadcrumbs.isNotEmpty()) {
                Text(
                  text = step.breadcrumbs.joinToString(" › "),
                  style =
                    MaterialTheme.typography.labelSmall.copy(
                      color = if (isCurrent) colors.onPrimaryContainer else colors.onSurfaceVariant
                    ),
                )
              }
              Text(
                text =
                  stringResource(Res.string.forms_step_list_item, idx + 1, step.title.resolve()),
                style =
                  MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    color = if (isCurrent) colors.onPrimaryContainer else colors.onSurface,
                  ),
              )
            }
            if (step is FormWizardStep.QuestionStep) {
              val fs = step.control.fieldState
              val isInvalid = fs.validationStatus is ValidationStatus.Invalid
              TonalBadge(
                text =
                  when {
                    isInvalid -> "!"
                    !fs.isEmpty -> "✓"
                    fs.isRequired -> "*"
                    else -> "•"
                  },
                tone =
                  when {
                    isInvalid -> BadgeTone.ERROR
                    !fs.isEmpty -> BadgeTone.PRIMARY
                    else -> BadgeTone.NEUTRAL
                  },
              )
            }
          }
        }
      }
    }
  }
}

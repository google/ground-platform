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
package org.openforis.collectone.web.ui.wizard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.ui.controls.Button
import org.openforis.collectone.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.core.forms.ui.controls.clickable
import org.openforis.collectone.web.domain.model.editor.CreateSurveyWizardStep
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.wizard_back
import org.openforis.collectone.web.resources.wizard_cancel
import org.openforis.collectone.web.resources.wizard_create_survey
import org.openforis.collectone.web.resources.wizard_next
import org.openforis.collectone.web.resources.wizard_required_field_missing
import org.openforis.collectone.web.resources.wizard_saving_survey
import org.openforis.collectone.web.resources.wizard_skip_for_now
import org.openforis.collectone.web.ui.text.labelRes

@Composable
private fun WizardInlineStepper(
  currentStep: CreateSurveyWizardStep,
  canAdvanceFromCurrent: Boolean,
  onSelectStep: (CreateSurveyWizardStep) -> Unit,
) {
  Row(
    modifier = Modifier.horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    CreateSurveyWizardStep.entries.forEachIndexed { index, step ->
      WizardStepChip(
        step = step,
        isCurrent = step == currentStep,
        isCompleted = step.ordinal < currentStep.ordinal,
        isNext = step.ordinal == currentStep.ordinal + 1,
        canAdvanceFromCurrent = canAdvanceFromCurrent,
        onClick = { onSelectStep(step) },
      )
      if (index < CreateSurveyWizardStep.entries.lastIndex) {
        Text(
          text = "→",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun WizardStepChip(
  step: CreateSurveyWizardStep,
  isCurrent: Boolean,
  isCompleted: Boolean,
  isNext: Boolean,
  canAdvanceFromCurrent: Boolean,
  onClick: () -> Unit,
) {
  val stepChipShape = RoundedCornerShape(18.dp)
  Surface(
    shape = stepChipShape,
    color =
      when {
        isCurrent -> MaterialTheme.colorScheme.primaryContainer
        isCompleted -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
        else -> MaterialTheme.colorScheme.surfaceContainer
      },
    contentColor =
      when {
        isCurrent -> MaterialTheme.colorScheme.onPrimaryContainer
        isCompleted -> MaterialTheme.colorScheme.onSecondaryContainer
        isNext && canAdvanceFromCurrent -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant
      },
    border = if (isCurrent) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
    modifier =
      Modifier.clip(stepChipShape).clickable(enabled = isCompleted || isNext, onClick = onClick),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Box(
        modifier =
          Modifier.size(18.dp)
            .background(
              color =
                when {
                  isCurrent -> MaterialTheme.colorScheme.primary
                  isCompleted -> MaterialTheme.colorScheme.secondary
                  else -> MaterialTheme.colorScheme.surfaceContainerHighest
                },
              shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
      ) {
        if (isCompleted) {
          Icon(
            Icons.Outlined.Check,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondary,
            modifier = Modifier.size(12.dp),
          )
        } else {
          Text(
            text = "${step.stepNumber}",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color =
              if (isCurrent) MaterialTheme.colorScheme.onPrimary
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Text(
        text = stringResource(step.labelRes),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
internal fun WizardBottomBar(
  uiState: CreateSurveyWizardUiState,
  actions: CreateSurveyWizardActions,
  onCancelClick: () -> Unit,
) {
  val step = uiState.currentStep
  val isFirst = step == CreateSurveyWizardStep.OVERVIEW
  val isLast = step == CreateSurveyWizardStep.SHARING
  Surface(
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 2.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      WizardBottomLeadingAction(
        isFirst = isFirst,
        onBack = actions::previousStep,
        onCancel = onCancelClick,
      )
      Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
        WizardInlineStepper(
          currentStep = uiState.currentStep,
          canAdvanceFromCurrent = uiState.canProceedFromCurrentStep,
          onSelectStep = actions::selectStep,
        )
      }
      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (uiState.currentStepValidationMessage != null) WizardValidationErrorChip()
        if (uiState.canSkipCurrentStep) {
          TextButton(onClick = actions::skipStep) {
            Text(stringResource(Res.string.wizard_skip_for_now))
          }
        }
        WizardPrimaryActionButton(isLast = isLast, uiState = uiState, actions = actions)
      }
    }
  }
}

@Composable
private fun WizardBottomLeadingAction(
  isFirst: Boolean,
  onBack: () -> Unit,
  onCancel: () -> Unit,
) {
  Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    if (!isFirst) {
      OutlinedButton(onClick = onBack) {
        Icon(
          Icons.AutoMirrored.Outlined.ArrowBack,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(stringResource(Res.string.wizard_back))
      }
    } else {
      TextButton(onClick = onCancel) { Text(stringResource(Res.string.wizard_cancel)) }
    }
  }
}

@Composable
private fun WizardValidationErrorChip() {
  Surface(
    color = MaterialTheme.colorScheme.errorContainer,
    contentColor = MaterialTheme.colorScheme.onErrorContainer,
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        Icons.Outlined.ErrorOutline,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.error,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = stringResource(Res.string.wizard_required_field_missing),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onErrorContainer,
      )
    }
  }
}

@Composable
private fun WizardPrimaryActionButton(
  isLast: Boolean,
  uiState: CreateSurveyWizardUiState,
  actions: CreateSurveyWizardActions,
) {
  if (isLast) {
    Button(
      onClick = actions::finishWizard,
      enabled = uiState.canProceedFromCurrentStep && !uiState.isFinishing,
    ) {
      if (uiState.isFinishing) {
        CircularProgressIndicator(
          modifier = Modifier.size(16.dp),
          strokeWidth = 2.dp,
          color = LocalContentColor.current,
        )
        Spacer(Modifier.width(8.dp))
        Text(stringResource(Res.string.wizard_saving_survey))
      } else {
        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(Res.string.wizard_create_survey))
      }
    }
  } else {
    Button(onClick = actions::nextStep) {
      Text(stringResource(Res.string.wizard_next))
      Spacer(Modifier.width(6.dp))
      Icon(
        Icons.AutoMirrored.Outlined.ArrowForward,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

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
package org.openforis.collectone.v2.core.forms.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.model.FinalizationResult
import org.openforis.collectone.v2.core.forms.ui.controls.AssistChip
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.Card
import org.openforis.collectone.v2.core.forms.ui.controls.FilterChip
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.mobile.BreadcrumbBar
import org.openforis.collectone.v2.core.forms.ui.mobile.FormSummaryScreenContent
import org.openforis.collectone.v2.core.forms.ui.mobile.LanguageIcon
import org.openforis.collectone.v2.core.forms.ui.mobile.MobileFormTopBar
import org.openforis.collectone.v2.core.forms.ui.mobile.RepeatEntryBar
import org.openforis.collectone.v2.core.forms.ui.mobile.StepListSheetContent
import org.openforis.collectone.v2.core.forms.ui.resources.Res
import org.openforis.collectone.v2.core.forms.ui.resources.forms_back
import org.openforis.collectone.v2.core.forms.ui.resources.forms_blocker_location
import org.openforis.collectone.v2.core.forms.ui.resources.forms_blocker_optional
import org.openforis.collectone.v2.core.forms.ui.resources.forms_blocker_required
import org.openforis.collectone.v2.core.forms.ui.resources.forms_language
import org.openforis.collectone.v2.core.forms.ui.resources.forms_next
import org.openforis.collectone.v2.core.forms.ui.resources.forms_review
import org.openforis.collectone.v2.core.forms.ui.resources.forms_review_and_finalize_summary
import org.openforis.collectone.v2.core.forms.ui.resources.forms_skip
import org.openforis.collectone.v2.core.forms.ui.resources.forms_step_counter
import org.openforis.collectone.v2.core.forms.ui.resources.forms_step_of_total
import org.openforis.collectone.v2.core.forms.ui.resources.forms_steps_count
import org.openforis.collectone.v2.core.forms.ui.resources.forms_submit
import org.openforis.collectone.v2.core.forms.ui.resources.forms_untitled_survey_form

/**
 * Reusable Compose Multiplatform mobile form runner displaying a single question screen at a time
 * with a primary-colored banner ([MobileFormTopBar]), progress indicator, repeat group management,
 * language `FilterChip`s, and final submission review.
 *
 * The banner holds the form title and a single close button ([onClose]); under the title it shows
 * [headerContext] (for example, the map feature the form collects data for) or, without one, the
 * step position. [belowHeader] goes right under the banner and its progress line, above the step
 * (for a notice that applies to the whole form). The bottom bar moves between steps, and its step
 * counter chip opens a bottom sheet listing every step to jump to.
 */
@Composable
fun MobileFormRunner(
  controller: FormRunnerViewModel,
  modifier: Modifier = Modifier,
  onClose: (() -> Unit)? = null,
  onSubmitted: ((FinalizationResult.Success) -> Unit)? = null,
  headerContext: (@Composable () -> Unit)? = null,
  belowHeader: (@Composable () -> Unit)? = null,
) {
  val uiState by controller.uiState.collectAsState()
  val state = uiState.formState
  val currentStep = uiState.currentStep
  val stepIndex = uiState.currentStepIndex
  val totalSteps = uiState.totalSteps.coerceAtLeast(1)
  val progress = (stepIndex + 1).toFloat() / totalSteps.toFloat()
  val formTitle = formDisplayTitle(state.formDef, untitled = Res.string.forms_untitled_survey_form)
  val colors = MaterialTheme.colorScheme
  // Everything drawn on the banner is tinted from `onPrimary` (see [MobileFormTopBar]).
  val onAppBar = colors.onPrimary
  val onAppBarSecondary = colors.onPrimary.copy(alpha = 0.80f)
  val appBarTonalContainer = colors.onPrimary.copy(alpha = 0.16f)

  Box(modifier = modifier.fillMaxSize()) {
    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = colors.surface,
      topBar = {
        Column {
          MobileFormTopBar(
            title = formTitle,
            progress = progress,
            onClose = onClose,
            subtitle =
              headerContext
                ?: {
                  Text(
                    text =
                      if (currentStep is FormWizardStep.SummaryStep) {
                        pluralStringResource(
                          Res.plurals.forms_review_and_finalize_summary,
                          uiState.totalQuestionSteps,
                          uiState.totalQuestionSteps,
                        )
                      } else {
                        stringResource(Res.string.forms_step_of_total, stepIndex + 1, totalSteps)
                      },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
          ) {
            if (state.availableLanguages.size > 1) {
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = LanguageIcon,
                  contentDescription = stringResource(Res.string.forms_language),
                  tint = onAppBarSecondary,
                  modifier = Modifier.size(18.dp),
                )
                state.availableLanguages.forEach { lang ->
                  val isActive = lang == state.activeLanguage
                  FilterChip(
                    selected = isActive,
                    onClick = { controller.setLanguage(lang) },
                    colors =
                      androidx.compose.material3.FilterChipDefaults.filterChipColors(
                        containerColor = appBarTonalContainer,
                        labelColor = onAppBar,
                        // Selected chips invert: the on-color becomes the fill, so the label has to
                        // switch back to the bar's own color to stay legible.
                        selectedContainerColor = onAppBar,
                        selectedLabelColor = colors.primary,
                      ),
                    elevation =
                      androidx.compose.material3.FilterChipDefaults.filterChipElevation(
                        elevation = 0.dp,
                        pressedElevation = 0.dp,
                        focusedElevation = 0.dp,
                        hoveredElevation = 0.dp,
                        draggedElevation = 0.dp,
                        disabledElevation = 0.dp,
                      ),
                    label = {
                      Text(
                        text = lang,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                      )
                    },
                  )
                }
              }
            }
          }
          belowHeader?.invoke()
        }
      },
      bottomBar = {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          color = colors.surfaceContainer,
          contentColor = colors.onSurface,
          tonalElevation = 3.dp,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedButton(
              onClick = { controller.previousStep() },
              enabled = uiState.canGoBack,
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                stringResource(Res.string.forms_back),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                softWrap = false,
              )
            }

            // Step position, in the middle of the bar between Back and the step's actions; opens
            // the list of all steps in a bottom sheet.
            AssistChip(
              onClick = { controller.openOverview() },
              label = {
                Text(
                  text = stringResource(Res.string.forms_step_counter, stepIndex + 1, totalSteps),
                  maxLines = 1,
                  softWrap = false,
                )
              },
              trailingIcon = {
                Icon(
                  imageVector = Icons.Default.KeyboardArrowUp,
                  contentDescription = stringResource(Res.string.forms_steps_count, totalSteps),
                  modifier = Modifier.size(18.dp),
                )
              },
            )

            Row(
              horizontalArrangement = Arrangement.End,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (currentStep is FormWizardStep.SummaryStep) {
                Button(
                  onClick = {
                    val res = controller.finalizeForm()
                    if (res is FinalizationResult.Success) {
                      onSubmitted?.invoke(res)
                    }
                  }
                ) {
                  Text(
                    stringResource(Res.string.forms_submit),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false,
                  )
                }
              } else {
                val isLastQuestionBeforeSummary = stepIndex == totalSteps - 2
                Row(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  if (uiState.isCurrentStepOptional) {
                    OutlinedButton(onClick = { controller.nextStep(enforceValidation = false) }) {
                      Text(
                        stringResource(Res.string.forms_skip),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                      )
                    }
                  }

                  Button(
                    onClick = { controller.nextStep(enforceValidation = true) },
                    enabled = !controller.isCurrentStepWaitingForLocationCapture,
                  ) {
                    Text(
                      stringResource(
                        if (isLastQuestionBeforeSummary) Res.string.forms_review
                        else Res.string.forms_next
                      ),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      softWrap = false,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                      imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
              }
            }
          }
        }
      },
    ) { innerPadding ->
      Column(
        modifier =
          Modifier.fillMaxSize()
            .padding(innerPadding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Where the step sits: the repeat entry being filled in (with its own actions), else the
        // enclosing groups.
        val repeatContext = currentStep.repeatContext
        if (repeatContext != null) {
          RepeatEntryBar(
            breadcrumbs = currentStep.breadcrumbs,
            repeatContext = repeatContext,
            controller = controller,
          )
        } else if (currentStep.breadcrumbs.isNotEmpty()) {
          BreadcrumbBar(breadcrumbs = currentStep.breadcrumbs)
        }

        when (currentStep) {
          is FormWizardStep.QuestionStep -> {
            QuestionControlCard(
              control = currentStep.control,
              controller = controller,
              showValidationErrors = uiState.showCurrentStepValidationWarning,
            )
          }
          is FormWizardStep.FieldListGroupStep -> {
            Text(
              text = currentStep.title.resolve(),
              style =
                MaterialTheme.typography.titleMedium.copy(
                  fontWeight = FontWeight.Bold,
                  color = colors.primary,
                ),
              modifier = Modifier.semantics { heading() },
            )
            currentStep.controls.forEach { control ->
              QuestionControlCard(
                control = control,
                controller = controller,
                showValidationErrors = uiState.showCurrentStepValidationWarning,
              )
            }
          }
          is FormWizardStep.RepeatHubStep -> {
            RepeatHub(
              step = currentStep,
              onOpenEntry = controller::openRepeatInstance,
              onRemoveEntry = { index ->
                controller.removeRepeatInstance(currentStep.repeatGroup.canonicalPath, index)
              },
              onAddEntry = {
                controller.addRepeatInstanceAndOpen(currentStep.repeatGroup.canonicalPath)
              },
            )
          }
          is FormWizardStep.SummaryStep -> {
            FormSummaryScreenContent(controller = controller)
          }
        }

        // Validation blocker notice when user pressed Next on an invalid non-single-question step
        // or while waiting for location capture (single QuestionStep already renders its error
        // card)
        if (
          uiState.showCurrentStepValidationWarning &&
            (uiState.isCurrentStepWaitingForLocationCapture ||
              (uiState.currentStepErrors.isNotEmpty() &&
                currentStep !is FormWizardStep.QuestionStep)) &&
            currentStep !is FormWizardStep.SummaryStep
        ) {
          Card(
            modifier = Modifier.fillMaxWidth(),
            colors =
              CardDefaults.cardColors(
                containerColor = colors.errorContainer,
                contentColor = colors.onErrorContainer,
              ),
            shape = MaterialTheme.shapes.medium,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text =
                  stringResource(
                    stepValidationBlockerMessage(
                      isWaitingForLocationCapture =
                        controller.isCurrentStepWaitingForLocationCapture,
                      isStepOptional = uiState.isCurrentStepOptional,
                    )
                  ),
                style =
                  MaterialTheme.typography.bodySmall.copy(
                    color = colors.onErrorContainer,
                    fontWeight = FontWeight.Medium,
                  ),
                modifier = Modifier.weight(1f),
              )
              if (uiState.isCurrentStepOptional) {
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                  onClick = { controller.nextStep(enforceValidation = false) },
                  colors =
                    ButtonDefaults.outlinedButtonColors(contentColor = colors.onErrorContainer),
                  border = BorderStroke(1.dp, colors.onErrorContainer.copy(alpha = 0.5f)),
                ) {
                  Text(
                    stringResource(Res.string.forms_skip),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false,
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                  )
                }
              }
            }
          }
        }
      }
    }
    if (uiState.isOverviewOpen) {
      ModalBottomSheetOverlay(onDismissRequest = { controller.closeOverview() }) {
        StepListSheetContent(controller = controller)
      }
    }
  }
}

/**
 * Message displayed in the validation blocker banner when the collector taps Next on an incomplete
 * or invalid step. Only optional steps mention skipping.
 */
internal fun stepValidationBlockerMessage(
  isWaitingForLocationCapture: Boolean,
  isStepOptional: Boolean,
): StringResource =
  when {
    isWaitingForLocationCapture -> Res.string.forms_blocker_location
    isStepOptional -> Res.string.forms_blocker_optional
    else -> Res.string.forms_blocker_required
  }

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
package org.openforis.collectone.core.forms.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.forms.ui.controls.Card
import org.openforis.collectone.core.forms.ui.controls.FilterChip
import org.openforis.collectone.core.forms.ui.mobile.BreadcrumbBar
import org.openforis.collectone.core.forms.ui.mobile.FormSummaryScreenContent
import org.openforis.collectone.core.forms.ui.mobile.LanguageIcon
import org.openforis.collectone.core.forms.ui.mobile.MobileFormBottomBar
import org.openforis.collectone.core.forms.ui.mobile.MobileFormPrimaryButton
import org.openforis.collectone.core.forms.ui.mobile.MobileFormTopBar
import org.openforis.collectone.core.forms.ui.mobile.RepeatEntryBar
import org.openforis.collectone.core.forms.ui.mobile.StepListSheetContent
import org.openforis.collectone.core.forms.ui.resources.Res
import org.openforis.collectone.core.forms.ui.resources.forms_back
import org.openforis.collectone.core.forms.ui.resources.forms_blocker_location
import org.openforis.collectone.core.forms.ui.resources.forms_blocker_required
import org.openforis.collectone.core.forms.ui.resources.forms_language
import org.openforis.collectone.core.forms.ui.resources.forms_next
import org.openforis.collectone.core.forms.ui.resources.forms_review
import org.openforis.collectone.core.forms.ui.resources.forms_review_and_finalize_summary
import org.openforis.collectone.core.forms.ui.resources.forms_step_counter
import org.openforis.collectone.core.forms.ui.resources.forms_step_of_total
import org.openforis.collectone.core.forms.ui.resources.forms_steps_count
import org.openforis.collectone.core.forms.ui.resources.forms_submit
import org.openforis.collectone.core.forms.ui.resources.forms_untitled_survey_form

/**
 * Reusable Compose Multiplatform mobile form runner displaying a single question screen at a time
 * with a primary-colored banner ([MobileFormTopBar]), progress indicator, repeat group management,
 * language `FilterChip`s, and final submission review.
 *
 * The banner holds the form title and a single close button ([onClose]); under the title it shows
 * [headerContext] (for example, the map feature the form collects data for) or, without one, the
 * step position. [belowHeader] goes right under the banner and its progress line, above the step
 * (for a notice that applies to the whole form). The bottom bar ([MobileFormBottomBar]) moves
 * between steps, and its step counter chip opens a bottom sheet listing every step to jump to.
 *
 * A step uses the full width of the screen, without a container of its own. A step inside a repeat
 * entry keeps the entry's header ([RepeatEntryBar]) pinned above it, and a map question fills the
 * area between the bars (see [isImmersiveQuestionStep]).
 */
@Composable
fun MobileFormRunner(
  controller: FormRunnerViewModel,
  modifier: Modifier = Modifier,
  onClose: (() -> Unit)? = null,
  onSubmitted: ((FinalizationResult.Success) -> Unit)? = null,
  headerOverline: String? = null,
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
  val onAppBarSecondary = colors.onPrimary.copy(alpha = SurfaceAlphas.ON_CONTAINER_SECONDARY)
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
            overline = headerOverline,
            onClose = onClose,
            subtitle =
              headerContext
                ?: {
                  MobileFormDefaultSubtitle(
                    currentStep = currentStep,
                    stepIndex = stepIndex,
                    totalSteps = totalSteps,
                    totalQuestionSteps = uiState.totalQuestionSteps,
                  )
                },
          ) {
            if (state.availableLanguages.size > 1) {
              MobileLanguageChipBar(
                languages = state.availableLanguages,
                activeLanguage = state.activeLanguage,
                onSelectLanguage = controller::setLanguage,
              )
            }
          }
          belowHeader?.invoke()
        }
      },
      bottomBar = {
        MobileFormRunnerBottomBar(
          uiState = uiState,
          stepIndex = stepIndex,
          totalSteps = totalSteps,
          controller = controller,
          onSubmitted = onSubmitted,
        )
      },
    ) { innerPadding ->
      MobileFormRunnerBody(
        uiState = uiState,
        controller = controller,
        modifier = Modifier.fillMaxSize().padding(innerPadding),
      )
    }
    if (uiState.isOverviewOpen) {
      ModalBottomSheetOverlay(onDismissRequest = { controller.closeOverview() }) {
        StepListSheetContent(controller = controller)
      }
    }
  }
}

@Composable
private fun MobileFormDefaultSubtitle(
  currentStep: FormWizardStep,
  stepIndex: Int,
  totalSteps: Int,
  totalQuestionSteps: Int,
) {
  Text(
    text =
      if (currentStep is FormWizardStep.SummaryStep) {
        pluralStringResource(
          Res.plurals.forms_review_and_finalize_summary,
          totalQuestionSteps,
          totalQuestionSteps,
        )
      } else {
        stringResource(Res.string.forms_step_of_total, stepIndex + 1, totalSteps)
      },
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
  )
}

@Composable
private fun MobileLanguageChipBar(
  languages: List<String>,
  activeLanguage: String,
  onSelectLanguage: (String) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val onAppBar = colors.onPrimary
  val onAppBarSecondary = colors.onPrimary.copy(alpha = SurfaceAlphas.ON_CONTAINER_SECONDARY)
  val appBarTonalContainer = colors.onPrimary.copy(alpha = 0.16f)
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
    languages.forEach { lang ->
      FilterChip(
        selected = lang == activeLanguage,
        onClick = { onSelectLanguage(lang) },
        colors =
          androidx.compose.material3.FilterChipDefaults.filterChipColors(
            containerColor = appBarTonalContainer,
            labelColor = onAppBar,
            // Selected chips invert: the on-color becomes the fill, so the label has to switch
            // back to the bar's own color to stay legible.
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

@Composable
private fun MobileFormRunnerBottomBar(
  uiState: FormRunnerUiState,
  stepIndex: Int,
  totalSteps: Int,
  controller: FormRunnerViewModel,
  onSubmitted: ((FinalizationResult.Success) -> Unit)?,
) {
  MobileFormBottomBar(
    backLabel = stringResource(Res.string.forms_back),
    canGoBack = uiState.canGoBack,
    onBack = { controller.previousStep() },
    stepCounter = stringResource(Res.string.forms_step_counter, stepIndex + 1, totalSteps),
    stepCounterDescription = stringResource(Res.string.forms_steps_count, totalSteps),
    onOpenSteps = { controller.openOverview() },
  ) {
    if (uiState.currentStep is FormWizardStep.SummaryStep) {
      MobileFormPrimaryButton(
        label = stringResource(Res.string.forms_submit),
        onClick = {
          val res = controller.finalizeForm()
          if (res is FinalizationResult.Success) {
            onSubmitted?.invoke(res)
          }
        },
      )
    } else {
      // Next is the only way forward: it moves past an optional question left empty, and stays on
      // a question whose answer is missing (when required) or invalid.
      val isLastQuestionBeforeSummary = stepIndex == totalSteps - 2
      MobileFormPrimaryButton(
        label =
          stringResource(
            if (isLastQuestionBeforeSummary) Res.string.forms_review else Res.string.forms_next
          ),
        onClick = { controller.nextStep(enforceValidation = true) },
        enabled = !controller.isCurrentStepWaitingForLocationCapture,
        showArrow = true,
      )
    }
  }
}

@Composable
private fun MobileFormRunnerBody(
  uiState: FormRunnerUiState,
  controller: FormRunnerViewModel,
  modifier: Modifier = Modifier,
) {
  val currentStep = uiState.currentStep
  Column(modifier = modifier) {
    // Inside a repeat entry, the entry's header (with its own actions) spans the screen and stays
    // put above the step while the step scrolls.
    val repeatContext = currentStep.repeatContext
    if (repeatContext != null) {
      RepeatEntryBar(
        breadcrumbs = currentStep.breadcrumbs,
        repeatContext = repeatContext,
        controller = controller,
      )
    }
    BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
      // A map question takes the whole area between the bars instead of scrolling in it, unless the
      // area is too short to leave the map a useful height.
      val isImmersive =
        isImmersiveQuestionStep(currentStep, uiState.variant) && maxHeight >= MinImmersiveStepHeight
      if (isImmersive && currentStep is FormWizardStep.QuestionStep) {
        CompositionLocalProvider(
          LocalImmersiveQuestionLayout provides ImmersiveQuestionLayout(StepMargin)
        ) {
          Column(
            modifier = Modifier.fillMaxSize().padding(StepMargin),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            if (repeatContext == null && currentStep.breadcrumbs.isNotEmpty()) {
              BreadcrumbBar(breadcrumbs = currentStep.breadcrumbs)
            }
            QuestionControlCard(
              control = currentStep.control,
              controller = controller,
              showValidationErrors = uiState.showCurrentStepValidationWarning,
              modifier = Modifier.weight(1f),
            )
            StepBlockerNotice(uiState = uiState)
          }
        }
      } else {
        Column(
          modifier =
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(StepMargin),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          // The groups enclosing a step outside any repeat entry.
          if (repeatContext == null && currentStep.breadcrumbs.isNotEmpty()) {
            BreadcrumbBar(breadcrumbs = currentStep.breadcrumbs)
          }
          StepContent(step = currentStep, controller = controller, uiState = uiState)
          StepBlockerNotice(uiState = uiState)
        }
      }
    }
  }
}

/** The current [step]'s questions, repeat entries, or review, in a scrolling page. */
@Composable
private fun StepContent(
  step: FormWizardStep,
  controller: FormRunnerViewModel,
  uiState: FormRunnerUiState,
) {
  val colors = MaterialTheme.colorScheme
  when (step) {
    is FormWizardStep.QuestionStep -> {
      QuestionControlCard(
        control = step.control,
        controller = controller,
        showValidationErrors = uiState.showCurrentStepValidationWarning,
      )
    }
    is FormWizardStep.FieldListGroupStep -> {
      Text(
        text = step.title.resolve(),
        style =
          MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.Bold,
            color = colors.primary,
          ),
        modifier = Modifier.semantics { heading() },
      )
      step.controls.forEach { control ->
        QuestionControlCard(
          control = control,
          controller = controller,
          showValidationErrors = uiState.showCurrentStepValidationWarning,
        )
      }
    }
    is FormWizardStep.RepeatHubStep -> {
      RepeatHub(
        step = step,
        onOpenEntry = controller::openRepeatInstance,
        onRemoveEntry = { index ->
          controller.removeRepeatInstance(step.repeatGroup.canonicalPath, index)
        },
        onAddEntry = { controller.addRepeatInstanceAndOpen(step.repeatGroup.canonicalPath) },
      )
    }
    is FormWizardStep.SummaryStep -> {
      FormSummaryScreenContent(controller = controller)
    }
  }
}

/**
 * Why Next didn't move on, shown once the collector pressed it on a step that holds more than one
 * question or that waits for a location (a single question shows its own error).
 */
@Composable
private fun StepBlockerNotice(uiState: FormRunnerUiState) {
  val colors = MaterialTheme.colorScheme
  val step = uiState.currentStep
  val isShown =
    uiState.showCurrentStepValidationWarning &&
      (uiState.isCurrentStepWaitingForLocationCapture ||
        (uiState.currentStepErrors.isNotEmpty() && step !is FormWizardStep.QuestionStep)) &&
      step !is FormWizardStep.SummaryStep
  if (!isShown) return
  Card(
    modifier = Modifier.fillMaxWidth(),
    colors =
      CardDefaults.cardColors(
        containerColor = colors.errorContainer,
        contentColor = colors.onErrorContainer,
      ),
    shape = MaterialTheme.shapes.medium,
  ) {
    Text(
      text =
        stringResource(
          stepValidationBlockerMessage(
            isWaitingForLocationCapture = uiState.isCurrentStepWaitingForLocationCapture
          )
        ),
      style =
        MaterialTheme.typography.bodySmall.copy(
          color = colors.onErrorContainer,
          fontWeight = FontWeight.Medium,
        ),
      modifier = Modifier.fillMaxWidth().padding(12.dp),
    )
  }
}

/** The margin around a step's content. */
private val StepMargin = 16.dp

/**
 * The least height between the runner's bars at which a map question fills it. Below it, the
 * question scrolls and its map keeps a fixed height.
 */
private val MinImmersiveStepHeight = 480.dp

/**
 * Message displayed in the validation blocker banner when the collector taps Next on an incomplete
 * or invalid step.
 */
internal fun stepValidationBlockerMessage(isWaitingForLocationCapture: Boolean): StringResource =
  if (isWaitingForLocationCapture) Res.string.forms_blocker_location
  else Res.string.forms_blocker_required

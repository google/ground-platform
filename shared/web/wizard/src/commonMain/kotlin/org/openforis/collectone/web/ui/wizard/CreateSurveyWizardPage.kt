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

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.TextButton
import org.openforis.collectone.web.domain.model.editor.CreateSurveyWizardStep
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.wizard_cancel_survey_creation
import org.openforis.collectone.web.resources.wizard_create_survey
import org.openforis.collectone.web.resources.wizard_discard
import org.openforis.collectone.web.resources.wizard_discard_body
import org.openforis.collectone.web.resources.wizard_discard_title
import org.openforis.collectone.web.resources.wizard_keep_editing
import org.openforis.collectone.web.resources.wizard_starter_template_cancel
import org.openforis.collectone.web.resources.wizard_starter_template_keep_forms
import org.openforis.collectone.web.resources.wizard_starter_template_replace_body
import org.openforis.collectone.web.resources.wizard_starter_template_replace_forms
import org.openforis.collectone.web.resources.wizard_starter_template_replace_title
import org.openforis.collectone.web.resources.wizard_working_copy_continue
import org.openforis.collectone.web.resources.wizard_working_copy_discard
import org.openforis.collectone.web.resources.wizard_working_copy_prompt_body
import org.openforis.collectone.web.resources.wizard_working_copy_prompt_title
import org.openforis.collectone.web.ui.common.TextFilePicker
import org.openforis.collectone.web.ui.common.WebHeaderContext
import org.openforis.collectone.web.ui.common.WebHeaderSupportingText
import org.openforis.collectone.web.ui.common.openPlatformTextFilePicker
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorUiState
import org.openforis.collectone.web.ui.surveyeditor.care.CareCardPosition
import org.openforis.collectone.web.ui.wizard.steps.FormQuestionsStepContent
import org.openforis.collectone.web.ui.wizard.steps.ModeAndPurposeStepContent
import org.openforis.collectone.web.ui.wizard.steps.OverviewStepContent
import org.openforis.collectone.web.ui.wizard.steps.SharingStepContent
import org.openforis.collectone.web.ui.wizard.steps.SurveyAreaStepContent
import org.openforis.collectone.web.ui.wizard.steps.WizardCareStickyChip
import org.openforis.collectone.web.ui.wizard.steps.mapfeatures.MapFeaturesStepContent

private val WizardContentMaxWidth = 860.dp

private val WizardWideContentMaxWidth = 1160.dp

/**
 * Bounds of the height of the Map features step's map preview and of its settings, which scroll on
 * their own; between them it follows the window's height.
 */
private val WizardMapPreviewMinHeight = 420.dp

private val WizardMapPreviewMaxHeight = 900.dp

/**
 * Full-page 6-step Survey Creation Wizard (`#create-survey`) combining Ground 1.0's field survey
 * wizard and Collect Earth Online's visual classification & sample design wizard, aligned with
 * Collect One's `SurveyEditorPage` and the MAP Impact Measurement framework.
 */
@Composable
fun CreateSurveyWizardPage(
  uiState: CreateSurveyWizardUiState,
  actions: CreateSurveyWizardActions,
  editorUiState: SurveyEditorUiState,
  editorActions: SurveyEditorActions,
  isDarkTheme: Boolean = false,
  pickTextFile: TextFilePicker = ::openPlatformTextFilePicker,
  /** Whether the purpose library is still loading (Step 2 shows a spinner instead of cards). */
  isLibraryLoading: Boolean = false,
  modifier: Modifier = Modifier,
  header:
    @Composable
    (navigationIcon: @Composable () -> Unit, context: @Composable () -> Unit) -> Unit,
) {
  var isConfirmingDiscard by remember { mutableStateOf(false) }
  // Whether Step 4's "How are map features created?" choice shows all options (`true`) or a summary
  // of the chosen one (`false`): collapsed once the organizer picks one, expanded by "Change", and
  // until then collapsed only if the Purpose Packs or collection mode already decided it. Kept here
  // so it survives moving between steps.
  var mapFeatureSourceExpanded by
    remember(uiState.progress.workingSurveyId) { mutableStateOf<Boolean?>(null) }

  Column(modifier = modifier.fillMaxSize()) {
    header(
      {
        IconButton(onClick = { isConfirmingDiscard = true }) {
          Icon(
            Icons.Outlined.Close,
            contentDescription = stringResource(Res.string.wizard_cancel_survey_creation),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      },
      {
        WebHeaderContext(
          title = uiState.overview.title.ifBlank { stringResource(Res.string.wizard_create_survey) }
        ) {
          uiState.overview.selectedOrganization?.let { org -> WebHeaderSupportingText(org.name) }
        }
      },
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      WizardStepBody(
        uiState = uiState,
        actions = actions,
        editorUiState = editorUiState,
        editorActions = editorActions,
        isDarkTheme = isDarkTheme,
        pickTextFile = pickTextFile,
        isLibraryLoading = isLibraryLoading,
        mapFeatureSourceExpanded = mapFeatureSourceExpanded,
        onMapFeatureSourceExpandedChange = { mapFeatureSourceExpanded = it },
      )
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    WizardBottomBar(
      uiState = uiState,
      actions = actions,
      onCancelClick = { isConfirmingDiscard = true },
    )
  }

  WizardDialogs(
    uiState = uiState,
    actions = actions,
    editorUiState = editorUiState,
    isConfirmingDiscard = isConfirmingDiscard,
    onDismissDiscard = { isConfirmingDiscard = false },
  )
}

@Composable
private fun WizardStepBody(
  uiState: CreateSurveyWizardUiState,
  actions: CreateSurveyWizardActions,
  editorUiState: SurveyEditorUiState,
  editorActions: SurveyEditorActions,
  isDarkTheme: Boolean,
  pickTextFile: TextFilePicker,
  isLibraryLoading: Boolean,
  mapFeatureSourceExpanded: Boolean?,
  onMapFeatureSourceExpandedChange: (Boolean) -> Unit,
) {
  when (uiState.progress.currentStep) {
    CreateSurveyWizardStep.OVERVIEW -> {
      val scrollState = rememberScrollState()
      WizardStepContainer(scrollState = scrollState) {
        OverviewStepContent(
          uiState = uiState,
          actions = actions,
          editorUiState = editorUiState,
          editorActions = editorActions,
          pickTextFile = pickTextFile,
          scrollState = scrollState,
        )
      }
    }
    CreateSurveyWizardStep.MODE_AND_PURPOSE -> {
      val scrollState = rememberScrollState()
      WizardStepContainer(scrollState = scrollState) {
        ModeAndPurposeStepContent(
          uiState = uiState,
          actions = actions,
          editorUiState = editorUiState,
          scrollState = scrollState,
          isLibraryLoading = isLibraryLoading,
        )
      }
    }
    CreateSurveyWizardStep.SURVEY_AREA -> {
      val scrollState = rememberScrollState()
      WizardStepContainer(scrollState = scrollState) {
        SurveyAreaStepContent(
          uiState = uiState,
          editorUiState = editorUiState,
          editorActions = editorActions,
          scrollState = scrollState,
        )
      }
    }
    CreateSurveyWizardStep.MAP_FEATURES ->
      BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // The map and its settings fill the step's visible height (less the container's
        // padding), so once scrolled into view both fit on screen together.
        val mapPreviewHeight =
          (maxHeight - 64.dp).coerceIn(WizardMapPreviewMinHeight, WizardMapPreviewMaxHeight)
        WizardStepContainer(maxWidth = WizardWideContentMaxWidth) {
          MapFeaturesStepContent(
            uiState = uiState,
            actions = actions,
            editorUiState = editorUiState,
            editorActions = editorActions,
            pickTextFile = pickTextFile,
            sourceCollapsed =
              mapFeatureSourceExpanded?.not() ?: uiState.mapFeatures.mapFeatureSourcePreselected,
            onSourceCollapsedChange = { onMapFeatureSourceExpandedChange(!it) },
            sourcePreselected =
              mapFeatureSourceExpanded == null && uiState.mapFeatures.mapFeatureSourcePreselected,
            mapPreviewHeight = mapPreviewHeight,
          )
        }
      }
    CreateSurveyWizardStep.FORM_QUESTIONS ->
      FormQuestionsStepContent(
        uiState = uiState.formQuestions,
        editorUiState = editorUiState,
        editorActions = editorActions,
        isDarkTheme = isDarkTheme,
      )
    CreateSurveyWizardStep.SHARING ->
      SharingStepWithStickyCare(
        uiState = uiState,
        actions = actions,
        editorUiState = editorUiState,
        editorActions = editorActions,
      )
  }
}

@Composable
private fun SharingStepWithStickyCare(
  uiState: CreateSurveyWizardUiState,
  actions: CreateSurveyWizardActions,
  editorUiState: SurveyEditorUiState,
  editorActions: SurveyEditorActions,
) {
  val scrollState = rememberScrollState()
  val careCardPosition = remember { CareCardPosition() }
  Box(
    modifier =
      Modifier.fillMaxSize().onGloballyPositioned {
        careCardPosition.viewportTop = it.positionInRoot().y
      }
  ) {
    WizardStepContainer(scrollState = scrollState) {
      SharingStepContent(
        uiState = uiState,
        actions = actions,
        editorUiState = editorUiState,
        editorActions = editorActions,
        careCardPosition = careCardPosition,
      )
    }
    // Keeps CARE conformity in view while the organizer edits the Sharing settings below.
    WizardCareStickyChip(
      uiState = uiState,
      actions = actions,
      editorUiState = editorUiState,
      position = careCardPosition,
      scrollState = scrollState,
      modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
    )
  }
}

@Composable
private fun WizardDialogs(
  uiState: CreateSurveyWizardUiState,
  actions: CreateSurveyWizardActions,
  editorUiState: SurveyEditorUiState,
  isConfirmingDiscard: Boolean,
  onDismissDiscard: () -> Unit,
) {
  if (isConfirmingDiscard) {
    AlertDialog(
      onDismissRequest = onDismissDiscard,
      title = { Text(stringResource(Res.string.wizard_discard_title)) },
      text = { Text(stringResource(Res.string.wizard_discard_body)) },
      confirmButton = {
        TextButton(
          onClick = {
            onDismissDiscard()
            actions.cancelWizard()
          }
        ) {
          Text(stringResource(Res.string.wizard_discard))
        }
      },
      dismissButton = {
        TextButton(onClick = onDismissDiscard) {
          Text(stringResource(Res.string.wizard_keep_editing))
        }
      },
    )
  }

  if (uiState.progress.isPromptingUnsavedDraft) {
    AlertDialog(
      onDismissRequest = actions::continueUnsavedDraft,
      title = { Text(stringResource(Res.string.wizard_working_copy_prompt_title)) },
      text = { Text(stringResource(Res.string.wizard_working_copy_prompt_body)) },
      confirmButton = {
        TextButton(onClick = actions::continueUnsavedDraft) {
          Text(stringResource(Res.string.wizard_working_copy_continue))
        }
      },
      dismissButton = {
        TextButton(onClick = actions::discardUnsavedDraft) {
          Text(stringResource(Res.string.wizard_working_copy_discard))
        }
      },
    )
  }

  uiState.purpose.pendingStarterTemplateId?.let { pending ->
    val pendingTitle =
      uiState.purpose.selectedPurposePack
        ?.starterTemplate(pending)
        ?.title
        ?.get(editorUiState.details.defaultLanguage.ifBlank { "en" })
        .orEmpty()
    AlertDialog(
      onDismissRequest = { actions.resolveStarterTemplateChange(null) },
      title = { Text(stringResource(Res.string.wizard_starter_template_replace_title)) },
      text = {
        Text(stringResource(Res.string.wizard_starter_template_replace_body, pendingTitle))
      },
      confirmButton = {
        TextButton(onClick = { actions.resolveStarterTemplateChange(true) }) {
          Text(stringResource(Res.string.wizard_starter_template_replace_forms))
        }
      },
      dismissButton = {
        Row {
          TextButton(onClick = { actions.resolveStarterTemplateChange(null) }) {
            Text(stringResource(Res.string.wizard_starter_template_cancel))
          }
          TextButton(onClick = { actions.resolveStarterTemplateChange(false) }) {
            Text(stringResource(Res.string.wizard_starter_template_keep_forms))
          }
        }
      },
    )
  }
}

@Composable
private fun WizardStepContainer(
  maxWidth: Dp = WizardContentMaxWidth,
  scrollState: ScrollState = rememberScrollState(),
  content: @Composable () -> Unit,
) {
  Box(
    modifier = Modifier.fillMaxSize().verticalScroll(scrollState).padding(32.dp),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier.widthIn(max = maxWidth).fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
      content()
    }
  }
}

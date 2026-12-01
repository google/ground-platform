/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.v2.web.destinations

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.openforis.collectone.v2.web.navigation.CreateSurveyRoute
import org.openforis.collectone.v2.web.navigation.ImpactRoute
import org.openforis.collectone.v2.web.navigation.SurveyDashboardRoute
import org.openforis.collectone.v2.web.navigation.SurveyEditorRoute
import org.openforis.collectone.v2.web.navigation.WebPageNavigation
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.web_create_survey
import org.openforis.collectone.v2.web.resources.web_impact
import org.openforis.collectone.v2.web.resources.web_organization_count
import org.openforis.collectone.v2.web.resources.web_survey_count
import org.openforis.collectone.v2.web.resources.web_surveys
import org.openforis.collectone.v2.web.resources.web_surveys_header_summary
import org.openforis.collectone.v2.web.ui.WebAppState
import org.openforis.collectone.v2.web.ui.common.WebHeaderButton
import org.openforis.collectone.v2.web.ui.common.WebHeaderContext
import org.openforis.collectone.v2.web.ui.common.WebHeaderSupportingText
import org.openforis.collectone.v2.web.ui.header.WebAppHeader
import org.openforis.collectone.v2.web.ui.sessionCreateSurveyWizardViewModel
import org.openforis.collectone.v2.web.ui.sessionViewModel
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyDatasetsViewModel
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyDetailsViewModel
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyEditorPage
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyEditorViewModel
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyEditorViewModels
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyFormsViewModel
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveySharingViewModel
import org.openforis.collectone.v2.web.ui.surveys.SurveyOutcomePromptViewModel
import org.openforis.collectone.v2.web.ui.surveys.WebSurveysPage
import org.openforis.collectone.v2.web.ui.wizard.CreateSurveyWizardPage

// Destinations of the web console's NavHost (see WebConsoleNavHost.kt): each gets its page's
// ViewModels from Koin (the ones several pages share with [sessionViewModel]) and the session's
// state from [WebAppState], renders the stateless page, and asks [WebPageNavigation] for page
// changes, so the rest of the console never sees ViewModels, [WebAppState], or the navigation
// library.

/** Destination of the [WebSurveysPage]: reads its state from [web] and sends its intents back. */
@Composable
internal fun WebSurveysDestination(
  web: WebAppState,
  navigation: WebPageNavigation,
  onSignOut: () -> Unit,
) {
  // Only this page shows the outcome prompt, so it lives in the page's back-stack entry.
  val outcomePromptViewModel = koinViewModel<SurveyOutcomePromptViewModel>()
  val uiState by web.viewModels.dashboardSurveys.uiState.collectAsState()
  val outcomePrompt by outcomePromptViewModel.uiState.collectAsState()
  val hasCompletedInitialSync by web.dataHolder.hasCompletedInitialSync.collectAsState()
  WebSurveysPage(
    uiState = uiState,
    onOpenSurvey = { surveyId -> navigation.open(SurveyDashboardRoute(surveyId)) },
    onCreateSurvey = { request -> navigation.open(SurveyEditorRoute(web.createSurvey(request))) },
    onOpenCreateSurveyWizard = { navigation.open(CreateSurveyRoute()) },
    outcomePrompt = outcomePrompt,
    outcomeActions = outcomePromptViewModel,
    isLoading = !hasCompletedInitialSync && uiState.surveys.isEmpty(),
    header = { onCreateSurveyClick ->
      WebConsoleHeader(
        web = web,
        navigation = navigation,
        onSignOut = onSignOut,
        showSaveStatus = false,
        context = {
          WebHeaderContext(title = stringResource(Res.string.web_surveys)) {
            val surveyCount = uiState.surveys.size
            val organizationCount = uiState.signedInUserOrganizations.size
            WebHeaderSupportingText(
              stringResource(
                Res.string.web_surveys_header_summary,
                pluralStringResource(Res.plurals.web_survey_count, surveyCount, surveyCount),
                pluralStringResource(
                  Res.plurals.web_organization_count,
                  organizationCount,
                  organizationCount,
                ),
              )
            )
          }
        },
        actions = {
          WebHeaderButton(
            text = stringResource(Res.string.web_impact),
            icon = Icons.Outlined.Insights,
            onClick = { navigation.open(ImpactRoute()) },
          )
          WebHeaderButton(
            text = stringResource(Res.string.web_create_survey),
            icon = Icons.Outlined.Add,
            onClick = onCreateSurveyClick,
            tonal = true,
          )
        },
      )
    },
  )
}

/**
 * Destination of the [CreateSurveyWizardPage]: reads its state from [web] and sends its intents
 * back.
 */
@Composable
internal fun CreateSurveyWizardDestination(
  web: WebAppState,
  navigation: WebPageNavigation,
  onSignOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val wizard = sessionCreateSurveyWizardViewModel()
  val surveyEditorViewModels = sessionSurveyEditorViewModels()
  val surveyEditor = surveyEditorViewModels.editor
  val wizardState by wizard.uiState.collectAsState()
  val editorState by surveyEditor.uiState.collectAsState()
  val mapImagery by web.viewModels.surveyMapImagery.uiState.collectAsState()
  val settingsUiState by web.viewModels.settings.uiState.collectAsState()
  val hasCompletedInitialSync by web.dataHolder.hasCompletedInitialSync.collectAsState()

  CreateSurveyWizardPage(
    uiState = wizardState,
    isLibraryLoading = !hasCompletedInitialSync && wizardState.sortedPurposePacks.isEmpty(),
    actions = wizard,
    editorUiState = editorState,
    editorActions = surveyEditorViewModels,
    mapImagery = mapImagery,
    onToggleImagerySource = web.viewModels.surveyMapImagery::toggleImagerySource,
    isDarkTheme = settingsUiState.isDarkTheme,
    modifier = modifier,
    header = { navigationIcon, context ->
      WebConsoleHeader(
        web = web,
        navigation = navigation,
        onSignOut = onSignOut,
        navigationIcon = navigationIcon,
        context = context,
        actions = null,
      )
    },
  )
}

@Composable
private fun sessionSurveyEditorViewModels(): SurveyEditorViewModels =
  SurveyEditorViewModels(
    editor = sessionViewModel<SurveyEditorViewModel>(),
    details = sessionViewModel<SurveyDetailsViewModel>(),
    sharing = sessionViewModel<SurveySharingViewModel>(),
    datasets = sessionViewModel<SurveyDatasetsViewModel>(),
    forms = sessionViewModel<SurveyFormsViewModel>(),
  )

/**
 * Destination of the [SurveyEditorPage] of the active survey: reads its state from the session's
 * split Survey editor ViewModels and renders the page with the shared [WebAppHeader].
 */
@Composable
internal fun SurveyEditorDestination(
  web: WebAppState,
  navigation: WebPageNavigation,
  onSignOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val surveyEditorViewModels = sessionSurveyEditorViewModels()
  val uiState by surveyEditorViewModels.editor.uiState.collectAsState()
  val settingsUiState by web.viewModels.settings.uiState.collectAsState()
  val hasCompletedInitialSync by web.dataHolder.hasCompletedInitialSync.collectAsState()
  LaunchedEffect(uiState.surveyId) {
    if (uiState.surveyId.isNotBlank()) {
      surveyEditorViewModels.editor.onEditorOpened()
    }
  }
  SurveyEditorPage(
    viewModels = surveyEditorViewModels,
    isDarkTheme = settingsUiState.isDarkTheme,
    isLoading = !hasCompletedInitialSync && uiState.forms.isEmpty(),
    modifier = modifier,
    header = { _, context, headerActions ->
      WebConsoleHeader(
        web = web,
        navigation = navigation,
        onSignOut = onSignOut,
        context = context,
        actions = { headerActions() },
      )
    },
  )
}

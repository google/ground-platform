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
package org.openforis.collectone.web.ui.datacollection

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CollapseContent
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.hasGeometry
import org.openforis.collectone.app.ui.common.PlatformMediaCaptureHandler
import org.openforis.collectone.app.ui.datacollection.DataCollectionActions
import org.openforis.collectone.app.ui.datacollection.DataCollectionUiState
import org.openforis.collectone.app.ui.datacollection.form.PublicDataInFormBanner
import org.openforis.collectone.app.ui.datacollection.isWizardStepEntityRef
import org.openforis.collectone.app.ui.text.mapLayerDisplayName
import org.openforis.collectone.app.ui.text.targetTypeText
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.forms.ui.CompactFormRunner
import org.openforis.collectone.core.forms.ui.CompactGeometryInput
import org.openforis.collectone.core.forms.ui.LocalMediaCaptureHandler
import org.openforis.collectone.core.forms.ui.compact.CompactFocusRequest
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.web_collapse_form
import org.openforis.collectone.web.resources.web_collect_data
import org.openforis.collectone.web.resources.web_new_record_at_location
import org.openforis.collectone.web.resources.web_select_target_to_begin
import org.openforis.collectone.web.ui.common.WebFormPanelChrome

/**
 * Web dashboard's data collection panel: the floating right-hand card that hosts the active form (
 * [DataCollectionUiState.activeFormRunnerViewModel]) in the compact stacked layout
 * ([CompactFormRunner]) instead of mobile's one-question-per-screen runner.
 *
 * Web adaptation of the mobile entry points:
 * - Forms opened from the bottom-right **Collect data** `+` FAB ([WebCollectDataMenuButton], the
 *   counterpart of mobile's bottom FAB) with no target feature first show a picker
 *   ([WebEntityRefPicker]): clicking a matching feature on the map, in the left-hand list, or in
 *   the picker's list fills the form's `entityref` and reveals the questions. That step is then
 *   left out of the stack. A matching feature already selected when the form opens fills it right
 *   away, so the picker is skipped.
 * - Forms opened from a map feature's card (**Collect data** buttons) go straight to the questions.
 * - Geometry questions (`geopoint`, `geotrace`, `geoshape`) are drawn on the main map through
 *   [DataCollectionUiState.webMapDrawing] instead of captured from a device GPS: **Draw on map**
 *   routes map clicks to the question until the point is placed or the collector clicks **Done**.
 *   All of the form's geometry answers stay on the map in the in-flow style
 *   ([DataCollectionUiState.webFormGeometries]); clicking one scrolls to and highlights its card
 *   ([DataCollectionUiState.webFormFocusRequest]).
 *
 * Submitting runs the same [DataCollectionActions.completeActiveFormSubmission] as mobile, which
 * adds the submission to the feature's history and closes the panel.
 *
 * [userGpsCoordinatesLabel] is the collector's current GPS position, shown in the subtitle of a
 * standalone form (one that needs no target feature).
 */
/**
 * Display title of the active web data collection form, shared by the card and its collapsed pill.
 */
@Composable
internal fun webDataCollectionFormTitle(uiState: DataCollectionUiState): String {
  val runnerUiState = uiState.openForm.activeFormRunnerViewModel?.uiState?.collectAsState()?.value
  return runnerUiState?.formState?.formDef?.title?.takeIf { it.isNotBlank() }
    ?: uiState.activeDataCollectionForm?.title
    ?: stringResource(Res.string.web_collect_data)
}

@Composable
internal fun WebDataCollectionCard(
  uiState: DataCollectionUiState,
  actions: DataCollectionActions,
  userGpsCoordinatesLabel: String,
  modifier: Modifier = Modifier,
  onCollapse: (() -> Unit)? = null,
  onRequestClose: () -> Unit = { actions.closeActiveFormRunner() },
) {
  val controller = uiState.openForm.activeFormRunnerViewModel ?: return
  val form = uiState.activeDataCollectionForm
  val entity = uiState.activeDataCollectionEntity
  val needsEntity = form != null && form.requiresEntity && entity == null
  val title = webDataCollectionFormTitle(uiState)

  // The selected map feature answers the `entityref` step, the way the mobile Map or List selector
  // does: one already selected when the form opens links the form to it right away, and picking
  // one anywhere in the dashboard while the form waits for its target does the same.
  val selectionTarget = uiState.entityRefTargetFromSelection
  LaunchedEffect(controller, selectionTarget?.id) {
    selectionTarget?.let { actions.selectEntityRefForActiveForm(it.id) }
  }

  WebFormPanelChrome(
    title = title,
    subtitle =
      when {
        entity != null -> {
          val datasetLabel =
            if (entity.hasGeometry) mapLayerDisplayName(entity.datasetName) else entity.datasetName
          "${entity.label} • $datasetLabel"
        }
        form != null && !form.requiresEntity ->
          if (userGpsCoordinatesLabel.isNotBlank()) {
            stringResource(Res.string.web_new_record_at_location, userGpsCoordinatesLabel)
          } else {
            null
          }
        form != null ->
          stringResource(
            Res.string.web_select_target_to_begin,
            form.targetTypeText.resolve().lowercase(),
          )
        else -> null
      },
    onClose = onRequestClose,
    headerAccessory =
      onCollapse?.let { collapse ->
        {
          IconButton(onClick = collapse, modifier = Modifier.size(32.dp)) {
            Icon(
              imageVector = Icons.Outlined.CollapseContent,
              contentDescription = stringResource(Res.string.web_collapse_form),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      },
    modifier = modifier,
  ) {
    if (uiState.survey.isActiveSurveyPublicData) {
      PublicDataInFormBanner()
    }
    Column(
      modifier =
        Modifier.weight(1f, fill = false)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(16.dp)
    ) {
      if (needsEntity) {
        WebEntityRefPicker(uiState = uiState, actions = actions, form = form)
      } else {
        val mediaCaptureHandler = remember { PlatformMediaCaptureHandler() }
        CompositionLocalProvider(LocalMediaCaptureHandler provides mediaCaptureHandler) {
          CompactFormRunner(
            controller = controller,
            onCancel = onRequestClose,
            onSubmitted = { result: FinalizationResult.Success ->
              actions.completeActiveFormSubmission(result.recordInstance, result.entityStates)
            },
            // The target feature is picked on the map or in the lists, not in a card.
            questionFilter = { step -> !isWizardStepEntityRef(step) },
            // No field GPS in a browser: every geometry question is drawn on the main map.
            geometryInput = CompactGeometryInput.MapDrawing(host = uiState.webMap.webMapDrawing),
            // Clicking one of the form's geometries on the map jumps to its question. The request
            // keeps its token, so the runner handles each click once without it being consumed.
            focusRequest =
              uiState.webMap.webFormFocusRequest?.let { CompactFocusRequest(it.path, it.token) },
          )
        }
      }
    }
  }
}

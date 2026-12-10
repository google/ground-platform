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
package org.openforis.collectone.app.ui.datacollection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.StraightLineVector
import org.openforis.collectone.app.domain.repository.DeviceLocationSnapshot
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_data_collection_form_fallback_title
import org.openforis.collectone.app.resources.app_discard_collected_data_confirm
import org.openforis.collectone.app.resources.app_discard_collected_data_keep
import org.openforis.collectone.app.resources.app_discard_collected_data_message
import org.openforis.collectone.app.resources.app_discard_collected_data_title
import org.openforis.collectone.app.ui.common.PlatformMediaCaptureHandler
import org.openforis.collectone.app.ui.common.PlatformMediaCaptureOverlays
import org.openforis.collectone.app.ui.datacollection.form.EntityRefStepMapOrListSelector
import org.openforis.collectone.app.ui.datacollection.form.PublicDataInFormBanner
import org.openforis.collectone.app.ui.datacollection.form.SubmissionSuccessScreen
import org.openforis.collectone.app.ui.map.SurveyMapActions
import org.openforis.collectone.app.ui.map.SurveyMapImageryUiState
import org.openforis.collectone.app.ui.map.SurveyMapUiState
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.ui.FormRunnerViewModel
import org.openforis.collectone.ui.MobileFormRunner
import org.openforis.collectone.ui.controls.TextButton
import org.openforis.collectone.ui.geo.GeoPointMapViewportState
import org.openforis.collectone.ui.mobile.MobileFormTopBar

/**
 * Embedded Data Collection Form overlay rendered inside the mobile/tablet device frame when
 * `DataCollectionUiState.isDataCollectionFormOpen` is `true`.
 *
 * Uses [MobileFormRunner] and [FormRunnerViewModel]. The runner's banner is the only top strip: it
 * shows the form title, the target map feature's name and GeoID, and one close button.
 *
 * Once the submission is recorded ([DataCollectionUiState.isSubmissionConfirmationShown]), shows
 * [SubmissionSuccessScreen] instead, whose button leaves the form for the saved map feature.
 *
 * When the form was launched from the bottom-centered FAB without a pre-selected entity and the
 * current wizard step requires an `entityref` ([DataCollectionUiState.isCurrentFormStepEntityRef]),
 * presents an interactive **Map or List** entity selector right inside the data collection step so
 * the collector can choose the target geospatial entity.
 */
@Composable
fun DataCollectionFormScreen(
  uiState: DataCollectionUiState,
  formRunner: FormRunnerViewModel,
  actions: DataCollectionActions,
  mapUiState: SurveyMapUiState,
  mapImagery: SurveyMapImageryUiState,
  mapActions: SurveyMapActions,
  onToggleBasemap: () -> Unit,
  pendingIds: Set<String>,
  distanceAndBearingToEntity: (entityId: String) -> StraightLineVector?,
) {
  DataCollectionFormScreen(
    uiState = uiState,
    formRunner = formRunner,
    actions = actions,
    distanceAndBearingToEntity = distanceAndBearingToEntity,
    geoPointMap = { viewportState, modifier ->
      GeoPointFormMap(
        mapUiState = mapUiState,
        imagery = mapImagery,
        uiState = uiState,
        pendingIds = pendingIds,
        viewportState = viewportState,
        onToggleBasemap = onToggleBasemap,
        modifier = modifier,
      )
    },
    entityRefMap = { form, modifier ->
      EntityRefFormMap(
        mapUiState = mapUiState,
        imagery = mapImagery,
        mapActions = mapActions,
        onToggleBasemap = onToggleBasemap,
        uiState = uiState,
        actions = actions,
        form = form,
        pendingIds = pendingIds,
        modifier = modifier,
      )
    },
  )
}

/**
 * [DataCollectionFormScreen] over the data collection [uiState] and [actions]. The map pieces come
 * from the host: [distanceAndBearingToEntity] (device GPS), the `geopoint` question's
 * [geoPointMap], and the `entityref` step's [entityRefMap].
 */
@Composable
fun DataCollectionFormScreen(
  uiState: DataCollectionUiState,
  formRunner: FormRunnerViewModel,
  actions: DataCollectionActions,
  distanceAndBearingToEntity: (entityId: String) -> StraightLineVector?,
  geoPointMap: @Composable (viewportState: GeoPointMapViewportState, modifier: Modifier) -> Unit,
  entityRefMap: @Composable (form: FormPreviewItem, modifier: Modifier) -> Unit,
) {
  val controller = formRunner
  val runnerUiState by controller.uiState.collectAsState()
  if (uiState.openForm.isSubmissionConfirmationShown) {
    SubmissionSuccessScreen(onContinue = { actions.dismissSubmissionConfirmation() })
    return
  }
  val form = uiState.activeDataCollectionForm
  val resolvedTitle =
    runnerUiState.formState.formDef.title.takeIf { it.isNotBlank() }
      ?: form?.title
      ?: stringResource(Res.string.app_data_collection_form_fallback_title)
  val surveyTitle = uiState.survey.activeSurveyTitle.takeIf { it.isNotBlank() }

  val requestClose = {
    if (controller.hasUnsavedChanges() && !uiState.openForm.isSubmissionConfirmationShown) {
      actions.setConfirmingDiscard(true)
    } else {
      actions.closeActiveFormRunner()
    }
  }

  Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    if (uiState.isCurrentFormStepEntityRef && form != null) {
      // The picker step replaces the form runner, so it shows the runner's banner itself.
      MobileFormTopBar(
        title = resolvedTitle,
        progress = (controller.currentStepIndex + 1f) / controller.totalSteps.coerceAtLeast(1),
        overline = surveyTitle,
        onClose = requestClose,
      )
      if (uiState.survey.isActiveSurveyPublicData) {
        PublicDataInFormBanner()
      }
      EntityRefStepMapOrListSelector(
        uiState = uiState,
        actions = actions,
        form = form,
        controller = controller,
        distanceAndBearingToEntity = distanceAndBearingToEntity,
        entityRefMap = entityRefMap,
        modifier = Modifier.weight(1f).fillMaxWidth(),
      )
    } else {
      DataCollectionFormRunnerContent(
        uiState = uiState,
        actions = actions,
        controller = controller,
        geoPointMap = geoPointMap,
        surveyTitle = surveyTitle,
        onClose = requestClose,
        modifier = Modifier.weight(1f).fillMaxWidth(),
      )
    }
  }

  if (uiState.openForm.isConfirmingDiscard) {
    DiscardCollectedDataDialog(
      onConfirm = { actions.closeActiveFormRunner() },
      onDismiss = { actions.setConfirmingDiscard(false) },
    )
  }
}

@Composable
private fun DataCollectionFormRunnerContent(
  uiState: DataCollectionUiState,
  actions: DataCollectionActions,
  controller: FormRunnerViewModel,
  geoPointMap: @Composable (GeoPointMapViewportState, Modifier) -> Unit,
  surveyTitle: String?,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val mediaCaptureHandler = remember { PlatformMediaCaptureHandler() }
  val geoLocationSource = org.openforis.collectone.ui.LocalGeoLocationSource.current
  androidx.compose.runtime.CompositionLocalProvider(
    org.openforis.collectone.ui.geo.LocalGeoPointMapViewport provides
      { viewportState ->
        geoPointMap(viewportState, Modifier.fillMaxSize())
      },
    org.openforis.collectone.ui.LocalMediaCaptureHandler provides mediaCaptureHandler,
  ) {
    Box(modifier = modifier) {
      MobileFormRunner(
        controller = controller,
        onClose = onClose,
        onSubmitted = { result: FinalizationResult.Success ->
          // Capture the live device location at the moment Submit is pressed (not at start).
          val fix = geoLocationSource.currentFix.value
          val submissionLocation =
            fix?.let {
              DeviceLocationSnapshot(
                latitude = it.latitude,
                longitude = it.longitude,
                gnssAccuracyMeters = it.accuracyMeters,
                altitudeMeters = it.altitudeMeters,
                isKnown = true,
              )
            }
          actions.completeActiveFormSubmission(
            recordInstance = result.recordInstance,
            entityStates = result.entityStates,
            showConfirmation = true,
            submissionLocation = submissionLocation,
          )
        },
        headerOverline = surveyTitle,
        headerContext = {},
        belowHeader =
          if (uiState.survey.isActiveSurveyPublicData) {
            { PublicDataInFormBanner() }
          } else {
            null
          },
      )
    }
    // The audio recorder and permission rationale of native capture (Android, iOS).
    PlatformMediaCaptureOverlays()
  }
}

@Composable
private fun DiscardCollectedDataDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(Res.string.app_discard_collected_data_title)) },
    text = { Text(stringResource(Res.string.app_discard_collected_data_message)) },
    confirmButton = {
      TextButton(onClick = onConfirm) {
        Text(
          text = stringResource(Res.string.app_discard_collected_data_confirm),
          color = MaterialTheme.colorScheme.error,
        )
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(Res.string.app_discard_collected_data_keep))
      }
    },
  )
}

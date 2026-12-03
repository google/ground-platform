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
package org.openforis.collectone.web.ui.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openforis.collectone.app.domain.model.BasemapType
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.hasGeometry
import org.openforis.collectone.app.ui.common.EARTH_ENGINE_MAP_BADGE_TAG
import org.openforis.collectone.app.ui.common.PoweredByEarthEngineBadge
import org.openforis.collectone.app.ui.datacollection.SurveyMainMap
import org.openforis.collectone.app.ui.map.BasemapPreviewCard
import org.openforis.collectone.app.ui.map.EntityGeometry
import org.openforis.collectone.app.ui.map.GoogleMapsScaleBarWidget
import org.openforis.collectone.app.ui.map.MapClusterBalloonsOverlay
import org.openforis.collectone.app.ui.map.framingInsets
import org.openforis.collectone.app.ui.map.rememberSurveyMapCamera
import org.openforis.collectone.web.ui.common.WebFormPanelWidth
import org.openforis.collectone.web.ui.datacollection.WebCollectDataMenuButton
import org.openforis.collectone.web.ui.datacollection.WebDataCollectionCard
import org.openforis.collectone.web.ui.datacollection.webDataCollectionFormTitle
import org.openforis.collectone.web.ui.timeseries.PinnedSceneBanner

private val DashboardDetailsCardWidth = 320.dp

internal val DashboardOverlayMargin = 14.dp

private val DashboardBasemapPreviewSize = 64.dp

/**
 * Map area: live basemap, floating details or form card (upper right), cluster callout (upper
 * left), basemap toggle and scale bar (lower left), the bottom data table panel, and the dedicated
 * bottom time series sheet (shown once triggered from the right-hand place card).
 *
 * Opening the bottom data table docks the right-hand panel into a compact top-right pill, and
 * expanding the right-hand panel docks the bottom data table, so only one is open at a time. The
 * dedicated time series sheet stays in the part of the map left of the floating card (along with
 * the docked data table bar, pinned scene banner, and other overlays) and follows the card's edge
 * as it opens and closes.
 */
@Composable
internal fun DashboardMapArea(
  uiState: WebDashboardUiState,
  actions: WebDashboardActions,
  entityDetailsCard: DashboardRecordCard<GeospatialEntityItem>,
  submissionDetailsCard: DashboardRecordCard<SubmissionPreviewItem>,
  modifier: Modifier = Modifier,
) {
  val dashboard = uiState.dashboard
  val dataCollectionUiState = uiState.dataCollection
  val mapUiState = uiState.map
  val selectedEntity = dataCollectionUiState.selectedEntity
  val selectedSubmission = dataCollectionUiState.selectedSubmission
  val isFormOpen = dataCollectionUiState.isDataCollectionFormOpen
  val isTableExpanded = dashboard.layout.isDashboardTableExpanded
  val isTimeSeriesOpen = dashboard.layout.isTimeSeriesOpen
  val isTimeSeriesExpanded = dashboard.layout.isTimeSeriesExpanded
  val hasTables = dashboard.survey.entities.isNotEmpty()
  var lastFramedSelectionEpoch by remember { mutableStateOf(-1L) }
  val mapCamera = rememberSurveyMapCamera(uiState = mapUiState, actions = actions.map)
  val timeSeriesState = uiState.timeSeries
  // The time series sheet follows the selected map feature, loading only while it's expanded.
  // Closing the sheet clears any pinned scene from the map, while collapsing it during data
  // collection keeps the pinned scene visible as the collector fills out the form.
  LaunchedEffect(
    dataCollectionUiState.survey.activeSurveyId,
    selectedEntity,
    isTimeSeriesOpen,
    isTimeSeriesExpanded,
  ) {
    if (!isTimeSeriesOpen && timeSeriesState.pinnedScene != null) {
      actions.timeSeries.clearPinnedScene()
    }
    actions.timeSeries.follow(
      dataCollectionUiState.survey.activeSurveyId,
      selectedEntity,
      isTimeSeriesOpen && isTimeSeriesExpanded,
    )
  }

  // Details for the floating card: the selected map feature, submission, or layer.
  val allEntities = dashboard.survey.entities
  val selectedLayerDatasetId = dashboard.layout.selectedLayerDatasetId
  val layerSummary =
    remember(allEntities, selectedLayerDatasetId) {
      selectedLayerDatasetId?.let { buildDashboardLayerSummary(allEntities, it) }
    }
  val summaryLayer = layerSummary?.let { summary ->
    val layerId = allEntities.firstOrNull { it.datasetId == summary.datasetId }?.layerId
    dashboard.survey.mapLayers.firstOrNull { it.id == layerId }
  }
  val hasDetails = selectedEntity != null || selectedSubmission != null || layerSummary != null
  val hasRightPanel = isFormOpen || hasDetails
  val isDetailsExpanded = dashboard.layout.isDetailsPanelExpanded
  val isRightPanelExpanded = isDetailsExpanded && hasRightPanel
  // Width of the floating card: the open form's, else the details', or none when docked/empty.
  val rightCardWidth =
    when {
      !isRightPanelExpanded -> 0.dp
      isFormOpen -> WebFormPanelWidth
      else -> DashboardDetailsCardWidth
    }
  // The rest of the map area ends at the card's left edge. The inset springs like the card's expand
  // and shrink animations, so the bottom sheet and map overlays move with the card's edge.
  val rightCardInset by
    animateDpAsState(
      targetValue = if (rightCardWidth > 0.dp) rightCardWidth + DashboardOverlayMargin else 0.dp,
      animationSpec =
        spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = Dp.VisibilityThreshold),
      label = "rightCardInset",
    )

  BoxWithConstraints(modifier = modifier) {
    val expandedTableHeight = (maxHeight * 0.42f).coerceAtLeast(160.dp)
    val bottomPanelHeight =
      when {
        isTimeSeriesOpen && isTimeSeriesExpanded -> expandedTableHeight + DashboardTableTabsHeight
        isTimeSeriesOpen -> DashboardTableTabsHeight
        !hasTables -> 0.dp
        isTableExpanded -> expandedTableHeight + DashboardTableTabsHeight
        else -> DashboardTableTabsHeight
      }

    // Fit a newly selected entity into the part of the map not covered by the floating card or the
    // bottom sheet. Expanding or collapsing a panel re-centers without zooming. Records without
    // geometry open the card without moving the map.
    LaunchedEffect(
      selectedEntity?.id,
      mapUiState.selection.entitySelectionEpoch,
      isTableExpanded,
      isTimeSeriesOpen,
      isTimeSeriesExpanded,
      isDetailsExpanded,
      isFormOpen,
    ) {
      val entity = selectedEntity ?: return@LaunchedEffect
      if (!entity.hasGeometry) return@LaunchedEffect
      val isNewSelection = mapUiState.selection.entitySelectionEpoch != lastFramedSelectionEpoch
      lastFramedSelectionEpoch = mapUiState.selection.entitySelectionEpoch
      val visibleViewportHeight = (maxHeight - bottomPanelHeight).coerceAtLeast(0.dp)
      val targetScreenY =
        if (maxHeight > 0.dp) {
          ((visibleViewportHeight / 2) / maxHeight).coerceIn(0.10f, 0.50f)
        } else {
          0.50f
        }
      actions.map.recenterMapOnEntity(entity, targetScreenY)

      val rightPanel =
        when {
          !isRightPanelExpanded -> DashboardOverlayMargin
          isFormOpen -> WebFormPanelWidth + DashboardOverlayMargin * 2
          else -> DashboardDetailsCardWidth + DashboardOverlayMargin * 2
        }
      val bounds = EntityGeometry.bounds(entity) ?: return@LaunchedEffect
      mapCamera.run {
        val insets = framingInsets(it.viewportSize, bottom = bottomPanelHeight, right = rightPanel)
        if (isNewSelection) {
          it.fitBounds(bounds, insets, maxZoom = mapUiState.maxFramingZoom(entity))
        } else {
          it.centerOn(bounds.center, insets)
        }
      }
    }

    // Zoom to fit from a geometry question card: centre the geometry in the part of the map not
    // covered by the form panel or the bottom sheet, the way a selected feature is framed.
    val framingRequest = dataCollectionUiState.webMap.webMapFramingRequest
    LaunchedEffect(framingRequest) {
      val request = framingRequest ?: return@LaunchedEffect
      val rightPanel =
        if (isFormOpen && isDetailsExpanded) WebFormPanelWidth + DashboardOverlayMargin * 2
        else DashboardOverlayMargin
      mapCamera.run {
        val insets = framingInsets(it.viewportSize, bottom = bottomPanelHeight, right = rightPanel)
        it.fitBounds(request.bounds, insets, maxZoom = request.maxZoom)
      }
    }

    SurveyMainMap(
      uiState = mapUiState,
      imagery = uiState.mapImagery,
      actions = actions.map,
      dataCollection = dataCollectionUiState,
      formMap = actions.dataCollection,
      pendingIds = uiState.uploads.pendingUploadEntityIds,
      camera = mapCamera,
      modifier = Modifier.fillMaxSize(),
      collapseSheetOnBackgroundTap = false,
      showNavigationOverlay = false,
      followsMousePointer = true,
    )

    // The part of the map left of the floating card.
    Box(modifier = Modifier.fillMaxSize().padding(end = rightCardInset)) {
      // The historical scene of the observation selected in the time series sheet, centered over
      // the map left of the card and kept clear of the basemap preview card on either side.
      timeSeriesState.pinnedScene?.let { pinnedScene ->
        PinnedSceneBanner(
          pinnedScene = pinnedScene,
          actions = actions.timeSeries,
          modifier =
            Modifier.align(Alignment.TopCenter)
              .padding(
                horizontal = DashboardOverlayMargin * 2 + DashboardBasemapPreviewSize,
                vertical = DashboardOverlayMargin,
              ),
        )
      }

      // Basemap preview card in the top-left corner, with the cluster callout (if any) below it.
      Column(
        modifier = Modifier.align(Alignment.TopStart).padding(DashboardOverlayMargin),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        BasemapPreviewCard(
          selectedBasemapType = uiState.mapImagery.selectedBasemapType,
          onClick = { actions.map.updateLayersSheetOpen(true) },
          size = DashboardBasemapPreviewSize,
        )
        if (mapUiState.isMapClusteringActive && mapUiState.selectedCluster != null) {
          Box(modifier = Modifier.width(360.dp)) {
            MapClusterBalloonsOverlay(uiState = mapUiState, actions = actions.map)
          }
        }
      }

      // Compact pill standing in for the docked right-hand panel in the top-right corner.
      AnimatedVisibility(
        visible = !isDetailsExpanded && hasRightPanel,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.TopEnd),
      ) {
        if (isFormOpen) {
          CollapsedFormPill(
            title = webDataCollectionFormTitle(dataCollectionUiState),
            onExpand = { actions.dashboard.expandDetailsPanel() },
            onClose = actions.requestCloseForm,
            modifier = Modifier.padding(DashboardOverlayMargin),
          )
        } else if (selectedEntity == null && selectedSubmission == null && layerSummary != null) {
          CollapsedLayerDetailsPill(
            title = layerSummary.title,
            layer = summaryLayer,
            onExpand = { actions.dashboard.expandDetailsPanel() },
            onClose = { actions.dashboard.selectLayer(null) },
            modifier = Modifier.padding(DashboardOverlayMargin),
          )
        } else {
          CollapsedDetailsPill(
            entity = selectedEntity,
            submission = selectedSubmission,
            onExpand = { actions.dashboard.expandDetailsPanel() },
            onClose = {
              if (selectedSubmission != null && selectedEntity == null) {
                actions.dataCollection.selectSubmissionDetail(null)
              } else {
                actions.map.selectEntity(null)
              }
            },
            modifier = Modifier.padding(DashboardOverlayMargin),
          )
        }
      }

      // The scale bar, the Collect data `+` FAB (outside data collection mode), and Earth Engine
      // attribution (when an EE layer is shown) sit on top of the bottom sheet (data tables or
      // dedicated time series sheet) so they stay visible when open.
      Column(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
        DashboardMapBottomOverlays(
          uiState = uiState,
          actions = actions,
          hasTables = hasTables,
          isFormOpen = isFormOpen,
          isTimeSeriesOpen = isTimeSeriesOpen,
          isTimeSeriesExpanded = isTimeSeriesExpanded,
        )
        DashboardBottomSheetSlot(
          hasTables = hasTables,
          isFormOpen = isFormOpen,
          isTimeSeriesOpen = isTimeSeriesOpen,
          isTimeSeriesExpanded = isTimeSeriesExpanded,
          dashboard = dashboard,
          activeSurveyId = dataCollectionUiState.survey.activeSurveyId,
          exports = uiState.exports,
          actions = actions,
          selectedEntityId = selectedEntity?.id,
          expandedTableHeight = expandedTableHeight,
          isLoading = uiState.isLoading,
          timeSeries = timeSeriesState,
        )
      }
    }

    // Floating card in the upper-right corner. The docked data table bar and the dedicated time
    // series sheet stop short of it, so it can run the map's full height.
    val cardMaxHeight = (maxHeight - DashboardOverlayMargin * 2).coerceAtLeast(160.dp)
    val cardModifier =
      Modifier.padding(DashboardOverlayMargin)
        .width(DashboardDetailsCardWidth)
        .heightIn(max = cardMaxHeight)
        .testTag(DASHBOARD_RIGHT_CARD_TAG)
    // An open form takes over the right-hand panel from the details card until it is submitted or
    // closed; opening the bottom data table docks it into a compact pill without losing answers.
    AnimatedVisibility(
      visible = isFormOpen && isDetailsExpanded,
      enter = expandHorizontally(expandFrom = Alignment.End) + fadeIn(),
      exit = shrinkHorizontally(shrinkTowards = Alignment.End) + fadeOut(),
      modifier = Modifier.align(Alignment.TopEnd),
    ) {
      WebDataCollectionCard(
        uiState = dataCollectionUiState,
        actions = actions.dataCollection,
        userGpsCoordinatesLabel = mapUiState.camera.userGpsCoordinatesLabel,
        onCollapse = { actions.dashboard.collapseDetailsPanel() },
        onRequestClose = actions.requestCloseForm,
        modifier =
          Modifier.padding(DashboardOverlayMargin)
            .width(WebFormPanelWidth)
            .heightIn(max = cardMaxHeight)
            .testTag(DASHBOARD_RIGHT_CARD_TAG),
      )
    }
    AnimatedVisibility(
      visible = !isFormOpen && isDetailsExpanded && hasDetails,
      enter = expandHorizontally(expandFrom = Alignment.End) + fadeIn(),
      exit = shrinkHorizontally(shrinkTowards = Alignment.End) + fadeOut(),
      modifier = Modifier.align(Alignment.TopEnd),
    ) {
      when {
        selectedEntity != null ->
          entityDetailsCard(
            selectedEntity,
            { actions.dashboard.collapseDetailsPanel() },
            cardModifier,
          )
        selectedSubmission != null ->
          submissionDetailsCard(
            selectedSubmission,
            { actions.dashboard.collapseDetailsPanel() },
            cardModifier,
          )
        layerSummary != null ->
          WebLayerDetailsCard(
            summary = layerSummary,
            layer = summaryLayer,
            onClose = { actions.dashboard.selectLayer(null) },
            onShowInTable = actions.dashboard::showSelectedLayerInTable,
            onCollapse = { actions.dashboard.collapseDetailsPanel() },
            modifier = cardModifier,
          )
      }
    }
  }
}

/**
 * Bottom map overlays resting above the docked/expanded bottom sheet: the scale bar on the left,
 * and on the right the Collect data `+` FAB (hidden in data collection mode) stacked above the
 * Earth Engine attribution badge when an Earth Engine layer is shown.
 */
@Composable
private fun DashboardMapBottomOverlays(
  uiState: WebDashboardUiState,
  actions: WebDashboardActions,
  hasTables: Boolean,
  isFormOpen: Boolean,
  isTimeSeriesOpen: Boolean,
  isTimeSeriesExpanded: Boolean,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .padding(
          start = 12.dp,
          end = DashboardOverlayMargin,
          top = 8.dp,
          bottom = if (hasTables || isTimeSeriesOpen) 12.dp else 28.dp,
        ),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Bottom,
  ) {
    GoogleMapsScaleBarWidget(
      scaleSpec = uiState.map.camera.mapScaleBarSpec,
      isSatellite = uiState.mapImagery.selectedBasemapType == BasemapType.SATELLITE,
    )
    Column(
      horizontalAlignment = Alignment.End,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (uiState.canCollectData && !isFormOpen) {
        WebCollectDataMenuButton(
          uiState = uiState.dataCollection,
          actions = actions.dataCollection,
          isDarkTheme = uiState.isDarkTheme,
          onManageForms = actions.onManageForms,
          onDownloadSurveyKml = actions.onDownloadSurveyKml,
        )
      }
      if (
        uiState.mapImagery.isEarthEngineLayerShown && !(isTimeSeriesOpen && isTimeSeriesExpanded)
      ) {
        PoweredByEarthEngineBadge(
          isMapOverlay = true,
          modifier = Modifier.testTag(EARTH_ENGINE_MAP_BADGE_TAG),
        )
      }
    }
  }
}

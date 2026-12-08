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
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.hasGeometry
import org.openforis.collectone.app.ui.common.EARTH_ENGINE_MAP_BADGE_TAG
import org.openforis.collectone.app.ui.common.PoweredByEarthEngineBadge
import org.openforis.collectone.app.ui.datacollection.SurveyMainMap
import org.openforis.collectone.app.ui.map.BasemapPreviewCard
import org.openforis.collectone.app.ui.map.EntityGeometry
import org.openforis.collectone.app.ui.map.GoogleMapsScaleBarWidget
import org.openforis.collectone.app.ui.map.MapClusterBalloonsOverlay
import org.openforis.collectone.app.ui.map.SurveyMapCameraController
import org.openforis.collectone.app.ui.map.framingInsets
import org.openforis.collectone.app.ui.map.rememberSurveyMapCamera
import org.openforis.collectone.web.ui.common.WebFormPanelWidth
import org.openforis.collectone.web.ui.datacollection.WebCollectDataMenuButton
import org.openforis.collectone.web.ui.datacollection.WebMapDrawingHost
import org.openforis.collectone.web.ui.datacollection.snappedToFirstDraftVertex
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
  drawingHost: WebMapDrawingHost,
  entityDetailsCard: DashboardRecordCard<GeospatialEntityItem>,
  submissionDetailsCard: DashboardRecordCard<SubmissionPreviewItem>,
  dataCollectionCard: @Composable (onCollapse: () -> Unit, modifier: Modifier) -> Unit,
  modifier: Modifier = Modifier,
) {
  val dashboard = uiState.dashboard
  val dataCollectionUiState = uiState.dataCollection
  val mapUiState = uiState.map
  val selectedEntity = dataCollectionUiState.selectedEntity
  val selectedSubmission = dataCollectionUiState.selectedSubmission
  val isFormOpen = dataCollectionUiState.isDataCollectionFormOpen
  val isTimeSeriesOpen = dashboard.layout.isTimeSeriesOpen
  val isTimeSeriesExpanded = dashboard.layout.isTimeSeriesExpanded
  val hasTables = dashboard.survey.entities.isNotEmpty()
  var lastFramedSelectionEpoch by remember { mutableStateOf(-1L) }
  val mapCamera = rememberSurveyMapCamera(uiState = mapUiState, actions = actions.map)
  TimeSeriesFollowEffect(
    surveyId = dataCollectionUiState.survey.activeSurveyId,
    selectedEntity = selectedEntity,
    isTimeSeriesOpen = isTimeSeriesOpen,
    isTimeSeriesExpanded = isTimeSeriesExpanded,
    hasPinnedScene = uiState.timeSeries.pinnedScene != null,
    timeSeriesActions = actions.timeSeries,
  )

  val (layerSummary, summaryLayer) = rememberSelectedLayerDetails(dashboard)
  val hasDetails = selectedEntity != null || selectedSubmission != null || layerSummary != null
  val hasRightPanel = isFormOpen || hasDetails
  val isDetailsExpanded = dashboard.layout.isDetailsPanelExpanded
  val isRightPanelExpanded = isDetailsExpanded && hasRightPanel
  val rightCardInset by rememberRightCardInset(isRightPanelExpanded, isFormOpen)

  DashboardMapStage(
    uiState = uiState,
    actions = actions,
    drawingHost = drawingHost,
    cards =
      DashboardStageCards(
        entityDetailsCard = entityDetailsCard,
        submissionDetailsCard = submissionDetailsCard,
        dataCollectionCard = dataCollectionCard,
      ),
    mapCamera = mapCamera,
    panels =
      DashboardStagePanels(
        layerSummary = layerSummary,
        summaryLayer = summaryLayer,
        hasDetails = hasDetails,
        hasTables = hasTables,
        hasRightPanel = hasRightPanel,
        isRightPanelExpanded = isRightPanelExpanded,
        rightCardInset = rightCardInset,
      ),
    lastFramedSelectionEpoch = lastFramedSelectionEpoch,
    onFramedSelectionEpochChange = { lastFramedSelectionEpoch = it },
    modifier = modifier,
  )
}

private data class DashboardStageCards(
  val entityDetailsCard: DashboardRecordCard<GeospatialEntityItem>,
  val submissionDetailsCard: DashboardRecordCard<SubmissionPreviewItem>,
  val dataCollectionCard: @Composable (onCollapse: () -> Unit, modifier: Modifier) -> Unit,
)

private data class DashboardStagePanels(
  val layerSummary: DashboardLayerSummary?,
  val summaryLayer: MapLayerItem?,
  val hasDetails: Boolean,
  val hasTables: Boolean,
  val hasRightPanel: Boolean,
  val isRightPanelExpanded: Boolean,
  val rightCardInset: Dp,
)

@Composable
private fun DashboardMapStage(
  uiState: WebDashboardUiState,
  actions: WebDashboardActions,
  drawingHost: WebMapDrawingHost,
  cards: DashboardStageCards,
  mapCamera: SurveyMapCameraController,
  panels: DashboardStagePanels,
  lastFramedSelectionEpoch: Long,
  onFramedSelectionEpochChange: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  val layout = uiState.dashboard.layout
  BoxWithConstraints(modifier = modifier) {
    val expandedTableHeight = (maxHeight * 0.42f).coerceAtLeast(160.dp)
    val bottomPanelHeight =
      dashboardBottomPanelHeight(
        hasTables = panels.hasTables,
        isTableExpanded = layout.isDashboardTableExpanded,
        isTimeSeriesOpen = layout.isTimeSeriesOpen,
        isTimeSeriesExpanded = layout.isTimeSeriesExpanded,
        expandedTableHeight = expandedTableHeight,
      )

    DashboardMapFramingEffects(
      uiState = uiState,
      actions = actions,
      mapCamera = mapCamera,
      maxHeight = maxHeight,
      bottomPanelHeight = bottomPanelHeight,
      isRightPanelExpanded = panels.isRightPanelExpanded,
      lastFramedSelectionEpoch = lastFramedSelectionEpoch,
      onFramedSelectionEpochChange = onFramedSelectionEpochChange,
    )

    SurveyMainMap(
      uiState = uiState.map,
      imagery = uiState.mapImagery,
      actions = actions.map,
      pendingIds = uiState.uploads.pendingUploadEntityIds,
      camera = mapCamera,
      modifier = Modifier.fillMaxSize(),
      collapseSheetOnBackgroundTap = false,
      showNavigationOverlay = false,
      followsMousePointer = true,
      draftGeometry = drawingHost.draftGeometry,
      formGeometries =
        drawingHost.settledFormGeometries(uiState.dataCollection.openForm.formGeometryOverlays),
      onDrawingTap =
        if (drawingHost.isDrawing) {
          { at, draftVertexIndex ->
            actions.formMap.addDrawingVertex(
              snappedToFirstDraftVertex(drawingHost.draftGeometry, at, draftVertexIndex)
            )
          }
        } else {
          null
        },
      onFormGeometryTap =
        if (uiState.dataCollection.isDataCollectionFormOpen) {
          { path -> actions.formMap.focusFormQuestion(path) }
        } else {
          null
        },
    )

    DashboardMapLeftOverlays(
      uiState = uiState,
      actions = actions,
      layerSummary = panels.layerSummary,
      summaryLayer = panels.summaryLayer,
      hasTables = panels.hasTables,
      hasRightPanel = panels.hasRightPanel,
      rightCardInset = panels.rightCardInset,
      expandedTableHeight = expandedTableHeight,
    )

    DashboardRightFloatingCards(
      uiState = uiState,
      actions = actions,
      entityDetailsCard = cards.entityDetailsCard,
      submissionDetailsCard = cards.submissionDetailsCard,
      dataCollectionCard = cards.dataCollectionCard,
      layerSummary = panels.layerSummary,
      summaryLayer = panels.summaryLayer,
      hasDetails = panels.hasDetails,
      cardMaxHeight = (maxHeight - DashboardOverlayMargin * 2).coerceAtLeast(160.dp),
      modifier = Modifier.align(Alignment.TopEnd),
    )
  }
}

private fun dashboardBottomPanelHeight(
  hasTables: Boolean,
  isTableExpanded: Boolean,
  isTimeSeriesOpen: Boolean,
  isTimeSeriesExpanded: Boolean,
  expandedTableHeight: Dp,
): Dp =
  when {
    isTimeSeriesOpen && isTimeSeriesExpanded -> expandedTableHeight + DashboardTableTabsHeight
    isTimeSeriesOpen -> DashboardTableTabsHeight
    !hasTables -> 0.dp
    isTableExpanded -> expandedTableHeight + DashboardTableTabsHeight
    else -> DashboardTableTabsHeight
  }

@Composable
private fun TimeSeriesFollowEffect(
  surveyId: String?,
  selectedEntity: GeospatialEntityItem?,
  isTimeSeriesOpen: Boolean,
  isTimeSeriesExpanded: Boolean,
  hasPinnedScene: Boolean,
  timeSeriesActions: org.openforis.collectone.web.ui.timeseries.TimeSeriesActions,
) {
  // The time series sheet follows the selected map feature, loading only while it's expanded.
  // Closing the sheet clears any pinned scene from the map, while collapsing it during data
  // collection keeps the pinned scene visible as the collector fills out the form.
  LaunchedEffect(surveyId, selectedEntity, isTimeSeriesOpen, isTimeSeriesExpanded) {
    if (!isTimeSeriesOpen && hasPinnedScene) {
      timeSeriesActions.clearPinnedScene()
    }
    timeSeriesActions.follow(surveyId, selectedEntity, isTimeSeriesOpen && isTimeSeriesExpanded)
  }
}

@Composable
private fun rememberSelectedLayerDetails(
  dashboard: org.openforis.collectone.app.ui.dashboard.DashboardUiState
): Pair<DashboardLayerSummary?, MapLayerItem?> {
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
  return layerSummary to summaryLayer
}

@Composable
private fun rememberRightCardInset(
  isRightPanelExpanded: Boolean,
  isFormOpen: Boolean,
): androidx.compose.runtime.State<Dp> {
  val rightCardWidth =
    when {
      !isRightPanelExpanded -> 0.dp
      isFormOpen -> WebFormPanelWidth
      else -> DashboardDetailsCardWidth
    }
  return animateDpAsState(
    targetValue = if (rightCardWidth > 0.dp) rightCardWidth + DashboardOverlayMargin else 0.dp,
    animationSpec =
      spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = Dp.VisibilityThreshold),
    label = "rightCardInset",
  )
}

@Composable
private fun DashboardMapFramingEffects(
  uiState: WebDashboardUiState,
  actions: WebDashboardActions,
  mapCamera: SurveyMapCameraController,
  maxHeight: Dp,
  bottomPanelHeight: Dp,
  isRightPanelExpanded: Boolean,
  lastFramedSelectionEpoch: Long,
  onFramedSelectionEpochChange: (Long) -> Unit,
) {
  val mapUiState = uiState.map
  val dataCollectionUiState = uiState.dataCollection
  val layout = uiState.dashboard.layout
  val selectedEntity = dataCollectionUiState.selectedEntity
  val isTableExpanded = layout.isDashboardTableExpanded
  val isTimeSeriesOpen = layout.isTimeSeriesOpen
  val isTimeSeriesExpanded = layout.isTimeSeriesExpanded
  val isDetailsExpanded = layout.isDetailsPanelExpanded
  val isFormOpen = dataCollectionUiState.isDataCollectionFormOpen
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
    onFramedSelectionEpochChange(mapUiState.selection.entitySelectionEpoch)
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
  val framingRequest = uiState.formMap.framingRequest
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
}

@Composable
private fun DashboardMapLeftOverlays(
  uiState: WebDashboardUiState,
  actions: WebDashboardActions,
  layerSummary: DashboardLayerSummary?,
  summaryLayer: MapLayerItem?,
  hasTables: Boolean,
  hasRightPanel: Boolean,
  rightCardInset: Dp,
  expandedTableHeight: Dp,
) {
  val mapUiState = uiState.map
  val dataCollectionUiState = uiState.dataCollection
  val timeSeriesState = uiState.timeSeries
  val layout = uiState.dashboard.layout
  val isDetailsExpanded = layout.isDetailsPanelExpanded
  val isFormOpen = dataCollectionUiState.isDataCollectionFormOpen
  val isTimeSeriesOpen = layout.isTimeSeriesOpen
  val isTimeSeriesExpanded = layout.isTimeSeriesExpanded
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

    DashboardDockedRightPanelPill(
      visible = !isDetailsExpanded && hasRightPanel,
      isFormOpen = isFormOpen,
      dataCollectionUiState = dataCollectionUiState,
      layerSummary = layerSummary,
      summaryLayer = summaryLayer,
      actions = actions,
      modifier = Modifier.align(Alignment.TopEnd),
    )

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
        dashboard = uiState.dashboard,
        activeSurveyId = dataCollectionUiState.survey.activeSurveyId,
        exports = uiState.exports,
        actions = actions,
        selectedEntityId = dataCollectionUiState.selectedEntity?.id,
        expandedTableHeight = expandedTableHeight,
        isLoading = uiState.isLoading,
        timeSeries = timeSeriesState,
      )
    }
  }
}

@Composable
private fun DashboardDockedRightPanelPill(
  visible: Boolean,
  isFormOpen: Boolean,
  dataCollectionUiState: org.openforis.collectone.app.ui.datacollection.DataCollectionUiState,
  layerSummary: DashboardLayerSummary?,
  summaryLayer: MapLayerItem?,
  actions: WebDashboardActions,
  modifier: Modifier = Modifier,
) {
  val selectedEntity = dataCollectionUiState.selectedEntity
  val selectedSubmission = dataCollectionUiState.selectedSubmission
  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(),
    exit = fadeOut(),
    modifier = modifier,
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
}

@Composable
private fun DashboardRightFloatingCards(
  uiState: WebDashboardUiState,
  actions: WebDashboardActions,
  entityDetailsCard: DashboardRecordCard<GeospatialEntityItem>,
  submissionDetailsCard: DashboardRecordCard<SubmissionPreviewItem>,
  dataCollectionCard: @Composable (onCollapse: () -> Unit, modifier: Modifier) -> Unit,
  layerSummary: DashboardLayerSummary?,
  summaryLayer: MapLayerItem?,
  hasDetails: Boolean,
  cardMaxHeight: Dp,
  modifier: Modifier = Modifier,
) {
  val dataCollectionUiState = uiState.dataCollection
  val isDetailsExpanded = uiState.dashboard.layout.isDetailsPanelExpanded
  val isFormOpen = dataCollectionUiState.isDataCollectionFormOpen
  val selectedEntity = dataCollectionUiState.selectedEntity
  val selectedSubmission = dataCollectionUiState.selectedSubmission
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
    modifier = modifier,
  ) {
    dataCollectionCard(
      { actions.dashboard.collapseDetailsPanel() },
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
    modifier = modifier,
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
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .padding(
          start = 12.dp,
          end = DashboardOverlayMargin,
          top = 8.dp,
          bottom = if (hasTables || isTimeSeriesOpen) 12.dp else 28.dp,
        )
  ) {
    GoogleMapsScaleBarWidget(
      scaleSpec = uiState.map.camera.mapScaleBarSpec,
      isSatellite = uiState.mapImagery.selectedBasemapType == BasemapType.SATELLITE,
      modifier = Modifier.align(Alignment.BottomStart),
    )
    if (uiState.canCollectData && !isFormOpen) {
      WebCollectDataMenuButton(
        uiState = uiState.dataCollection,
        actions = actions.dataCollection,
        onManageForms = actions.onManageForms,
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
      )
    }
    if (uiState.mapImagery.isEarthEngineLayerShown && !(isTimeSeriesOpen && isTimeSeriesExpanded)) {
      PoweredByEarthEngineBadge(
        isMapOverlay = true,
        modifier = Modifier.align(Alignment.BottomEnd).testTag(EARTH_ENGINE_MAP_BADGE_TAG),
      )
    }
  }
}

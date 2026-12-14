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
import org.openforis.collectone.app.ui.datacollection.SurveyMainMap
import org.openforis.collectone.app.ui.map.BasemapPreviewCard
import org.openforis.collectone.app.ui.map.EntityGeometry
import org.openforis.collectone.app.ui.map.GoogleMapsScaleBarWidget
import org.openforis.collectone.app.ui.map.MapClusterBalloonsOverlay
import org.openforis.collectone.app.ui.map.SurveyMapCameraController
import org.openforis.collectone.app.ui.map.framingInsets
import org.openforis.collectone.app.ui.map.rememberSurveyMapCamera

private val DashboardDetailsCardWidth = 320.dp

internal val DashboardOverlayMargin = 14.dp

private val DashboardBasemapPreviewSize = 64.dp

/**
 * Map area: live basemap, floating details or form card (upper right), cluster callout (upper
 * left), basemap toggle and scale bar (lower left), and the bottom data table panel (hidden while a
 * data collection form is open).
 *
 * Opening the bottom data table docks the right-hand panel into a compact top-right pill, and
 * expanding the right-hand panel docks the bottom data table, so only one is open at a time. The
 * docked data table bar and the other overlays stay in the part of the map left of the floating
 * card and follow the card's edge as it opens and closes.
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
  val hasTables = dashboard.survey.entities.isNotEmpty()
  var lastFramedSelectionEpoch by remember { mutableStateOf(-1L) }
  val mapCamera = rememberSurveyMapCamera(uiState = mapUiState, actions = actions.map)

  val (layerSummary, summaryLayer) = rememberSelectedLayerDetails(dashboard)
  val hasDetails = selectedEntity != null || selectedSubmission != null || layerSummary != null
  val isDetailsExpanded = dashboard.layout.isDetailsPanelExpanded
  val isRightPanelExpanded = isDetailsExpanded && hasDetails
  val rightCardInset by rememberRightCardInset(isRightPanelExpanded)

  DashboardMapStage(
    uiState = uiState,
    actions = actions,
    cards =
      DashboardStageCards(
        entityDetailsCard = entityDetailsCard,
        submissionDetailsCard = submissionDetailsCard,
      ),
    mapCamera = mapCamera,
    panels =
      DashboardStagePanels(
        layerSummary = layerSummary,
        summaryLayer = summaryLayer,
        hasDetails = hasDetails,
        hasTables = hasTables,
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
)

private data class DashboardStagePanels(
  val layerSummary: DashboardLayerSummary?,
  val summaryLayer: MapLayerItem?,
  val hasDetails: Boolean,
  val hasTables: Boolean,
  val isRightPanelExpanded: Boolean,
  val rightCardInset: Dp,
)

@Composable
private fun DashboardMapStage(
  uiState: WebDashboardUiState,
  actions: WebDashboardActions,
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
      followsMousePointer = true,
    )

    DashboardMapLeftOverlays(
      uiState = uiState,
      actions = actions,
      layerSummary = panels.layerSummary,
      summaryLayer = panels.summaryLayer,
      hasTables = panels.hasTables,
      hasDetails = panels.hasDetails,
      rightCardInset = panels.rightCardInset,
      expandedTableHeight = expandedTableHeight,
    )

    DashboardRightFloatingCards(
      uiState = uiState,
      actions = actions,
      entityDetailsCard = cards.entityDetailsCard,
      submissionDetailsCard = cards.submissionDetailsCard,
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
  expandedTableHeight: Dp,
): Dp =
  when {
    !hasTables -> 0.dp
    isTableExpanded -> expandedTableHeight + DashboardTableTabsHeight
    else -> DashboardTableTabsHeight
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
  isRightPanelExpanded: Boolean
): androidx.compose.runtime.State<Dp> {
  val rightCardWidth = if (isRightPanelExpanded) DashboardDetailsCardWidth else 0.dp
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
  val isDetailsExpanded = layout.isDetailsPanelExpanded
  // Fit a newly selected entity into the part of the map not covered by the floating card or the
  // bottom sheet. Expanding or collapsing a panel re-centers without zooming. Records without
  // geometry open the card without moving the map.
  LaunchedEffect(
    selectedEntity?.id,
    mapUiState.selection.entitySelectionEpoch,
    isTableExpanded,
    isDetailsExpanded,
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
      if (isRightPanelExpanded) DashboardDetailsCardWidth + DashboardOverlayMargin * 2
      else DashboardOverlayMargin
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
}

@Composable
private fun DashboardMapLeftOverlays(
  uiState: WebDashboardUiState,
  actions: WebDashboardActions,
  layerSummary: DashboardLayerSummary?,
  summaryLayer: MapLayerItem?,
  hasTables: Boolean,
  hasDetails: Boolean,
  rightCardInset: Dp,
  expandedTableHeight: Dp,
) {
  val mapUiState = uiState.map
  val dataCollectionUiState = uiState.dataCollection
  val layout = uiState.dashboard.layout
  val isDetailsExpanded = layout.isDetailsPanelExpanded
  // The part of the map left of the floating card.
  Box(modifier = Modifier.fillMaxSize().padding(end = rightCardInset)) {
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
      visible = !isDetailsExpanded && hasDetails,
      dataCollectionUiState = dataCollectionUiState,
      layerSummary = layerSummary,
      summaryLayer = summaryLayer,
      actions = actions,
      modifier = Modifier.align(Alignment.TopEnd),
    )

    // The scale bar sits on top of the bottom data tables so it stays visible when open.
    Column(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
      DashboardMapBottomOverlays(
        uiState = uiState,
        hasTables = hasTables,
      )
      DashboardBottomSheetSlot(
        hasTables = hasTables,
        dashboard = uiState.dashboard,
        activeSurveyId = dataCollectionUiState.survey.activeSurveyId,
        exports = uiState.exports,
        actions = actions,
        selectedEntityId = dataCollectionUiState.selectedEntity?.id,
        expandedTableHeight = expandedTableHeight,
        isLoading = uiState.isLoading,
      )
    }
  }
}

@Composable
private fun DashboardDockedRightPanelPill(
  visible: Boolean,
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
    if (selectedEntity == null && selectedSubmission == null && layerSummary != null) {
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
  layerSummary: DashboardLayerSummary?,
  summaryLayer: MapLayerItem?,
  hasDetails: Boolean,
  cardMaxHeight: Dp,
  modifier: Modifier = Modifier,
) {
  val dataCollectionUiState = uiState.dataCollection
  val isDetailsExpanded = uiState.dashboard.layout.isDetailsPanelExpanded
  val selectedEntity = dataCollectionUiState.selectedEntity
  val selectedSubmission = dataCollectionUiState.selectedSubmission
  val cardModifier =
    Modifier.padding(DashboardOverlayMargin)
      .width(DashboardDetailsCardWidth)
      .heightIn(max = cardMaxHeight)
      .testTag(DASHBOARD_RIGHT_CARD_TAG)
  AnimatedVisibility(
    visible = isDetailsExpanded && hasDetails,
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
 * Bottom map overlays resting above the docked/expanded bottom sheet: the scale bar on the left.
 */
@Composable
private fun DashboardMapBottomOverlays(
  uiState: WebDashboardUiState,
  hasTables: Boolean,
) {
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .padding(
          start = 12.dp,
          end = DashboardOverlayMargin,
          top = 8.dp,
          bottom = if (hasTables) 12.dp else 28.dp,
        )
  ) {
    GoogleMapsScaleBarWidget(
      scaleSpec = uiState.map.camera.mapScaleBarSpec,
      isSatellite = uiState.mapImagery.selectedBasemapType == BasemapType.SATELLITE,
      modifier = Modifier.align(Alignment.BottomStart),
    )
  }
}

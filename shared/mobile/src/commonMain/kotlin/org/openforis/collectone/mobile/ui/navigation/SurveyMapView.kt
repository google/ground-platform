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
package org.openforis.collectone.mobile.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SatelliteAlt
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.BasemapType
import org.openforis.collectone.app.domain.model.hasGeometry
import org.openforis.collectone.app.ui.common.EARTH_ENGINE_MAP_BADGE_TAG
import org.openforis.collectone.app.ui.common.PoweredByEarthEngineBadge
import org.openforis.collectone.app.ui.common.device.LocalMobileTopInset
import org.openforis.collectone.app.ui.datacollection.DataCollectionActions
import org.openforis.collectone.app.ui.datacollection.DataCollectionUiState
import org.openforis.collectone.app.ui.datacollection.EntityDetailsActions
import org.openforis.collectone.app.ui.datacollection.SearchableListActions
import org.openforis.collectone.app.ui.datacollection.SurveyBottomSheetUiState
import org.openforis.collectone.app.ui.datacollection.SurveyMainMap
import org.openforis.collectone.app.ui.datacollection.SurveyPersistentBottomSheetContent
import org.openforis.collectone.app.ui.datacollection.showsHistory
import org.openforis.collectone.app.ui.map.BasemapPreviewCard
import org.openforis.collectone.app.ui.map.GoogleMapsScaleBarWidget
import org.openforis.collectone.app.ui.map.MapClusterBalloonsOverlay
import org.openforis.collectone.app.ui.map.SurveyMapActions
import org.openforis.collectone.app.ui.map.SurveyMapImageryUiState
import org.openforis.collectone.app.ui.map.SurveyMapUiState
import org.openforis.collectone.app.ui.map.SurveyMapWayfindingActions
import org.openforis.collectone.app.ui.map.framingInsets
import org.openforis.collectone.app.ui.map.rememberSurveyMapCamera
import org.openforis.collectone.app.ui.text.gnssAccuracyText
import org.openforis.collectone.core.forms.ui.CompactSheetDragHandle
import org.openforis.collectone.core.forms.ui.CompactSheetDragHandleHeight
import org.openforis.collectone.core.forms.ui.LocalGeoLocationSource
import org.openforis.collectone.core.forms.ui.geo.MapStatusChip
import org.openforis.collectone.core.forms.ui.geo.MapStatusChipSize
import org.openforis.collectone.mobile.resources.Res
import org.openforis.collectone.mobile.resources.mobile_gps_status
import org.openforis.collectone.mobile.ui.offlinemaps.OfflineAreaSelectionActions
import org.openforis.collectone.mobile.ui.offlinemaps.OfflineAreaSelectionOverlay

/**
 * Interactive Map View showing:
 * - Floating top search bar ([MobileMapSearchBar]) with Hamburger menu and user profile avatar
 * - The outlines of the map areas saved for offline use, and their imagery over the other basemap
 * - **Geospatial Entities** (`EntityType.GEOSPATIAL`, rendered with solid polygon outlines)
 * - A basemap preview card ([BasemapPreviewCard]) that opens the layers sheet
 *   ([LayersControlSheet]) to select the basemap
 * - A unified persistent bottom sheet (`SurveyPersistentBottomSheetContent`) that peeks with the
 *   active survey title and area name by default, expands into the searchable list of map layers,
 *   data tables, and places, and transitions in-place to `EntityBottomSheetCard` when a map feature
 *   is selected.
 *
 * In the area selection mode ([MainSurveyUiState.offlineAreaSelection]), the map stays mounted with
 * its camera, the sheet, search bar, chips, and buttons hide, and [OfflineAreaSelectionOverlay]
 * frames the area to save.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SurveyMapView(
  uiState: MainSurveyUiState,
  mapUiState: SurveyMapUiState,
  mapImageryUiState: SurveyMapImageryUiState,
  dataCollectionUiState: DataCollectionUiState,
  actions: MainSurveyActions,
  mapActions: SurveyMapActions,
  wayfindingActions: SurveyMapWayfindingActions,
  dataCollectionActions: DataCollectionActions,
  listActions: SearchableListActions,
  detailsActions: EntityDetailsActions,
  offlineAreaActions: OfflineAreaSelectionActions,
) {
  val isSelectingArea = uiState.offlineAreaSelection.isActive
  val selectedEntity = mapUiState.selectedEntity
  val selectedSubmission = dataCollectionUiState.selectedSubmission
  val listDocking = rememberSaveable(saver = ListSheetDockingSaver) { ListSheetDocking() }
  val sheetState =
    rememberSurveyBottomSheetState(
      mapUiState = mapUiState,
      selectedRecordId = selectedEntity?.id ?: selectedSubmission?.id,
      listDocking = listDocking,
      mapActions = mapActions,
    )
  val scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = sheetState)
  val mapCamera = rememberSurveyMapCamera(uiState = mapUiState, actions = mapActions)
  ObserveLiveDeviceLocation(wayfindingActions)

  val topInset = LocalMobileTopInset.current
  val topSearchBarReservedHeight = 66.dp + topInset
  var isSearchScreenOpen by rememberSaveable { mutableStateOf(false) }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val layout = rememberSurveyMapLayoutMetrics(maxHeight, topInset, isSelectingArea, listDocking)
    SyncListDockingBounds(listDocking, maxHeight, isSelectingArea, layout.listPeekHeights)
    val isSheetExpanded =
      mapUiState.selection.isEntityBottomSheetExpanded ||
        sheetState.targetValue == SheetValue.Expanded
    FrameSelectedEntity(
      selectedEntity = selectedEntity,
      uiState = uiState,
      mapUiState = mapUiState,
      mapActions = mapActions,
      mapCamera = mapCamera,
      maxHeight = maxHeight,
      halfDockedPeekHeight = layout.halfDockedPeekHeight,
    )

    SurveyMapBottomSheetScaffold(
      scaffoldState = scaffoldState,
      uiState = uiState,
      mapUiState = mapUiState,
      mapImageryUiState = mapImageryUiState,
      dataCollectionUiState = dataCollectionUiState,
      actions = actions,
      mapActions = mapActions,
      wayfindingActions = wayfindingActions,
      dataCollectionActions = dataCollectionActions,
      listActions = listActions,
      detailsActions = detailsActions,
      mapCamera = mapCamera,
      isSelectingArea = isSelectingArea,
      isSheetExpanded = isSheetExpanded,
      isSearchScreenOpen = isSearchScreenOpen,
      topInset = topInset,
      topSearchBarReservedHeight = topSearchBarReservedHeight,
      peekHeight = layout.peekHeight,
      expandedContentHeight = layout.expandedContentHeight,
      onOpenSearch = { isSearchScreenOpen = true },
    )

    SurveyMapFullscreenOverlays(
      uiState = uiState,
      isSelectingArea = isSelectingArea,
      isSearchScreenOpen = isSearchScreenOpen,
      mapCamera = mapCamera,
      actions = actions,
      listActions = listActions,
      detailsActions = detailsActions,
      offlineAreaActions = offlineAreaActions,
      topInset = topInset,
      onCloseSearch = {
        listActions.clearListSearchQuery()
        isSearchScreenOpen = false
      },
    )
  }
}

private data class SurveyMapLayoutMetrics(
  val peekHeight: androidx.compose.ui.unit.Dp,
  val expandedContentHeight: androidx.compose.ui.unit.Dp,
  val listPeekHeights: Map<ListSheetDetent, androidx.compose.ui.unit.Dp>,
  val halfDockedPeekHeight: androidx.compose.ui.unit.Dp,
)

private fun rememberSurveyMapLayoutMetrics(
  maxHeight: androidx.compose.ui.unit.Dp,
  topInset: androidx.compose.ui.unit.Dp,
  isSelectingArea: Boolean,
  listDocking: ListSheetDocking,
): SurveyMapLayoutMetrics {
  val peekHeight = mainSurveySheetPeekHeight(maxHeight, isSelectingArea, listDocking.detent)
  val expandedSheetHeight = mainSurveySheetExpandedHeight(maxHeight, topInset)
  val expandedContentHeight =
    (expandedSheetHeight - CompactSheetDragHandleHeight).coerceAtLeast(peekHeight)
  val listPeekHeights =
    ListSheetDetent.entries.associateWith {
      mainSurveySheetPeekHeight(maxHeight, isSelectingArea = false, listDetent = it)
    }
  return SurveyMapLayoutMetrics(
    peekHeight = peekHeight,
    expandedContentHeight = expandedContentHeight,
    listPeekHeights = listPeekHeights,
    halfDockedPeekHeight = listPeekHeights.getValue(ListSheetDetent.HALF),
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SurveyMapBottomSheetScaffold(
  scaffoldState: androidx.compose.material3.BottomSheetScaffoldState,
  uiState: MainSurveyUiState,
  mapUiState: SurveyMapUiState,
  mapImageryUiState: SurveyMapImageryUiState,
  dataCollectionUiState: DataCollectionUiState,
  actions: MainSurveyActions,
  mapActions: SurveyMapActions,
  wayfindingActions: SurveyMapWayfindingActions,
  dataCollectionActions: DataCollectionActions,
  listActions: SearchableListActions,
  detailsActions: EntityDetailsActions,
  mapCamera: org.openforis.collectone.app.ui.map.SurveyMapCameraController,
  isSelectingArea: Boolean,
  isSheetExpanded: Boolean,
  isSearchScreenOpen: Boolean,
  topInset: androidx.compose.ui.unit.Dp,
  topSearchBarReservedHeight: androidx.compose.ui.unit.Dp,
  peekHeight: androidx.compose.ui.unit.Dp,
  expandedContentHeight: androidx.compose.ui.unit.Dp,
  onOpenSearch: () -> Unit,
) {
  BottomSheetScaffold(
    scaffoldState = scaffoldState,
    sheetPeekHeight = peekHeight,
    sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    sheetContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    sheetTonalElevation = 0.dp,
    sheetShadowElevation = 8.dp,
    sheetSwipeEnabled = !isSelectingArea,
    sheetDragHandle = {
      if (!isSelectingArea) {
        CompactSheetDragHandle(modifier = Modifier.testTag(SHEET_DRAG_HANDLE_TAG))
      }
    },
    containerColor = Color.Transparent,
    sheetContent = {
      if (!isSelectingArea) {
        SurveyPersistentBottomSheetContent(
          uiState = uiState.bottomSheet,
          listActions = listActions,
          detailsActions = detailsActions,
          onReturnToList = dataCollectionActions::returnToBottomSheetList,
          modifier = Modifier.fillMaxWidth().height(expandedContentHeight),
          showsRecordClose = true,
          onCollapseList = null,
        )
      }
    },
  ) {
    SurveyMapScaffoldBody(
      uiState = uiState,
      mapUiState = mapUiState,
      mapImageryUiState = mapImageryUiState,
      dataCollectionUiState = dataCollectionUiState,
      actions = actions,
      mapActions = mapActions,
      wayfindingActions = wayfindingActions,
      dataCollectionActions = dataCollectionActions,
      listActions = listActions,
      mapCamera = mapCamera,
      isSelectingArea = isSelectingArea,
      isSheetExpanded = isSheetExpanded,
      isSearchScreenOpen = isSearchScreenOpen,
      topInset = topInset,
      topSearchBarReservedHeight = topSearchBarReservedHeight,
      peekHeight = peekHeight,
      onOpenSearch = onOpenSearch,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun rememberSurveyBottomSheetState(
  mapUiState: SurveyMapUiState,
  selectedRecordId: String?,
  listDocking: ListSheetDocking,
  mapActions: SurveyMapActions,
): SheetState {
  var listDetentOnCollapse by rememberSaveable { mutableStateOf(ListSheetDetent.COLLAPSED) }
  SyncSheetDetentForSelectionAndNavigation(
    mapUiState = mapUiState,
    selectedRecordId = selectedRecordId,
    listDocking = listDocking,
    onCollapseDetentChanged = { listDetentOnCollapse = it },
  )
  val confirmSheetValueChange =
    remember(listDocking) {
      { value: SheetValue ->
        if (value == SheetValue.Hidden) listDocking.onReleasedBelowPeek()
        value != SheetValue.Hidden
      }
    }
  val sheetState =
    rememberStandardBottomSheetState(
      initialValue =
        if (mapUiState.selection.isEntityBottomSheetExpanded) {
          SheetValue.Expanded
        } else {
          SheetValue.PartiallyExpanded
        },
      confirmValueChange = confirmSheetValueChange,
      skipHiddenState = false,
    )
  SyncSheetExpansionState(
    sheetState = sheetState,
    mapUiState = mapUiState,
    hasSelectedRecord = selectedRecordId != null,
    listDocking = listDocking,
    listDetentOnCollapse = listDetentOnCollapse,
    onCollapseDetentChanged = { listDetentOnCollapse = it },
    mapActions = mapActions,
  )
  LaunchedEffect(sheetState, listDocking) {
    snapshotFlow { sheetState.offsetOrNull() }.collect(listDocking::onSheetMoved)
  }
  return sheetState
}

@Composable
private fun SyncSheetDetentForSelectionAndNavigation(
  mapUiState: SurveyMapUiState,
  selectedRecordId: String?,
  listDocking: ListSheetDocking,
  onCollapseDetentChanged: (ListSheetDetent) -> Unit,
) {
  val selectedRecordKey = selectedRecordId?.let {
    "$it#${mapUiState.selection.entitySelectionEpoch}"
  }
  var dockedRecordKey by rememberSaveable { mutableStateOf<String?>(null) }
  LaunchedEffect(selectedRecordKey) {
    if (selectedRecordKey != dockedRecordKey) {
      dockedRecordKey = selectedRecordKey
      if (selectedRecordKey != null) listDocking.detent = ListSheetDetent.HALF
    }
  }
  val navigationTargetKey =
    mapUiState.wayfinding.navigationTargetKind?.let { kind ->
      mapUiState.wayfinding.navigationTargetId?.let { id -> "$kind:$id" }
    }
  var collapsedForNavigationKey by rememberSaveable { mutableStateOf<String?>(null) }
  LaunchedEffect(navigationTargetKey) {
    if (navigationTargetKey != collapsedForNavigationKey) {
      collapsedForNavigationKey = navigationTargetKey
      if (navigationTargetKey != null) {
        listDocking.detent = ListSheetDetent.COLLAPSED
        onCollapseDetentChanged(ListSheetDetent.COLLAPSED)
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SyncSheetExpansionState(
  sheetState: SheetState,
  mapUiState: SurveyMapUiState,
  hasSelectedRecord: Boolean,
  listDocking: ListSheetDocking,
  listDetentOnCollapse: ListSheetDetent,
  onCollapseDetentChanged: (ListSheetDetent) -> Unit,
  mapActions: SurveyMapActions,
) {
  LaunchedEffect(sheetState.currentValue) {
    val expanded = sheetState.currentValue == SheetValue.Expanded
    if (expanded) listDocking.detent = ListSheetDetent.HALF
    if (mapUiState.selection.isEntityBottomSheetExpanded != expanded) {
      if (expanded) {
        onCollapseDetentChanged(
          if (hasSelectedRecord) listDocking.detent else ListSheetDetent.COLLAPSED
        )
      }
      mapActions.updateEntityBottomSheetExpanded(expanded)
    }
  }

  LaunchedEffect(
    mapUiState.selection.selectedEntityId,
    mapUiState.selection.isEntityBottomSheetExpanded,
    sheetState.currentValue == SheetValue.Hidden,
  ) {
    val wantsExpanded = mapUiState.selection.isEntityBottomSheetExpanded
    if (wantsExpanded && sheetState.currentValue != SheetValue.Expanded) {
      onCollapseDetentChanged(listDocking.detent)
      sheetState.expand()
    } else if (!wantsExpanded && sheetState.currentValue != SheetValue.PartiallyExpanded) {
      if (!hasSelectedRecord && sheetState.currentValue == SheetValue.Expanded) {
        listDocking.detent = listDetentOnCollapse
      }
      sheetState.partialExpand()
    }
  }
}

@Composable
private fun ObserveLiveDeviceLocation(wayfindingActions: SurveyMapWayfindingActions) {
  val geoLocationSource = LocalGeoLocationSource.current
  val liveFix by geoLocationSource.currentFix.collectAsState()
  LaunchedEffect(liveFix, geoLocationSource) {
    val fix = liveFix ?: return@LaunchedEffect
    wayfindingActions.updateDeviceLocation(
      fix.latitude,
      fix.longitude,
      fix.accuracyMeters,
      fix.altitudeMeters,
    )
  }
}

@Composable
private fun SyncListDockingBounds(
  listDocking: ListSheetDocking,
  maxHeight: androidx.compose.ui.unit.Dp,
  isSelectingArea: Boolean,
  listPeekHeights: Map<ListSheetDetent, androidx.compose.ui.unit.Dp>,
) {
  val density = LocalDensity.current
  SideEffect {
    with(density) {
      listDocking.isEnabled = !isSelectingArea
      listDocking.collapsedTopPx =
        (maxHeight - listPeekHeights.getValue(ListSheetDetent.COLLAPSED)).toPx()
      listDocking.halfTopPx = (maxHeight - listPeekHeights.getValue(ListSheetDetent.HALF)).toPx()
      listDocking.switchDistancePx = ListDetentSwitchDistance.toPx()
    }
  }
}

@Composable
private fun FrameSelectedEntity(
  selectedEntity: org.openforis.collectone.app.domain.model.GeospatialEntityItem?,
  uiState: MainSurveyUiState,
  mapUiState: SurveyMapUiState,
  mapActions: SurveyMapActions,
  mapCamera: org.openforis.collectone.app.ui.map.SurveyMapCameraController,
  maxHeight: androidx.compose.ui.unit.Dp,
  halfDockedPeekHeight: androidx.compose.ui.unit.Dp,
) {
  LaunchedEffect(selectedEntity?.id, mapUiState.selection.entitySelectionEpoch) {
    val entity = selectedEntity ?: return@LaunchedEffect
    if (!entity.hasGeometry) return@LaunchedEffect
    mapActions.recenterMapOnEntity(
      entity,
      selectedFeatureScreenY(maxHeight, halfDockedPeekHeight),
    )
    val bounds = uiState.selectedEntityBounds ?: return@LaunchedEffect
    mapCamera.run {
      it.fitBounds(
        bounds,
        framingInsets(it.viewportSize, bottom = halfDockedPeekHeight),
        maxZoom = mapUiState.maxFramingZoom(entity),
      )
    }
  }
}

@Composable
private fun SurveyMapScaffoldBody(
  uiState: MainSurveyUiState,
  mapUiState: SurveyMapUiState,
  mapImageryUiState: SurveyMapImageryUiState,
  dataCollectionUiState: DataCollectionUiState,
  actions: MainSurveyActions,
  mapActions: SurveyMapActions,
  wayfindingActions: SurveyMapWayfindingActions,
  dataCollectionActions: DataCollectionActions,
  listActions: SearchableListActions,
  mapCamera: org.openforis.collectone.app.ui.map.SurveyMapCameraController,
  isSelectingArea: Boolean,
  isSheetExpanded: Boolean,
  isSearchScreenOpen: Boolean,
  topInset: androidx.compose.ui.unit.Dp,
  topSearchBarReservedHeight: androidx.compose.ui.unit.Dp,
  peekHeight: androidx.compose.ui.unit.Dp,
  onOpenSearch: () -> Unit,
) {
  BoxWithConstraints(modifier = Modifier.fillMaxSize().background(Color.Transparent)) {
    SurveyMainMap(
      uiState = mapUiState,
      imagery = mapImageryUiState,
      actions = mapActions,
      dataCollection = dataCollectionUiState,
      formMap = dataCollectionActions,
      pendingIds = uiState.pendingUploadEntityIds,
      camera = mapCamera,
      modifier = Modifier.fillMaxSize(),
    )
    if (isSelectingArea) return@BoxWithConstraints

    SurveyMapTopOverlays(
      uiState = uiState,
      mapUiState = mapUiState,
      mapImageryUiState = mapImageryUiState,
      mapActions = mapActions,
      wayfindingActions = wayfindingActions,
      modifier =
        Modifier.align(Alignment.TopCenter)
          .fillMaxWidth()
          .padding(top = topSearchBarReservedHeight),
    )

    Box(
      modifier =
        Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = peekHeight + 10.dp)
    ) {
      GoogleMapsScaleBarWidget(
        scaleSpec = mapUiState.camera.mapScaleBarSpec,
        isSatellite = mapImageryUiState.selectedBasemapType == BasemapType.SATELLITE,
      )
    }

    if (!isSheetExpanded && uiState.canCollectData) {
      Box(
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = peekHeight + 10.dp),
        contentAlignment = Alignment.Center,
      ) {
        DataCollectionFormsFab(
          actions = dataCollectionActions,
          isDarkTheme = uiState.isDarkTheme,
        )
      }
    }

    if (!isSearchScreenOpen) {
      MobileMapSearchBar(
        uiState = uiState,
        actions = actions,
        listActions = listActions,
        onOpenSearch = onOpenSearch,
        modifier =
          Modifier.align(Alignment.TopCenter)
            .padding(start = 12.dp, top = topInset + 10.dp, end = 12.dp),
      )
    }
  }
}

@Composable
private fun SurveyMapTopOverlays(
  uiState: MainSurveyUiState,
  mapUiState: SurveyMapUiState,
  mapImageryUiState: SurveyMapImageryUiState,
  mapActions: SurveyMapActions,
  wayfindingActions: SurveyMapWayfindingActions,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier) {
    val activeNav = mapUiState.wayfinding.activeNavigation
    if (activeNav != null) {
      StraightLineNavigationHudBanner(
        navState = activeNav,
        isDarkTheme = uiState.isDarkTheme,
        actions = wayfindingActions,
      )
    }

    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          val gnssAccuracy = mapUiState.gnssAccuracy
          if (!mapUiState.camera.isCameraFollowingUser || gnssAccuracy != null) {
            MapStatusChip(
              isPanned = !mapUiState.camera.isCameraFollowingUser,
              statusText =
                gnssAccuracy
                  ?.let {
                    stringResource(
                      Res.string.mobile_gps_status,
                      gnssAccuracyText(it).resolve(),
                    )
                  }
                  .orEmpty(),
              onRecenter = mapActions::recenterMapOnUser,
              modifier = Modifier.testTag(GNSS_STATUS_CHIP_TAG),
              statusIcon = Icons.Outlined.SatelliteAlt,
              size = MapStatusChipSize.LARGE,
            )
          }
          if (mapImageryUiState.isEarthEngineLayerShown) {
            PoweredByEarthEngineBadge(
              isMapOverlay = true,
              modifier = Modifier.testTag(EARTH_ENGINE_MAP_BADGE_TAG),
            )
          }
        }

        BasemapPreviewCard(
          selectedBasemapType = mapImageryUiState.selectedBasemapType,
          onClick = { mapActions.updateLayersSheetOpen(!mapUiState.isLayersSheetOpen) },
        )
      }

      if (mapUiState.isMapClusteringActive && mapUiState.selectedCluster != null) {
        MapClusterBalloonsOverlay(uiState = mapUiState, actions = mapActions)
      }
    }
  }
}

@Composable
private fun SurveyMapFullscreenOverlays(
  uiState: MainSurveyUiState,
  isSelectingArea: Boolean,
  isSearchScreenOpen: Boolean,
  mapCamera: org.openforis.collectone.app.ui.map.SurveyMapCameraController,
  actions: MainSurveyActions,
  listActions: SearchableListActions,
  detailsActions: EntityDetailsActions,
  offlineAreaActions: OfflineAreaSelectionActions,
  topInset: androidx.compose.ui.unit.Dp,
  onCloseSearch: () -> Unit,
) {
  if (isSelectingArea) {
    OfflineAreaSelectionOverlay(
      uiState = uiState.offlineAreaSelection,
      actions = offlineAreaActions,
      camera = mapCamera.camera,
      onClose = actions::closeOfflineAreaSelection,
      topInset = topInset,
    )
    return
  }

  if (isSearchScreenOpen) {
    MobileFullScreenSearchOverlay(
      searchList = uiState.searchList,
      listActions = listActions,
      topInset = topInset,
      onClose = onCloseSearch,
      modifier = Modifier.fillMaxSize(),
    )
  }

  val history =
    (uiState.bottomSheet as? SurveyBottomSheetUiState.EntityDetails)?.details?.takeIf {
      it.showsHistory
    }
  if (history != null) {
    FeatureHistoryScreen(
      uiState = history,
      actions = detailsActions,
      topInset = topInset,
      modifier = Modifier.fillMaxSize(),
    )
  }
}

/** Test tag of the GPS chip at the top left of the Main Survey's map. */
internal const val GNSS_STATUS_CHIP_TAG = "mainSurveyGnssStatusChip"

/** Test tag of the drag handle of the Main Survey's bottom sheet. */
internal const val SHEET_DRAG_HANDLE_TAG = "mainSurveySheetDragHandle"

/**
 * How far up a collapsed list sheet is dragged before it becomes half-docked: the distance after
 * which the Material sheet itself settles on its next position.
 */
private val ListDetentSwitchDistance = 56.dp

/** Saves where the list sheet rests across configuration changes and process death. */
private val ListSheetDockingSaver =
  Saver<ListSheetDocking, Boolean>(
    save = { it.detent == ListSheetDetent.HALF },
    restore = {
      ListSheetDocking(if (it) ListSheetDetent.HALF else ListSheetDetent.COLLAPSED)
    },
  )

/** The distance of the sheet's top edge from the top of its scaffold, once it has been laid out. */
@OptIn(ExperimentalMaterial3Api::class)
private fun SheetState.offsetOrNull(): Float? =
  try {
    requireOffset()
  } catch (_: IllegalStateException) {
    null
  }

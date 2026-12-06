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

  val hasSelectedRecord = selectedEntity != null || selectedSubmission != null

  // The sheet, which shows the list or the selected record's details, has three positions:
  // collapsed, half-docked, and covering the screen. The Material sheet has two, so the lower one
  // is its peek height, which follows `listDocking`. The list and the details share the position,
  // so returning from a record to the list leaves the sheet where it was.
  val listDocking = rememberSaveable(saver = ListSheetDockingSaver) { ListSheetDocking() }
  // A newly selected record shows half-docked, with the map above framing it, wherever the list
  // was. Saved so a record the user then collapsed stays collapsed across configuration changes.
  val selectedRecordKey =
    (selectedEntity?.id ?: selectedSubmission?.id)?.let {
      "$it#${mapUiState.selection.entitySelectionEpoch}"
    }
  var dockedRecordKey by rememberSaveable { mutableStateOf<String?>(null) }
  LaunchedEffect(selectedRecordKey) {
    if (selectedRecordKey != dockedRecordKey) {
      dockedRecordKey = selectedRecordKey
      if (selectedRecordKey != null) listDocking.detent = ListSheetDetent.HALF
    }
  }
  // Where the list returns to when it is collapsed without being dragged: where it was before it
  // was expanded for the user (by a search), else collapsed.
  var listDetentOnCollapse by rememberSaveable { mutableStateOf(ListSheetDetent.COLLAPSED) }
  // Starting navigation docks the sheet to its bottom peek so the map stays clear. Saved so
  // dragging the sheet back up while navigating survives configuration changes.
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
        listDetentOnCollapse = ListSheetDetent.COLLAPSED
      }
    }
  }
  // The sheet never hides. Letting go of it below its peek height, which the Hidden state allows,
  // is how a half-docked list is dragged down to collapse.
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
  val scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = sheetState)

  LaunchedEffect(sheetState.currentValue) {
    val expanded = sheetState.currentValue == SheetValue.Expanded
    if (expanded) {
      // Dragged down again, the sheet stops half-docked before it collapses.
      listDocking.detent = ListSheetDetent.HALF
    }
    if (mapUiState.selection.isEntityBottomSheetExpanded != expanded) {
      // The user dragged the sheet. A list dragged open collapses all the way when it is closed;
      // closing a record leaves the list where it was.
      if (expanded) {
        listDetentOnCollapse =
          if (hasSelectedRecord) listDocking.detent else ListSheetDetent.COLLAPSED
      }
      mapActions.updateEntityBottomSheetExpanded(expanded)
    }
  }

  LaunchedEffect(
    mapUiState.selection.selectedEntityId,
    mapUiState.selection.isEntityBottomSheetExpanded,
    sheetState.currentValue == SheetValue.Hidden,
  ) {
    if (
      mapUiState.selection.isEntityBottomSheetExpanded &&
        sheetState.currentValue != SheetValue.Expanded
    ) {
      listDetentOnCollapse = listDocking.detent
      sheetState.expand()
    } else if (
      !mapUiState.selection.isEntityBottomSheetExpanded &&
        sheetState.currentValue != SheetValue.PartiallyExpanded
    ) {
      if (!hasSelectedRecord && sheetState.currentValue == SheetValue.Expanded) {
        listDocking.detent = listDetentOnCollapse
      }
      sheetState.partialExpand()
    }
  }
  LaunchedEffect(sheetState, listDocking) {
    snapshotFlow { sheetState.offsetOrNull() }.collect(listDocking::onSheetMoved)
  }

  val mapCamera = rememberSurveyMapCamera(uiState = mapUiState, actions = mapActions)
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
  val topInset = LocalMobileTopInset.current
  val topSearchBarReservedHeight = 66.dp + topInset
  var isSearchScreenOpen by rememberSaveable { mutableStateOf(false) }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val peekHeight = mainSurveySheetPeekHeight(maxHeight, isSelectingArea, listDocking.detent)
    val expandedSheetHeight = mainSurveySheetExpandedHeight(maxHeight, topInset)
    val expandedContentHeight =
      (expandedSheetHeight - CompactSheetDragHandleHeight).coerceAtLeast(peekHeight)
    val density = LocalDensity.current
    val listPeekHeights =
      ListSheetDetent.entries.associateWith {
        mainSurveySheetPeekHeight(maxHeight, isSelectingArea = false, listDetent = it)
      }
    SideEffect {
      with(density) {
        listDocking.isEnabled = !isSelectingArea
        listDocking.collapsedTopPx =
          (maxHeight - listPeekHeights.getValue(ListSheetDetent.COLLAPSED)).toPx()
        listDocking.halfTopPx = (maxHeight - listPeekHeights.getValue(ListSheetDetent.HALF)).toPx()
        listDocking.switchDistancePx = ListDetentSwitchDistance.toPx()
      }
    }
    val isSheetExpanded =
      mapUiState.selection.isEntityBottomSheetExpanded ||
        sheetState.targetValue == SheetValue.Expanded

    // Fit a newly selected map feature into the map area above the sheet, which shows it
    // half-docked. Records without geometry replace the sheet's contents without moving the map.
    val halfDockedPeekHeight = listPeekHeights.getValue(ListSheetDetent.HALF)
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
      BoxWithConstraints(modifier = Modifier.fillMaxSize().background(Color.Transparent)) {
        // Survey map: native basemap and feature layers with Compose markers on top.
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
        // The area selection mode hides the map's controls; its overlay is drawn over everything.
        if (isSelectingArea) return@BoxWithConstraints

        // Top Map Overlay below the floating search bar: Navigation HUD Banner + Floating Map Chips
        Column(
          modifier =
            Modifier.align(Alignment.TopCenter)
              .fillMaxWidth()
              .padding(top = topSearchBarReservedHeight)
        ) {
          val activeNav = mapUiState.wayfinding.activeNavigation
          if (activeNav != null) {
            StraightLineNavigationHudBanner(
              navState = activeNav,
              targetTypeLabel = mapUiState.entityTypeText(activeNav.targetId).resolve(),
              isDarkTheme = uiState.isDarkTheme,
              actions = wayfindingActions,
            )
          }

          // Floating Map Chips: GPS Accuracy Chip + "Layers" Button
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
                // GPS accuracy chip over the map, which offers Recenter instead while the map is
                // panned (shown only when panned or when there is a GNSS accuracy reading).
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

              // Basemap preview card that opens the layers sheet
              BasemapPreviewCard(
                selectedBasemapType = mapImageryUiState.selectedBasemapType,
                onClick = {
                  mapActions.updateLayersSheetOpen(!mapUiState.isLayersSheetOpen)
                },
              )
            }

            // Selected Cluster Balloon detail callout when a Mapbox cluster balloon is tapped
            if (mapUiState.isMapClusteringActive && mapUiState.selectedCluster != null) {
              MapClusterBalloonsOverlay(uiState = mapUiState, actions = mapActions)
            }
          }
        }

        // Bottom overlay stack: Google Maps-style Horizontal Scale Widget in bottom-left and
        //    bottom-center data collection FAB
        // Scale bar in bottom-left
        Box(
          modifier =
            Modifier.align(Alignment.BottomStart)
              .padding(start = 14.dp, bottom = peekHeight + 10.dp)
        ) {
          GoogleMapsScaleBarWidget(
            scaleSpec = mapUiState.camera.mapScaleBarSpec,
            isSatellite = mapImageryUiState.selectedBasemapType == BasemapType.SATELLITE,
          )
        }

        // Bottom-centered data collection entry point FAB on mobile (only visible when sheet is
        // collapsed). Closed and archived surveys, and surveys where the user is only a viewer,
        // don't collect data.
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
        // Floating Search Bar pinned to the top of the map, behind the expanding bottom sheet.
        if (!isSearchScreenOpen) {
          MobileMapSearchBar(
            uiState = uiState,
            actions = actions,
            listActions = listActions,
            onOpenSearch = { isSearchScreenOpen = true },
            modifier =
              Modifier.align(Alignment.TopCenter)
                .padding(start = 12.dp, top = topInset + 10.dp, end = 12.dp),
          )
        }
      }
    }

    if (isSelectingArea) {
      OfflineAreaSelectionOverlay(
        uiState = uiState.offlineAreaSelection,
        actions = offlineAreaActions,
        camera = mapCamera.camera,
        onClose = actions::closeOfflineAreaSelection,
        topInset = topInset,
      )
      return@BoxWithConstraints
    }

    // Full-screen Google Maps-style search overlay opened when the user taps or types in the bar.
    if (isSearchScreenOpen) {
      MobileFullScreenSearchOverlay(
        searchList = uiState.searchList,
        listActions = listActions,
        topInset = topInset,
        onClose = {
          listActions.clearListSearchQuery()
          isSearchScreenOpen = false
        },
        modifier = Modifier.fillMaxSize(),
      )
    }

    // A map feature's history takes the whole screen, over the map, the sheet, and the search bar.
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
